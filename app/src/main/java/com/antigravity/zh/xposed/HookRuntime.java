package com.antigravity.zh.xposed;

import android.app.Application;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.SystemClock;
import android.text.Editable;
import android.text.NoCopySpan;
import android.text.SpanWatcher;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;

import com.antigravity.zh.common.ModuleConstants;
import com.antigravity.zh.common.PrefsHelper;
import com.antigravity.zh.engine.ContentShield;
import com.antigravity.zh.engine.DictionaryData;
import com.antigravity.zh.engine.TranslationConfig;
import com.antigravity.zh.engine.TranslationEngine;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XSharedPreferences;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Shared runtime state for LSPosed hooks inside the target process.
 * Loads dictionaries directly from the module APK via ZipFile to avoid SELinux /
 * cross-package asset issues on Android 14-17, manages debounced XSharedPreferences
 * reloads, captures target Application Context lazily, and logs untranslated hits.
 */
final class HookRuntime {

    private static final long CONFIG_REFRESH_INTERVAL_MS = 3000L;
    private static final int MAX_CAPTURED_PER_PROCESS = 500;
    private static final int MAX_CAPTURE_TEXT_LEN = 200;

    private final String moduleApkPath;
    private final TranslationEngine engine;
    private final XSharedPreferences prefs;

    private final Object configLock = new Object();
    private volatile TranslationConfig config;
    private volatile long lastRefreshCheckMs;
    private volatile String lastCustomRulesRaw = "";
    private volatile Map<String, String> customRulesMap = Collections.emptyMap();

    private volatile Context targetContext;

    private final Object captureLock = new Object();
    private final Set<String> capturedTexts = new LinkedHashSet<>();
    private final ExecutorService captureExecutor;

    private final Object webViewAssetsLock = new Object();
    private volatile boolean webViewAssetsLoaded = false;
    private volatile String cachedWebViewJs;
    private volatile String cachedWindowsJson;
    private volatile String cachedMobileJson;

