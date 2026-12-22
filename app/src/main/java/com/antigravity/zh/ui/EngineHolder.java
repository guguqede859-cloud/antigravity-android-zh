package com.antigravity.zh.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.util.Log;

import com.antigravity.zh.common.CaptureStore;
import com.antigravity.zh.common.ModuleConstants;
import com.antigravity.zh.common.PrefsHelper;
import com.antigravity.zh.engine.DictionaryData;
import com.antigravity.zh.engine.TranslationConfig;
import com.antigravity.zh.engine.TranslationEngine;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * Thread-safe singleton holder for the local {@link TranslationEngine},
 * {@link CaptureStore}, and corpus metadata inside the manager &amp; accessibility process.
 */
public final class EngineHolder {
    private static final String TAG = "AntigravityZhEngine";

    private static TranslationEngine sEngine;
    private static CaptureStore sCaptureStore;
    private static String sCorpusMetaSummary;

    private EngineHolder() {
    }

    public static synchronized TranslationEngine get(Context context) {
        if (sEngine != null) {
            return sEngine;
        }
        Context appCtx = resolveAppContext(context);
        DictionaryData data = loadDictionaryFromAssets(appCtx);
        SharedPreferences prefs = PrefsHelper.getModulePrefs(appCtx);
        TranslationConfig config = PrefsHelper.loadConfig(prefs);

        TranslationEngine engine = new TranslationEngine(data, config);
        applyCustomRules(engine, prefs);

        final Context captureCtx = appCtx;
        engine.setUntranslatedListener((layer, text) -> {
            TranslationEngine active = sEngine;
            if (active != null && active.getConfig().captureUntranslated && text != null && !text.isEmpty()) {
                getCaptureStore(captureCtx).record(layer != null ? layer : "ENGINE", text);
            }
        });

        sEngine = engine;
        return sEngine;
    }

    public static synchronized void reloadConfig(Context context) {
        if (context == null) {
            return;
        }
        Context appCtx = resolveAppContext(context);
        if (sEngine == null) {
            get(appCtx);
            return;
        }
        SharedPreferences prefs = PrefsHelper.getModulePrefs(appCtx);
        TranslationConfig config = PrefsHelper.loadConfig(prefs);
        sEngine.updateConfig(config);
        applyCustomRules(sEngine, prefs);
        sEngine.clearCache();
    }

    public static synchronized CaptureStore getCaptureStore(Context context) {
        if (sCaptureStore == null) {
            Context appCtx = resolveAppContext(context);
            File captureFile = new File(appCtx.getFilesDir(), ModuleConstants.CAPTURE_FILENAME);
            sCaptureStore = new CaptureStore(captureFile);
        }
        return sCaptureStore;
    }

    public static synchronized String getCorpusMetaSummary(Context context) {
        if (sCorpusMetaSummary != null) {
            return sCorpusMetaSummary;
        }
        Context appCtx = resolveAppContext(context);
        try (InputStream is = appCtx.getAssets().open(ModuleConstants.ASSET_CORPUS_META)) {
            String raw = readAllUtf8(is);
            JSONObject obj = new JSONObject(raw);
            String version = obj.optString("upstreamVersion", "");
            String commit = obj.optString("upstreamCommit", "");
            int winCount = obj.optInt("windowsEntries", -1);
            int mobCount = obj.optInt("mobileEntries", -1);
            int coreCount = obj.optInt("coreWords", -1);
            int dynCount = obj.optInt("dynamicRules", -1);

            StringBuilder sb = new StringBuilder();
            if (!version.isEmpty()) {
                sb.append("上游 MIT 词库 v").append(version);
            } else {
                sb.append("内置离线词库");
            }
            if (!commit.isEmpty()) {
                String shortCommit = commit.length() > 7 ? commit.substring(0, 7) : commit;
                sb.append(" (").append(shortCommit).append(")");
            }
            if (winCount >= 0 && mobCount >= 0) {
                sb.append(" · Windows ").append(winCount)
                        .append(" + 移动端 ").append(mobCount);
                if (coreCount >= 0) {
                    sb.append(" + 核心词 ").append(coreCount);
                }
                if (dynCount >= 0) {
                    sb.append(" + 动态规则 ").append(dynCount);
                }
            }
            sCorpusMetaSummary = sb.toString();
            return sCorpusMetaSummary;
        } catch (Exception e) {
            Log.w(TAG, "Unable to read corpus-meta.json, falling back to live counts", e);
            TranslationEngine engine = get(appCtx);
            DictionaryData data = engine.getDictionaryData();
            sCorpusMetaSummary = "内置离线词库 · Windows " + data.getWindowsCount()
                    + " + 移动端 " + data.getMobileCount()
                    + " + 核心词 " + data.getCoreWordCount()
                    + " + 动态规则 " + data.getDynamicRuleCount();
            return sCorpusMetaSummary;
        }
    }

    private static Context resolveAppContext(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("Context must not be null");
        }
        Context app = context.getApplicationContext();
        return app != null ? app : context;
    }

    private static void applyCustomRules(TranslationEngine engine, SharedPreferences prefs) {
        String customText = PrefsHelper.loadCustomRulesText(prefs);
        Map<String, String> parsed = DictionaryData.parseCustomRules(customText);
        engine.setCustomRules(parsed);
    }

    private static DictionaryData loadDictionaryFromAssets(Context context) {
        AssetManager assets = context.getAssets();
        try (InputStream win = openAssetOrFallback(assets, ModuleConstants.ASSET_WINDOWS_BASE, "{}");
             InputStream mob = openAssetOrFallback(assets, ModuleConstants.ASSET_MOBILE_PACK, "{}");
             InputStream core = openAssetOrFallback(assets, ModuleConstants.ASSET_CORE_WORDS, "{}");
             InputStream dyn = openAssetOrFallback(assets, ModuleConstants.ASSET_DYNAMIC_RULES, "{\"version\":\"1.0.0\",\"rules\":[]}")) {
            return DictionaryData.loadFromStreams(win, mob, core, dyn);
        } catch (IOException e) {
            Log.e(TAG, "Failed to load dictionary assets, using empty fallback", e);
            try (InputStream win = utf8Stream("{}");
                 InputStream mob = utf8Stream("{}");
                 InputStream core = utf8Stream("{}");
                 InputStream dyn = utf8Stream("{\"version\":\"1.0.0\",\"rules\":[]}")) {
                return DictionaryData.loadFromStreams(win, mob, core, dyn);
            } catch (IOException fatal) {
                throw new IllegalStateException("Failed to initialize empty fallback dictionary", fatal);
            }
        }
    }

    private static InputStream openAssetOrFallback(AssetManager assets, String path, String fallbackJson) {
        try {
            return assets.open(path);
        } catch (IOException e) {
            Log.w(TAG, "Missing dictionary asset: " + path + ", using fallback", e);
            return utf8Stream(fallbackJson);
        }
    }

    private static InputStream utf8Stream(String text) {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private static String readAllUtf8(InputStream is) throws IOException {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        while ((n = is.read(buf)) != -1) {
            bos.write(buf, 0, n);
        }
        return bos.toString(StandardCharsets.UTF_8.name());
    }
}
