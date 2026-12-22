# Antigravity Android ZH — Shared Architecture & Interface Spec

Project root: `/home/antigravity/antigravity-android-zh`
Application ID: `com.antigravity.zh`
Target Package: `com.google.android.apps.antigravity`
Language: Pure Java (Java 17 source/target bytecode compatible with Android API 29–36 and `d8`) — zero external Maven runtime dependencies so builds succeed deterministically both via `./build.sh` (`aapt2` + `javac` + `d8` + `zipalign` + `apksigner`) and Gradle.

## 1. Directory & File Ownership (Strict — No Overlap)

- **Subagent A (Corpus & Rule Extractor)**:
  - `tools/sync-windows-corpus.mjs`
  - `app/src/main/assets/dict/windows-base-zh-CN.json`
  - `app/src/main/assets/dict/mobile-zh-CN.json`
  - `app/src/main/assets/dict/core-words.json`
  - `app/src/main/assets/dict/dynamic-rules.json`
  - `app/src/main/assets/dict/corpus-meta.json`
  - `THIRD_PARTY_LICENSES.md`

- **Subagent B (Core Engine & Unit Tests)**:
  - `app/src/main/java/com/antigravity/zh/engine/SimpleJson.java`
  - `app/src/main/java/com/antigravity/zh/engine/TranslationConfig.java`
  - `app/src/main/java/com/antigravity/zh/engine/TranslationResult.java`
  - `app/src/main/java/com/antigravity/zh/engine/ContentShield.java`
  - `app/src/main/java/com/antigravity/zh/engine/DynamicRule.java`
  - `app/src/main/java/com/antigravity/zh/engine/DynamicRuleEngine.java`
  - `app/src/main/java/com/antigravity/zh/engine/DictionaryData.java`
  - `app/src/main/java/com/antigravity/zh/engine/TranslationEngine.java`
  - `app/src/main/java/com/antigravity/zh/common/ModuleConstants.java`
  - `app/src/main/java/com/antigravity/zh/common/ModuleStatus.java`
  - `app/src/main/java/com/antigravity/zh/common/PrefsHelper.java`
  - `app/src/main/java/com/antigravity/zh/common/CaptureStore.java`
  - `tests/java/com/antigravity/zh/EngineTestRunner.java`

- **Subagent C (LSPosed Hooks & Accessibility Overlay)**:
  - `xposed-stubs/src/de/robv/android/xposed/...` (compile-only Xposed API 82 stubs — NEVER packaged into APK DEX!)
  - `app/src/main/assets/xposed_init`
  - `app/src/main/assets/js/webview-zh.js`
  - `app/src/main/java/com/antigravity/zh/xposed/AntigravityZhEntry.java`
  - `app/src/main/java/com/antigravity/zh/xposed/HookRuntime.java`
  - `app/src/main/java/com/antigravity/zh/xposed/ResourceHooks.java`
  - `app/src/main/java/com/antigravity/zh/xposed/ViewHooks.java`
  - `app/src/main/java/com/antigravity/zh/xposed/ComposeLayoutHooks.java`
  - `app/src/main/java/com/antigravity/zh/xposed/NotificationHooks.java`
  - `app/src/main/java/com/antigravity/zh/xposed/WebViewHooks.java`
  - `app/src/main/java/com/antigravity/zh/overlay/AntigravityAccessibilityService.java`
  - `app/src/main/java/com/antigravity/zh/overlay/OverlayView.java`