    private HookRuntime(
            String moduleApkPath,
            DictionaryData dictionaryData,
            XSharedPreferences prefs,
            TranslationConfig initialConfig,
            String initialCustomRaw,
            Map<String, String> initialCustomMap) {
        this.moduleApkPath = moduleApkPath;
        this.prefs = prefs;
        this.config = initialConfig;
        this.lastCustomRulesRaw = initialCustomRaw != null ? initialCustomRaw : "";
        this.customRulesMap = initialCustomMap != null ? initialCustomMap : Collections.emptyMap();
        this.lastRefreshCheckMs = SystemClock.uptimeMillis();

        this.engine = new TranslationEngine(dictionaryData, initialConfig);
        if (!this.customRulesMap.isEmpty()) {
            this.engine.setCustomRules(this.customRulesMap);
        }

        this.captureExecutor = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "ag-zh-capture");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            }
        });

        this.engine.setUntranslatedListener(new TranslationEngine.UntranslatedListener() {
            @Override
            public void onUntranslated(String layer, String text) {
                recordUntranslated(layer, text);
            }
        });
    }

    static HookRuntime initialize(String modulePath, XC_LoadPackage.LoadPackageParam lpparam)
            throws IOException {
        if (modulePath == null || modulePath.isEmpty()) {
            return null;
        }

        DictionaryData data = loadDictionariesFromApk(modulePath);

        XSharedPreferences sp = null;
        TranslationConfig initialConfig = TranslationConfig.defaults();
        String initialCustomRaw = "";
        Map<String, String> initialCustomMap = Collections.emptyMap();

        try {
            sp = new XSharedPreferences(ModuleConstants.MODULE_PACKAGE, ModuleConstants.PREFS_NAME);
            sp.makeWorldReadable();
            sp.reload();
            initialConfig = PrefsHelper.loadConfig(sp);
            initialCustomRaw = PrefsHelper.loadCustomRulesText(sp);
            if (initialCustomRaw != null && !initialCustomRaw.isEmpty()) {
                initialCustomMap = DictionaryData.parseCustomRules(initialCustomRaw);
            }
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] XSharedPreferences unavailable, using defaults: " + t);
        }

        HookRuntime runtime = new HookRuntime(
                modulePath, data, sp, initialConfig, initialCustomRaw, initialCustomMap);
        runtime.installContextCaptureHook(lpparam);
        return runtime;
    }

    private static DictionaryData loadDictionariesFromApk(String apkPath) throws IOException {
        try (ZipFile zip = new ZipFile(apkPath);
             InputStream win = openAssetStream(zip, ModuleConstants.ASSET_WINDOWS_BASE);
             InputStream mob = openAssetStream(zip, ModuleConstants.ASSET_MOBILE_PACK);
             InputStream core = openAssetStream(zip, ModuleConstants.ASSET_CORE_WORDS);
             InputStream dyn = openAssetStream(zip, ModuleConstants.ASSET_DYNAMIC_RULES)) {
            return DictionaryData.loadFromStreams(win, mob, core, dyn);
        }
    }

    private static InputStream openAssetStream(ZipFile zip, String relativeAssetPath) throws IOException {
        String entryPath = "assets/" + relativeAssetPath;
        ZipEntry entry = zip.getEntry(entryPath);
        if (entry == null) {
            throw new IOException("Missing module asset in APK: " + entryPath);
        }
        return zip.getInputStream(entry);
    }

    private void installContextCaptureHook(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            XposedHelpers.findAndHookMethod(
                    Application.class,
                    "onCreate",
                    new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            if (targetContext == null && param.thisObject instanceof Application) {
                                Application app = (Application) param.thisObject;
                                Context appCtx = app.getApplicationContext();
                                targetContext = (appCtx != null) ? appCtx : app;
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] Application.onCreate context capture hook failed: " + t);
        }
    }

    TranslationEngine getEngine() {
        return engine;
    }

    TranslationConfig getConfig() {
        maybeRefreshConfig();
        return config;
    }

    boolean isResourceHookEnabled() {
        TranslationConfig cfg = getConfig();
        return cfg.enabled && cfg.hookResources;
    }

    boolean isViewHookEnabled() {
        TranslationConfig cfg = getConfig();
        return cfg.enabled && cfg.hookViews;
    }

    boolean isComposeLayoutHookEnabled() {
        TranslationConfig cfg = getConfig();
        return cfg.enabled && cfg.hookComposeLayout;
    }

    boolean isNotificationHookEnabled() {
        TranslationConfig cfg = getConfig();
        return cfg.enabled && cfg.hookNotifications;
    }

    boolean isWebViewHookEnabled() {
        TranslationConfig cfg = getConfig();
        return cfg.enabled && cfg.hookWebView;
    }

    private void maybeRefreshConfig() {
        if (prefs == null) {
            return;
        }
        long now = SystemClock.uptimeMillis();
        if (now - lastRefreshCheckMs < CONFIG_REFRESH_INTERVAL_MS) {
            return;
        }
        synchronized (configLock) {
            now = SystemClock.uptimeMillis();
            if (now - lastRefreshCheckMs < CONFIG_REFRESH_INTERVAL_MS) {
                return;
            }
            lastRefreshCheckMs = now;
            try {
                if (!prefs.hasFileChanged()) {
                    return;
                }
                prefs.reload();
                TranslationConfig updated = PrefsHelper.loadConfig(prefs);
                this.config = updated;
                engine.updateConfig(updated);

                String customRaw = PrefsHelper.loadCustomRulesText(prefs);
                if (customRaw == null) {
                    customRaw = "";
                }
                if (!customRaw.equals(lastCustomRulesRaw)) {
                    lastCustomRulesRaw = customRaw;
                    Map<String, String> parsed = customRaw.isEmpty()
                            ? Collections.<String, String>emptyMap()
                            : DictionaryData.parseCustomRules(customRaw);
                    this.customRulesMap = parsed;
                    engine.setCustomRules(parsed);
                }
            } catch (Throwable t) {
                // Keep previous valid config on transient read failure.
            }
        }
    }

    String translateSmart(String raw, String layer) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        TranslationConfig cfg = getConfig();
        if (!cfg.enabled) {
            return raw;
        }
        if (raw.indexOf('\n') >= 0) {
            return engine.translateMultiline(raw, layer);
        }
        return engine.translate(raw, layer);
    }

    String translateFormatTemplate(String template, String layer) {
        if (template == null || template.isEmpty()) {
            return template;
        }
        TranslationConfig cfg = getConfig();
        if (!cfg.enabled) {
            return template;
        }
        return engine.translateFormatTemplate(template, layer);
    }

    void recordUntranslated(String layer, String text) {
        TranslationConfig cfg = this.config;
        if (cfg == null || !cfg.captureUntranslated || text == null) {
            return;
        }
        String cleaned = text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim();
        if (cleaned.isEmpty() || cleaned.length() > MAX_CAPTURE_TEXT_LEN) {
            return;
        }
        String safeLayer = (layer == null || layer.isEmpty()) ? "UNKNOWN" : layer;

        synchronized (captureLock) {
            if (capturedTexts.size() >= MAX_CAPTURED_PER_PROCESS) {
                return;
            }
            if (!capturedTexts.add(cleaned)) {
                return;
            }
        }

        XposedBridge.log("[AG-ZH][MISS][" + safeLayer + "] " + cleaned);

        final long timestamp = System.currentTimeMillis();
        final String finalLayer = safeLayer;
        final String finalText = cleaned;

        try {
            captureExecutor.execute(new Runnable() {
                @Override
                public void run() {
                    persistCapturedMiss(finalLayer, finalText, timestamp);
                }
            });
        } catch (Throwable ignored) {
            // Never fail target app if background queue rejects.
        }
    }

    private void persistCapturedMiss(String layer, String text, long timestamp) {
        Context ctx = this.targetContext;
        if (ctx == null) {
            return;
        }

        // 1. Append to target app external debug folder TSV.
        try {
            File dir = ctx.getExternalFilesDir("ag_zh_debug");
            if (dir != null && (dir.exists() || dir.mkdirs())) {
                File outFile = new File(dir, ModuleConstants.CAPTURE_FILENAME);
                try (OutputStreamWriter writer = new OutputStreamWriter(
                        new FileOutputStream(outFile, true), StandardCharsets.UTF_8)) {
                    writer.write(Long.toString(timestamp));
                    writer.write('\t');
                    writer.write(layer);
                    writer.write('\t');
                    writer.write(text);
                    writer.write('\n');
                }
            }
        } catch (Throwable ignored) {
            // Best-effort file append.
        }

        // 2. Best-effort insert into manager app CaptureContentProvider.
        try {
            Uri uri = Uri.parse("content://" + ModuleConstants.PROVIDER_AUTHORITY + "/capture");
            ContentValues cv = new ContentValues(3);
            cv.put("layer", layer);
            cv.put("text", text);
            cv.put("timestamp", timestamp);
            ctx.getContentResolver().insert(uri, cv);
        } catch (Throwable ignored) {
            // Best-effort IPC; may be restricted by package visibility rules.
        }
    }

    // ---- Lazy WebView payload helpers ----

    String getWebViewScript() {
        ensureWebViewAssetsLoaded();
        return cachedWebViewJs;
    }

    String getWindowsDictJson() {
        ensureWebViewAssetsLoaded();
        return cachedWindowsJson != null ? cachedWindowsJson : "{}";
    }

    String getMobileDictJson() {
        ensureWebViewAssetsLoaded();
        return cachedMobileJson != null ? cachedMobileJson : "{}";
    }

    String getCustomRulesJson() {
        maybeRefreshConfig();
        Map<String, String> rules = this.customRulesMap;
        if (rules == null || rules.isEmpty()) {
            return "{}";
        }
        StringBuilder sb = new StringBuilder(Math.min(rules.size() * 48, 32768));
        sb.append('{');
        boolean first = true;
        for (Map.Entry<String, String> entry : rules.entrySet()) {
            String k = entry.getKey();
            String v = entry.getValue();
            if (k == null || v == null || k.isEmpty()) {
                continue;
            }
            if (!first) {
                sb.append(',');
            }
            first = false;
            appendJsonString(sb, k);
            sb.append(':');
            appendJsonString(sb, v);
        }
        sb.append('}');
        return sb.toString();
    }

    private void ensureWebViewAssetsLoaded() {
        if (webViewAssetsLoaded) {
            return;
        }
        synchronized (webViewAssetsLock) {
            if (webViewAssetsLoaded) {
                return;
            }
            try (ZipFile zip = new ZipFile(moduleApkPath)) {
                cachedWebViewJs = readAssetUtf8(zip, ModuleConstants.ASSET_WEBVIEW_JS);
                cachedWindowsJson = readAssetUtf8(zip, ModuleConstants.ASSET_WINDOWS_BASE);
                cachedMobileJson = readAssetUtf8(zip, ModuleConstants.ASSET_MOBILE_PACK);
            } catch (Throwable t) {
                XposedBridge.log("[AG-ZH] Failed loading WebView assets from module APK: " + t);
            } finally {
                webViewAssetsLoaded = true;
            }
        }
    }

    private static String readAssetUtf8(ZipFile zip, String relativeAssetPath) throws IOException {
        try (InputStream in = openAssetStream(zip, relativeAssetPath);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }

    private static void appendJsonString(StringBuilder sb, String s) {
        sb.append('"');
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\u2028':
                    sb.append("\\u2028");
                    break;
                case '\u2029':
                    sb.append("\\u2029");
                    break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                    break;
            }
        }
        sb.append('"');
    }

    // ---- Shared text & span safety helpers ----

    static boolean isMonospace(Typeface typeface) {
        return typeface != null
                && (typeface == Typeface.MONOSPACE || Typeface.MONOSPACE.equals(typeface));
    }

    static CharSequence translateCharSequence(
            HookRuntime runtime, CharSequence source, String layer) {
        if (source == null || source.length() == 0) {
            return null;
        }
        return translateCharSequenceRange(runtime, source, 0, source.length(), layer, false);
    }

    /**
     * Safely translates a slice [start, end) of a CharSequence, preserving full-range spans
     * and aborting without mutation whenever Editable buffers, IME composing spans, watchers,
     * or partial/inline spans (such as code highlighting or inline links) are detected.
     *
     * @return replacement CharSequence if translated, or {@code null} if unchanged or skipped.
     */
    static CharSequence translateCharSequenceRange(
            HookRuntime runtime,
            CharSequence source,
            int start,
            int end,
            String layer,
            boolean disallowNewlines) {
        if (source == null || start < 0 || end <= start || end > source.length()) {
            return null;
        }
        if (source instanceof Editable) {
            return null;
        }

        CharSequence slice = (start == 0 && end == source.length())
                ? source
                : source.subSequence(start, end);
        String raw = slice.toString();
        if (raw.isEmpty() || !ContentShield.hasLatinLetters(raw)) {
            return null;
        }

        List<SpanRecord> fullRangeSpans = null;
        if (source instanceof Spanned) {
            Spanned spanned = (Spanned) source;
            Object[] spans = spanned.getSpans(start, end, Object.class);
            if (spans != null && spans.length > 0) {
                fullRangeSpans = new ArrayList<>(spans.length);
                for (Object span : spans) {
                    if (span == null) {
                        continue;
                    }
                    int sStart = spanned.getSpanStart(span);
                    int sEnd = spanned.getSpanEnd(span);
                    int sFlags = spanned.getSpanFlags(span);
                    if (sStart < 0 || sEnd < 0) {
                        continue;
                    }
                    if ((sFlags & Spanned.SPAN_COMPOSING) != 0
                            || span instanceof TextWatcher
                            || span instanceof SpanWatcher) {
                        return null;
                    }
                    // Partial, inline, or zero-length point span: abort to preserve formatting.
                    if (sStart > start || sEnd < end) {
                        return null;
                    }
                    if (!(span instanceof NoCopySpan)) {
                        fullRangeSpans.add(new SpanRecord(span, sFlags));
                    }
                }
            }
        }

        String translated = runtime.translateSmart(raw, layer);
        if (translated == null || translated.equals(raw)) {
            return null;
        }
        if (disallowNewlines
                && (translated.indexOf('\n') >= 0 || translated.indexOf('\r') >= 0)) {
            return null;
        }

        if (fullRangeSpans == null || fullRangeSpans.isEmpty()) {
            return translated;
        }

        SpannableString spannable = new SpannableString(translated);
        int newLen = translated.length();
        for (int i = 0; i < fullRangeSpans.size(); i++) {
            SpanRecord rec = fullRangeSpans.get(i);
            try {
                spannable.setSpan(rec.span, 0, newLen, rec.flags);
            } catch (Throwable ignored) {
                // Skip incompatible span rather than crashing layout.
            }
        }
        return spannable;
    }

    private static final class SpanRecord {
        final Object span;
        final int flags;

        SpanRecord(Object span, int flags) {
            this.span = span;
            this.flags = flags;
        }
    }
}
