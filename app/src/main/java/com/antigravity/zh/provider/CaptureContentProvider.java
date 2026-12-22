package com.antigravity.zh.provider;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.UriMatcher;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.util.Log;

import com.antigravity.zh.common.CaptureStore;
import com.antigravity.zh.common.ModuleConstants;
import com.antigravity.zh.common.ModuleStatus;
import com.antigravity.zh.common.PrefsHelper;
import com.antigravity.zh.engine.TranslationConfig;
import com.antigravity.zh.ui.EngineHolder;

import java.util.List;

/**
 * Defensive ContentProvider bridging LSPosed hooks inside the target app and the local
 * diagnostic {@link CaptureStore} / configuration snapshot.
 *
 * <ul>
 *   <li>{@code INSERT content://com.antigravity.zh.provider/capture} — validates and records an untranslated UI string.</li>
 *   <li>{@code QUERY  content://com.antigravity.zh.provider/status} — returns module status &amp; corpus summary.</li>
 *   <li>{@code QUERY  content://com.antigravity.zh.provider/config} — returns current module configuration snapshot.</li>
 *   <li>{@code QUERY  content://com.antigravity.zh.provider/capture} — returns captured untranslated entries.</li>
 * </ul>
 */
public final class CaptureContentProvider extends ContentProvider {
    private static final String TAG = "AntigravityZhProvider";

    private static final int CODE_CAPTURE = 1;
    private static final int CODE_STATUS = 2;
    private static final int CODE_CONFIG = 3;

    private static final int MAX_TEXT_LENGTH = 200;
    private static final int MAX_LAYER_LENGTH = 32;

    private static final UriMatcher URI_MATCHER = new UriMatcher(UriMatcher.NO_MATCH);

    static {
        URI_MATCHER.addURI(ModuleConstants.PROVIDER_AUTHORITY, "capture", CODE_CAPTURE);
        URI_MATCHER.addURI(ModuleConstants.PROVIDER_AUTHORITY, "status", CODE_STATUS);
        URI_MATCHER.addURI(ModuleConstants.PROVIDER_AUTHORITY, "config", CODE_CONFIG);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        try {
            Context ctx = getContext();
            if (ctx == null || uri == null) {
                return null;
            }
            switch (URI_MATCHER.match(uri)) {
                case CODE_STATUS:
                    return buildStatusCursor(ctx);
                case CODE_CONFIG:
                    return buildConfigCursor(ctx);
                case CODE_CAPTURE:
                    return buildCaptureCursor(ctx);
                default:
                    return null;
            }
        } catch (Throwable t) {
            Log.w(TAG, "query failed defensively", t);
            return null;
        }
    }

    @Override
    public String getType(Uri uri) {
        try {
            if (uri == null) {
                return null;
            }
            switch (URI_MATCHER.match(uri)) {
                case CODE_CAPTURE:
                    return "vnd.android.cursor.dir/vnd." + ModuleConstants.MODULE_PACKAGE + ".capture";
                case CODE_STATUS:
                    return "vnd.android.cursor.item/vnd." + ModuleConstants.MODULE_PACKAGE + ".status";
                case CODE_CONFIG:
                    return "vnd.android.cursor.item/vnd." + ModuleConstants.MODULE_PACKAGE + ".config";
                default:
                    return null;
            }
        } catch (Throwable t) {
            Log.w(TAG, "getType failed defensively", t);
            return null;
        }
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        try {
            Context ctx = getContext();
            if (ctx == null || uri == null || values == null) {
                return null;
            }
            if (URI_MATCHER.match(uri) != CODE_CAPTURE) {
                return null;
            }

            String rawLayer = values.getAsString("layer");
            String rawText = values.getAsString("text");

            String layer = sanitizeLayer(rawLayer);
            String text = sanitizeCaptureText(rawText);
            if (layer == null || text == null) {
                return null;
            }

            CaptureStore store = EngineHolder.getCaptureStore(ctx);
            store.record(layer, text);
            return Uri.withAppendedPath(uri, String.valueOf(store.size()));
        } catch (Throwable t) {
            Log.w(TAG, "insert failed defensively", t);
            return null;
        }
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }

    private Cursor buildStatusCursor(Context ctx) {
        MatrixCursor cursor = new MatrixCursor(new String[]{
                "version_name",
                "version_code",
                "lsposed_active",
                "xposed_api",
                "capture_count",
                "corpus_summary"
        }, 1);
        int captureCount = EngineHolder.getCaptureStore(ctx).size();
        String summary = EngineHolder.getCorpusMetaSummary(ctx);
        cursor.addRow(new Object[]{
                ModuleConstants.VERSION_NAME,
                ModuleConstants.VERSION_CODE,
                ModuleStatus.isLSPosedActive() ? 1 : 0,
                ModuleStatus.getXposedApiVersion(),
                captureCount,
                summary
        });
        return cursor;
    }

    private Cursor buildConfigCursor(Context ctx) {
        SharedPreferences prefs = PrefsHelper.getModulePrefs(ctx);
        TranslationConfig cfg = PrefsHelper.loadConfig(prefs);
        String customRulesText = PrefsHelper.loadCustomRulesText(prefs);

        MatrixCursor cursor = new MatrixCursor(new String[]{
                TranslationConfig.KEY_ENABLED,
                TranslationConfig.KEY_TRANSLATE_ALL,
                TranslationConfig.KEY_KEEP_OPTIONS_EN,
                TranslationConfig.KEY_CONTENT_SHIELD,
                TranslationConfig.KEY_CAPTURE_UNTRANSLATED,
                TranslationConfig.KEY_HOOK_RESOURCES,
                TranslationConfig.KEY_HOOK_VIEWS,
                TranslationConfig.KEY_HOOK_COMPOSE,
                TranslationConfig.KEY_HOOK_NOTIFICATIONS,
                TranslationConfig.KEY_HOOK_WEBVIEW,
                TranslationConfig.KEY_OVERLAY_ENABLED,
                TranslationConfig.KEY_OVERLAY_STYLE,
                TranslationConfig.KEY_OVERLAY_OPACITY,
                TranslationConfig.KEY_CUSTOM_RULES_TEXT
        }, 1);

        cursor.addRow(new Object[]{
                cfg.enabled ? 1 : 0,
                cfg.translateAllEnglish ? 1 : 0,
                cfg.keepOptionNamesEnglish ? 1 : 0,
                cfg.contentShieldEnabled ? 1 : 0,
                cfg.captureUntranslated ? 1 : 0,
                cfg.hookResources ? 1 : 0,
                cfg.hookViews ? 1 : 0,
                cfg.hookComposeLayout ? 1 : 0,
                cfg.hookNotifications ? 1 : 0,
                cfg.hookWebView ? 1 : 0,
                cfg.overlayEnabled ? 1 : 0,
                cfg.overlayStyle,
                cfg.overlayOpacity,
                customRulesText != null ? customRulesText : ""
        });
        return cursor;
    }

    private Cursor buildCaptureCursor(Context ctx) {
        MatrixCursor cursor = new MatrixCursor(new String[]{
                "layer", "text", "count", "last_seen_ms"
        });
        List<CaptureStore.Entry> entries = EngineHolder.getCaptureStore(ctx).getEntries();
        for (CaptureStore.Entry entry : entries) {
            if (entry != null) {
                cursor.addRow(new Object[]{
                        entry.layer,
                        entry.text,
                        entry.count,
                        entry.lastSeenMs
                });
            }
        }
        return cursor;
    }

    private static String sanitizeLayer(String rawLayer) {
        if (rawLayer == null) {
            return null;
        }
        String trimmed = rawLayer.trim();
        if (trimmed.isEmpty() || trimmed.length() > MAX_LAYER_LENGTH) {
            return null;
        }
        for (int i = 0; i < trimmed.length(); i++) {
            char c = trimmed.charAt(i);
            boolean valid = (c >= 'A' && c <= 'Z')
                    || (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9')
                    || c == '_' || c == '-' || c == '.';
            if (!valid) {
                return null;
            }
        }
        return trimmed;
    }

    private static String sanitizeCaptureText(String rawText) {
        if (rawText == null || rawText.length() > MAX_TEXT_LENGTH) {
            return null;
        }
        StringBuilder sb = new StringBuilder(rawText.length());
        for (int i = 0; i < rawText.length(); i++) {
            char c = rawText.charAt(i);
            if (c == '\0') {
                return null;
            }
            if (c == '\r' || c == '\n' || c == '\t') {
                sb.append(' ');
            } else if (c < 0x20 || c == 0x7F) {
                return null;
            } else {
                sb.append(c);
            }
        }
        String clean = sb.toString().trim();
        if (clean.isEmpty() || clean.length() > MAX_TEXT_LENGTH) {
            return null;
        }
        return clean;
    }
}
