package com.antigravity.zh.common;

import android.content.Context;
import android.content.SharedPreferences;

import com.antigravity.zh.engine.TranslationConfig;

/**
 * SharedPreferences helper supporting LSPosed's New XSharedPreferences
 * (MODE_WORLD_READABLE with safe fallback to MODE_PRIVATE on unrooted devices)
 * and direct consumption by both Android SharedPreferences and XSharedPreferences.
 */
public final class PrefsHelper {
    private PrefsHelper() {
    }

    @SuppressWarnings("deprecation")
    public static SharedPreferences getModulePrefs(Context context) {
        if (context == null) {
            throw new IllegalArgumentException("context must not be null");
        }
        try {
            return context.getSharedPreferences(ModuleConstants.PREFS_NAME, Context.MODE_WORLD_READABLE);
        } catch (SecurityException | UnsupportedOperationException ignored) {
            return context.getSharedPreferences(ModuleConstants.PREFS_NAME, Context.MODE_PRIVATE);
        }
    }

    public static TranslationConfig loadConfig(SharedPreferences prefs) {
        TranslationConfig def = TranslationConfig.defaults();
        if (prefs == null) {
            return def;
        }
        return new TranslationConfig.Builder()
                .enabled(getBoolSafe(prefs, TranslationConfig.KEY_ENABLED, def.enabled))
                .translateAllEnglish(getBoolSafe(prefs, TranslationConfig.KEY_TRANSLATE_ALL, def.translateAllEnglish))
                .keepOptionNamesEnglish(getBoolSafe(prefs, TranslationConfig.KEY_KEEP_OPTIONS_EN, def.keepOptionNamesEnglish))
                .contentShieldEnabled(getBoolSafe(prefs, TranslationConfig.KEY_CONTENT_SHIELD, def.contentShieldEnabled))
                .captureUntranslated(getBoolSafe(prefs, TranslationConfig.KEY_CAPTURE_UNTRANSLATED, def.captureUntranslated))
                .hookResources(getBoolSafe(prefs, TranslationConfig.KEY_HOOK_RESOURCES, def.hookResources))
                .hookViews(getBoolSafe(prefs, TranslationConfig.KEY_HOOK_VIEWS, def.hookViews))
                .hookComposeLayout(getBoolSafe(prefs, TranslationConfig.KEY_HOOK_COMPOSE, def.hookComposeLayout))
                .hookNotifications(getBoolSafe(prefs, TranslationConfig.KEY_HOOK_NOTIFICATIONS, def.hookNotifications))
                .hookWebView(getBoolSafe(prefs, TranslationConfig.KEY_HOOK_WEBVIEW, def.hookWebView))
                .overlayEnabled(getBoolSafe(prefs, TranslationConfig.KEY_OVERLAY_ENABLED, def.overlayEnabled))
                .overlayStyle(getIntSafe(prefs, TranslationConfig.KEY_OVERLAY_STYLE, def.overlayStyle))
                .overlayOpacity(getIntSafe(prefs, TranslationConfig.KEY_OVERLAY_OPACITY, def.overlayOpacity))
                .build();
    }

    public static void saveConfig(SharedPreferences prefs, TranslationConfig config) {
        if (prefs == null || config == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean(TranslationConfig.KEY_ENABLED, config.enabled);
        editor.putBoolean(TranslationConfig.KEY_TRANSLATE_ALL, config.translateAllEnglish);
        editor.putBoolean(TranslationConfig.KEY_KEEP_OPTIONS_EN, config.keepOptionNamesEnglish);
        editor.putBoolean(TranslationConfig.KEY_CONTENT_SHIELD, config.contentShieldEnabled);
        editor.putBoolean(TranslationConfig.KEY_CAPTURE_UNTRANSLATED, config.captureUntranslated);
        editor.putBoolean(TranslationConfig.KEY_HOOK_RESOURCES, config.hookResources);
        editor.putBoolean(TranslationConfig.KEY_HOOK_VIEWS, config.hookViews);
        editor.putBoolean(TranslationConfig.KEY_HOOK_COMPOSE, config.hookComposeLayout);
        editor.putBoolean(TranslationConfig.KEY_HOOK_NOTIFICATIONS, config.hookNotifications);
        editor.putBoolean(TranslationConfig.KEY_HOOK_WEBVIEW, config.hookWebView);
        editor.putBoolean(TranslationConfig.KEY_OVERLAY_ENABLED, config.overlayEnabled);
        editor.putInt(TranslationConfig.KEY_OVERLAY_STYLE, config.overlayStyle);
        editor.putInt(TranslationConfig.KEY_OVERLAY_OPACITY, config.overlayOpacity);
        // Synchronous commit flushes immediately so LSPosed XSharedPreferences.reload() sees fresh values.
        if (!editor.commit()) {
            editor.apply();
        }
    }

    public static String loadCustomRulesText(SharedPreferences prefs) {
        if (prefs == null) {
            return "";
        }
        try {
            String value = prefs.getString(TranslationConfig.KEY_CUSTOM_RULES_TEXT, "");
            return value != null ? value : "";
        } catch (ClassCastException ignored) {
            return "";
        }
    }

    public static void saveCustomRulesText(SharedPreferences prefs, String text) {
        if (prefs == null) {
            return;
        }
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString(TranslationConfig.KEY_CUSTOM_RULES_TEXT, text != null ? text : "");
        if (!editor.commit()) {
            editor.apply();
        }
    }

    private static boolean getBoolSafe(SharedPreferences prefs, String key, boolean defVal) {
        try {
            return prefs.getBoolean(key, defVal);
        } catch (ClassCastException ignored) {
            return defVal;
        }
    }

    private static int getIntSafe(SharedPreferences prefs, String key, int defVal) {
        try {
            return prefs.getInt(key, defVal);
        } catch (ClassCastException ignored) {
            return defVal;
        }
    }
}
