package com.antigravity.zh.common;

/**
 * Shared constants across the LSPosed hooks, Accessibility overlay, manager UI,
 * and pure-Java translation engine.
 */
public final class ModuleConstants {
    public static final String MODULE_PACKAGE = "com.antigravity.zh";
    public static final String TARGET_PACKAGE = "com.google.android.apps.antigravity";
    public static final String PREFS_NAME = "antigravity_zh_prefs";
    public static final String PROVIDER_AUTHORITY = "com.antigravity.zh.provider";
    public static final String VERSION_NAME = "1.0.1";
    public static final int VERSION_CODE = 101;

    public static final String ASSET_WINDOWS_BASE = "dict/windows-base-zh-CN.json";
    public static final String ASSET_MOBILE_PACK = "dict/mobile-zh-CN.json";
    public static final String ASSET_CORE_WORDS = "dict/core-words.json";
    public static final String ASSET_DYNAMIC_RULES = "dict/dynamic-rules.json";
    public static final String ASSET_CORPUS_META = "dict/corpus-meta.json";
    public static final String ASSET_WEBVIEW_JS = "js/webview-zh.js";

    public static final String ACTION_CONFIG_CHANGED = "com.antigravity.zh.CONFIG_CHANGED";
    public static final String CAPTURE_FILENAME = "ag_zh_untranslated.tsv";

    private ModuleConstants() {
    }
}