- **Subagent D (Android Manager UI, Manifest, Resources & Build Scripts)**:
  - `app/src/main/AndroidManifest.xml`
  - `app/src/main/java/com/antigravity/zh/ui/MainActivity.java`
  - `app/src/main/java/com/antigravity/zh/ui/EngineHolder.java`
  - `app/src/main/java/com/antigravity/zh/provider/CaptureContentProvider.java`
  - `app/src/main/res/values/strings.xml`
  - `app/src/main/res/values/arrays.xml`
  - `app/src/main/res/values/styles.xml`
  - `app/src/main/res/xml/accessibility_service_config.xml`
  - `app/src/main/res/drawable/ic_launcher_foreground.xml`
  - `app/src/main/res/drawable/ic_launcher_background.xml`
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`
  - `app/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml`
  - `build.sh`
  - `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`

## 2. Asset Schemas (`app/src/main/assets/dict/`)

1. `windows-base-zh-CN.json`: Flat JSON map `{ "English": "中文", ... }` extracted strictly from MIT `src/dictionary.js`.
2. `mobile-zh-CN.json`: Flat JSON map `{ "English": "中文", ... }` for Android mobile UI (`com.google.android.apps.antigravity`) + full-English overrides (e.g. `Request Review` -> `请求审核`, `Turbo` -> `极速自动`, `Needs you` -> `需要处理`, `Remote Agents` -> `远程代理`, `Remote Control` -> `远程控制`, `All devices` -> `全部设备`, `Review Changes` -> `审查更改`, etc.).
3. `core-words.json`: Flat JSON map `{ "lowercase_word": "中文", ... }` merging Windows 118 `coreWords` + safe Android UI vocabulary.
4. `dynamic-rules.json`:
   ```json
   {
     "version": "1.0.0",
     "rules": [
       {
         "id": "r_0001",
         "keys": ["connected"],
         "pattern": "^Connected\\s*·\\s*Direct$",
         "flags": "i",
         "replacement": "已连接 · 局域网直连",
         "translateGroups": []
       }
     ]
   }
   ```
   - `keys`: array of lowercase first-token keys (`"__digit__"`, `"__other__"`, or lowercase word), or `null` / empty array for wildcard rules.
   - `pattern`: Java `java.util.regex.Pattern`-valid regex.
   - `flags`: `""` or `"i"`.
   - `replacement`: `$1`, `$2`, ... group substitutions (literal `$` escaped as `\$` or handled safely by engine).
   - `translateGroups`: optional array of 1-based int group indices to recursively translate before substitution.
5. `corpus-meta.json`:
   ```json
   {
     "upstreamRepo": "antigravity-cn-community/Antigravity-Chinese-Localization",
     "upstreamCommit": "...",
     "upstreamVersion": "2.42.0",
     "syncedAt": "...",
     "windowsEntries": 6887,
     "mobileEntries": 0,
     "coreWords": 0,
     "dynamicRules": 0
   }
   ```

## 3. Exact Java Contracts

### `com.antigravity.zh.common.ModuleConstants`
```java
public final class ModuleConstants {
    public static final String MODULE_PACKAGE = "com.antigravity.zh";
    public static final String TARGET_PACKAGE = "com.google.android.apps.antigravity";
    public static final String PREFS_NAME = "antigravity_zh_prefs";
    public static final String PROVIDER_AUTHORITY = "com.antigravity.zh.provider";
    public static final String VERSION_NAME = "1.0.0";
    public static final int VERSION_CODE = 100;
    public static final String ASSET_WINDOWS_BASE = "dict/windows-base-zh-CN.json";
    public static final String ASSET_MOBILE_PACK = "dict/mobile-zh-CN.json";
    public static final String ASSET_CORE_WORDS = "dict/core-words.json";
    public static final String ASSET_DYNAMIC_RULES = "dict/dynamic-rules.json";
    public static final String ASSET_CORPUS_META = "dict/corpus-meta.json";
    public static final String ASSET_WEBVIEW_JS = "js/webview-zh.js";
    public static final String ACTION_CONFIG_CHANGED = "com.antigravity.zh.CONFIG_CHANGED";
    public static final String CAPTURE_FILENAME = "ag_zh_untranslated.tsv";
}
```

### `com.antigravity.zh.common.ModuleStatus`
```java
public final class ModuleStatus {
    // Hooked by AntigravityZhEntry when LSPosed loads this module into itself
    public static boolean isLSPosedActive() { return false; }
    public static int getXposedApiVersion() { return 0; }
}
```

### `com.antigravity.zh.engine.TranslationConfig`
Fields (all `public final`) + SharedPreferences key constants:
- `KEY_ENABLED = "enabled"` -> `boolean enabled` (default `true`)
- `KEY_TRANSLATE_ALL = "translate_all_english"` -> `boolean translateAllEnglish` (default `true`)
- `KEY_KEEP_OPTIONS_EN = "keep_option_names_english"` -> `boolean keepOptionNamesEnglish` (default `false`)
- `KEY_CONTENT_SHIELD = "content_shield"` -> `boolean contentShieldEnabled` (default `true`)
- `KEY_CAPTURE_UNTRANSLATED = "capture_untranslated"` -> `boolean captureUntranslated` (default `false`)
- `KEY_HOOK_RESOURCES = "hook_resources"` -> `boolean hookResources` (default `true`)
- `KEY_HOOK_VIEWS = "hook_views"` -> `boolean hookViews` (default `true`)
- `KEY_HOOK_COMPOSE = "hook_compose_layout"` -> `boolean hookComposeLayout` (default `true`)
- `KEY_HOOK_NOTIFICATIONS = "hook_notifications"` -> `boolean hookNotifications` (default `true`)
- `KEY_HOOK_WEBVIEW = "hook_webview"` -> `boolean hookWebView` (default `false`)
- `KEY_OVERLAY_ENABLED = "overlay_enabled"` -> `boolean overlayEnabled` (default `false`)
- `KEY_OVERLAY_STYLE = "overlay_style"` -> `int overlayStyle` (default `0`; `0` = cover box, `1` = compact pill)
- `KEY_OVERLAY_OPACITY = "overlay_opacity"` -> `int overlayOpacity` (default `94`)
- `KEY_CUSTOM_RULES_TEXT = "custom_rules_text"` (stored separately via `PrefsHelper`)
- Static factory `TranslationConfig.defaults()` and `Builder` class (`new TranslationConfig.Builder()`).

### `com.antigravity.zh.engine.TranslationResult`
- `public final String text;`
- `public final boolean translated;`
- `public final String source;` (`NONE`, `SHIELDED`, `CUSTOM`, `EXACT`, `MOBILE`, `DYNAMIC`, `SEGMENT`, `CORE_WORDS`, `CACHE`)
- `public final long elapsedNanos;`

### `com.antigravity.zh.engine.ContentShield`
- `public static boolean hasLatinLetters(String s)`
- `public static boolean isProtectedResourceName(String entryName)`
- `public static boolean looksLikeCodeOrPath(String trimmed)`
- `public static boolean shouldSkip(String text, boolean shieldEnabled)`

### `com.antigravity.zh.engine.DictionaryData`
- `public static DictionaryData loadFromStreams(InputStream windowsBase, InputStream mobilePack, InputStream coreWords, InputStream dynamicRules) throws IOException`
- `public static Map<String, String> parseCustomRules(String rawText)`
- `public int getWindowsCount()`, `getMobileCount()`, `getCoreWordCount()`, `getDynamicRuleCount()`, `getTotalExactCount()`

### `com.antigravity.zh.engine.TranslationEngine`
- `public interface UntranslatedListener { void onUntranslated(String layer, String text); }`
- `public TranslationEngine(DictionaryData data, TranslationConfig config)`
- `public void updateConfig(TranslationConfig config)`
- `public void setCustomRules(Map<String, String> customRules)`
- `public void setUntranslatedListener(UntranslatedListener listener)`
- `public TranslationResult translateDetailed(String input)`
- `public String translate(String input)`
- `public String translate(String input, String layerTag)`
- `public String translateFormatTemplate(String template, String layerTag)`
- `public String translateMultiline(String input, String layerTag)`
- `public DictionaryData getDictionaryData()`
- `public TranslationConfig getConfig()`
- `public void clearCache()`

### `com.antigravity.zh.common.PrefsHelper`
- `public static SharedPreferences getModulePrefs(Context context)` (tries `Context.MODE_WORLD_READABLE` wrapped in `SecurityException` catch, falls back to `Context.MODE_PRIVATE`)
- `public static TranslationConfig loadConfig(SharedPreferences prefs)`
- `public static void saveConfig(SharedPreferences prefs, TranslationConfig config)`
- `public static String loadCustomRulesText(SharedPreferences prefs)`
- `public static void saveCustomRulesText(SharedPreferences prefs, String text)`

### `com.antigravity.zh.common.CaptureStore`
- `public static final class Entry { public final String text; public final String layer; public final int count; public final long lastSeenMs; ... }`
- `public CaptureStore(File file)`
- `public synchronized void record(String layer, String text)`
- `public synchronized List<Entry> getEntries()`
- `public synchronized int size()`
- `public synchronized void clear()`
- `public synchronized int importFromText(String rawLogOrLines)`
- `public synchronized String exportAsCustomRulesTemplate()`
- `public synchronized String exportAsJson()`

### `com.antigravity.zh.ui.EngineHolder`
- `public static synchronized TranslationEngine get(Context context)`
- `public static synchronized void reloadConfig(Context context)`
- `public static synchronized CaptureStore getCaptureStore(Context context)`
- `public static synchronized String getCorpusMetaSummary(Context context)`
