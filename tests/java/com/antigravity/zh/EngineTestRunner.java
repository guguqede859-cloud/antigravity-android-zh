package com.antigravity.zh;

import com.antigravity.zh.common.CaptureStore;
import com.antigravity.zh.common.ModuleConstants;
import com.antigravity.zh.common.ModuleStatus;
import com.antigravity.zh.engine.ContentShield;
import com.antigravity.zh.engine.DictionaryData;
import com.antigravity.zh.engine.DynamicRule;
import com.antigravity.zh.engine.DynamicRuleEngine;
import com.antigravity.zh.engine.SimpleJson;
import com.antigravity.zh.engine.TranslationConfig;
import com.antigravity.zh.engine.TranslationEngine;
import com.antigravity.zh.engine.TranslationResult;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standalone pure-Java JVM test suite for Antigravity Android ZH core engine
 * (zero external test framework JARs required).
 *
 * Usage:
 *   java com.antigravity.zh.EngineTestRunner [--assets-dir /path/to/assets/dict]
 */
public final class EngineTestRunner {
    private static int testsRun = 0;
    private static int assertions = 0;
    private static final List<String> failures = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        File assetsDir = null;
        for (int i = 0; i < args.length; i++) {
            if ("--assets-dir".equals(args[i]) && i + 1 < args.length) {
                assetsDir = new File(args[++i]);
            }
        }

        System.out.println("=== Antigravity Android ZH — Core Engine Test Suite ===");

        runTest("ModuleConstants & ModuleStatus", EngineTestRunner::testConstantsAndStatus);
        runTest("SimpleJson RFC 8259 & 400KB+ throughput", EngineTestRunner::testSimpleJson);
        runTest("Exact, Mobile Override, Punctuation & Cache", EngineTestRunner::testExactAndMobilePriority);
        runTest("Custom Rules (Override, Keep-English, Comments)", EngineTestRunner::testCustomRules);
        runTest("Dynamic Rules (Prefix Buckets, 2-Pointer Order, Recursive Groups, $ Safety)", EngineTestRunner::testDynamicRules);
        runTest("Segment Composer & 100%-Hit coreWords (Zero Chinglish)", EngineTestRunner::testSegmentComposerAndCoreWords);
        runTest("ContentShield Immunity & Resource Protection", EngineTestRunner::testContentShield);
        runTest("translateFormatTemplate Specifier Safety", EngineTestRunner::testFormatTemplate);
        runTest("translateMultiline & Untranslated Capture", EngineTestRunner::testMultilineAndCapture);
        runTest("CaptureStore Dedup, Logcat/TSV Import, Export & Eviction", EngineTestRunner::testCaptureStore);
        runTest("Throughput Benchmark (10,000 translations)", EngineTestRunner::testThroughputBenchmark);

        if (assetsDir != null) {
            final File dir = assetsDir;
            runTest("Real Corpus Assets (" + dir.getPath() + ")", () -> testRealCorpusAssets(dir));
        }

        System.out.println("------------------------------------------------------");
        System.out.println("Tests run: " + testsRun + ", Assertions: " + assertions + ", Failures: " + failures.size());
        if (!failures.isEmpty()) {
            for (String f : failures) {
                System.err.println("FAIL: " + f);
            }
            System.exit(1);
        }
        System.out.println("ALL TESTS PASSED!");
    }

    private interface TestBody {
        void run() throws Exception;
    }

    private static void runTest(String name, TestBody body) {
        testsRun++;
        long t0 = System.nanoTime();
        try {
            body.run();
            long ms = (System.nanoTime() - t0) / 1_000_000L;
            System.out.println("[PASS] " + name + " (" + ms + " ms)");
        } catch (Throwable t) {
            failures.add(name + ": " + t.getMessage());
            System.err.println("[FAIL] " + name + " -> " + t);
            t.printStackTrace(System.err);
        }
    }

    private static void assertTrue(boolean cond, String msg) {
        assertions++;
        if (!cond) {
            throw new AssertionError(msg);
        }
    }

    private static void assertFalse(boolean cond, String msg) {
        assertTrue(!cond, msg);
    }

    private static void assertEquals(Object expected, Object actual, String msg) {
        assertions++;
        if (expected == null ? actual != null : !expected.equals(actual)) {
            throw new AssertionError(msg + " | expected=<" + expected + "> actual=<" + actual + ">");
        }
    }

    private static void testConstantsAndStatus() {
        assertEquals("com.antigravity.zh", ModuleConstants.MODULE_PACKAGE, "MODULE_PACKAGE");
        assertEquals("com.google.android.apps.antigravity", ModuleConstants.TARGET_PACKAGE, "TARGET_PACKAGE");
        assertEquals("antigravity_zh_prefs", ModuleConstants.PREFS_NAME, "PREFS_NAME");
        assertEquals("com.antigravity.zh.provider", ModuleConstants.PROVIDER_AUTHORITY, "PROVIDER_AUTHORITY");
        assertFalse(ModuleStatus.isLSPosedActive(), "ModuleStatus default inactive");
        assertEquals(0, ModuleStatus.getXposedApiVersion(), "ModuleStatus default api 0");

        TranslationConfig def = TranslationConfig.defaults();
        assertTrue(def.enabled, "default enabled");
        assertTrue(def.translateAllEnglish, "default translateAllEnglish");
        assertFalse(def.keepOptionNamesEnglish, "default keepOptionNamesEnglish=false");
        assertTrue(def.contentShieldEnabled, "default contentShieldEnabled");
        assertFalse(def.captureUntranslated, "default captureUntranslated=false");
        assertTrue(def.hookResources, "default hookResources");
        assertTrue(def.hookViews, "default hookViews");
        assertTrue(def.hookComposeLayout, "default hookComposeLayout");
        assertTrue(def.hookNotifications, "default hookNotifications");
        assertFalse(def.hookWebView, "default hookWebView=false");
        assertFalse(def.overlayEnabled, "default overlayEnabled=false");
        assertEquals(0, def.overlayStyle, "default overlayStyle");
        assertEquals(94, def.overlayOpacity, "default overlayOpacity");
    }

    private static void testSimpleJson() {
        String sample = "\uFEFF{"
                + "\"str\":\"Hello \\\"世界\\\"\\nLine2\\t\\\\/\\u4e2d\\u6587\\uD83D\\uDE80\","
                + "\"int\":42,"
                + "\"neg\":-123456789012,"
                + "\"float\":3.14e-2,"
                + "\"boolT\":true,"
                + "\"boolF\":false,"
                + "\"nil\":null,"
                + "\"arr\":[1,\"two\",{\"nested\":true}]"
                + "}";
        Map<String, Object> obj = SimpleJson.parseObject(sample);
        assertEquals("Hello \"世界\"\nLine2\t\\/中文\uD83D\uDE80", obj.get("str"), "Unicode & escapes");
        assertEquals(42L, obj.get("int"), "int parse");
        assertEquals(-123456789012L, obj.get("neg"), "negative long parse");
        assertTrue(Math.abs(((Number) obj.get("float")).doubleValue() - 0.0314) < 1e-9, "float parse");
        assertEquals(Boolean.TRUE, obj.get("boolT"), "bool true");
        assertEquals(Boolean.FALSE, obj.get("boolF"), "bool false");
        assertEquals(null, obj.get("nil"), "null parse");

        @SuppressWarnings("unchecked")
        List<Object> arr = (List<Object>) obj.get("arr");
        assertEquals(3, arr.size(), "array length");
        assertEquals("two", arr.get(1), "array element");

        // Round-trip serialization
        String serialized = SimpleJson.toJsonObject(obj);
        Map<String, Object> reparsed = SimpleJson.parseObject(serialized);
        assertEquals(obj.get("str"), reparsed.get("str"), "round-trip str");
        assertEquals(obj.get("int"), reparsed.get("int"), "round-trip int");
        assertEquals(obj.get("boolT"), reparsed.get("boolT"), "round-trip bool");

        // Escape check
        assertEquals("a\\\"b\\\\c\\nd\\u0001", SimpleJson.escape("a\"b\\c\nd\u0001"), "escape control chars");

        // 400KB+ synthetic dictionary parse performance & integrity
        StringBuilder bigJson = new StringBuilder(500_000);
        bigJson.append('{');
        int count = 6500;
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                bigJson.append(',');
            }
            bigJson.append("\"Sample UI Entry Number ").append(i)
                    .append(" With Longer Text\":")
                    .append("\"示例界面条目编号 ").append(i).append(" 完整中文翻译内容\"");
        }
        bigJson.append('}');
        assertTrue(bigJson.length() > 400_000, "synthetic JSON > 400KB");
        Map<String, String> parsedBig = SimpleJson.parseStringMap(bigJson.toString());
        assertEquals(count, parsedBig.size(), "large map entry count");
        assertEquals("示例界面条目编号 4321 完整中文翻译内容",
                parsedBig.get("Sample UI Entry Number 4321 With Longer Text"), "large map lookup");

        // Malformed JSON rejection
        boolean threw = false;
        try {
            SimpleJson.parse("{\"a\": 1} trailing");
        } catch (SimpleJson.JsonException expected) {
            threw = true;
        }
        assertTrue(threw, "trailing chars rejected");

        threw = false;
        try {
            SimpleJson.parse("{\"a\": \"unterminated");
        } catch (SimpleJson.JsonException expected) {
            threw = true;
        }
        assertTrue(threw, "unterminated string rejected");
    }

    private static DictionaryData buildSyntheticDictionary() throws IOException {
        Map<String, String> win = new LinkedHashMap<>();
        win.put("Settings", "设置");
        win.put("Turbo", "加速模式");
        win.put("Request Review", "请求复核");
        win.put("Continue", "继续");
        win.put("Done", "完成");
        win.put("Connected", "已连接");
        win.put("Loading", "加载中");
        win.put("More", "更多");
        win.put("Next", "下一步");
        win.put("Status", "状态");
        win.put("Direct", "直连");
        win.put("Advanced", "高级");
        win.put("Beta", "测试版");
        win.put("Files", "文件");
        win.put("OK", "确定");
        win.put("No", "否");
        win.put("null", "空值");
        win.put("localhost", "本地主机");
        win.put("Review Changes", "审查更改");
        win.put("Connected to %1$s", "已连接到 %1$s");
        win.put("%1$s has %2$d files", "共有 %2$d 个文件属于 %1$s");
        win.put("%s has %d items", "%d 项属于 %s"); // intentionally bad non-positional swap for safety test
        win.put("Loaded %d items", "已加载项目"); // intentionally missing specifier for safety test
        win.put("Count: %d", "数量：%s"); // intentionally wrong specifier type for safety test
        win.put("Progress %d%%", "进度 %d%"); // intentionally stray % for safety test
        win.put("Line One\nLine Two", "第一行\n第二行");

        // Long curated settings description (> 220 chars, <= 500 chars)
        String longDesc = "When enabled, Antigravity automatically synchronizes workspace sessions, "
                + "background agent notifications, approval queues, and terminal diffs across your "
                + "paired desktop and Android devices over an encrypted relay connection for seamless remote control.";
        win.put(longDesc, "启用后，Antigravity 将通过加密中继连接在已配对的桌面与 Android 设备间自动同步工作区会话、后台代理通知、审批队列与终端差异，实现无缝远程控制。");

        Map<String, String> mobile = new LinkedHashMap<>();
        mobile.put("Turbo", "极速自动");
        mobile.put("Request Review", "请求审核");
        mobile.put("Needs you", "需要处理");
        mobile.put("Remote Agents", "远程代理");

        Map<String, String> coreWords = new LinkedHashMap<>();
        coreWords.put("remote", "远程");
        coreWords.put("agent", "代理");
        coreWords.put("history", "历史");
        coreWords.put("all", "全部");
        coreWords.put("device", "设备");
        coreWords.put("active", "活跃");
        coreWords.put("policy", "策略");
        coreWords.put("error", "错误");
        coreWords.put("box", "框");
        coreWords.put("auto", "自动");
        coreWords.put("save", "保存");

        String dynamicJson = "{\n"
                + "  \"version\": \"1.0.0\",\n"
                + "  \"rules\": [\n"
                + "    {\n"
                + "      \"id\": \"r_invalid\",\n"
                + "      \"keys\": [\"broken\"],\n"
                + "      \"pattern\": \"^Broken([unclosed\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"不应该崩溃\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_wild_first\",\n"
                + "      \"keys\": [],\n"
                + "      \"pattern\": \"^PriorityCheck: (.+)$\",\n"
                + "      \"flags\": \"\",\n"
                + "      \"replacement\": \"通配优先:$1\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_bucket_after_wild\",\n"
                + "      \"keys\": [\"prioritycheck\"],\n"
                + "      \"pattern\": \"^PriorityCheck: (.+)$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"分桶靠后:$1\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_bucket_before_wild\",\n"
                + "      \"keys\": [\"bucketfirst\"],\n"
                + "      \"pattern\": \"^BucketFirst: (.+)$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"分桶优先:$1\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_wild_after_bucket\",\n"
                + "      \"keys\": null,\n"
                + "      \"pattern\": \"^BucketFirst: (.+)$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"通配靠后:$1\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_connected_direct\",\n"
                + "      \"keys\": [\"connected\"],\n"
                + "      \"pattern\": \"^Connected\\\\s*·\\\\s*Direct$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"已连接 · 局域网直连\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_digit_files\",\n"
                + "      \"keys\": [\"__digit__\"],\n"
                + "      \"pattern\": \"^(\\\\d+)\\\\s+files?\\\\s+changed$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"已更改 $1 个文件\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_recursive_wrap\",\n"
                + "      \"keys\": [\"mode\"],\n"
                + "      \"pattern\": \"^Mode\\\\s+(.+)$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"模式：$1\",\n"
                + "      \"translateGroups\": [1]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_recursive_outer\",\n"
                + "      \"keys\": [\"active\"],\n"
                + "      \"pattern\": \"^Active\\\\s+\\\\[(.+)\\\\]$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"当前 [$1]\",\n"
                + "      \"translateGroups\": [1]\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_dollar_safe\",\n"
                + "      \"keys\": [\"cost\"],\n"
                + "      \"pattern\": \"^Cost:\\\\s*(.+)$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"费用：$1\",\n"
                + "      \"translateGroups\": []\n"
                + "    },\n"
                + "    {\n"
                + "      \"id\": \"r_other_parens\",\n"
                + "      \"keys\": [\"__other__\"],\n"
                + "      \"pattern\": \"^\\\\((\\\\d+)\\\\s+pending\\\\)$\",\n"
                + "      \"flags\": \"i\",\n"
                + "      \"replacement\": \"($1 项待处理)\",\n"
                + "      \"translateGroups\": []\n"
                + "    }\n"
                + "  ]\n"
                + "}";

        return DictionaryData.loadFromStreams(
                utf8Stream(SimpleJson.toJsonObject(win)),
                utf8Stream(SimpleJson.toJsonObject(mobile)),
                utf8Stream(SimpleJson.toJsonObject(coreWords)),
                utf8Stream(dynamicJson)
        );
    }

    private static InputStream utf8Stream(String s) {
        return new ByteArrayInputStream(s.getBytes(StandardCharsets.UTF_8));
    }

    private static void testExactAndMobilePriority() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        assertTrue(data.getWindowsCount() > 15, "windows count");
        assertEquals(4, data.getMobileCount(), "mobile count");
        assertEquals(11, data.getCoreWordCount(), "core words count");
        assertEquals(10, data.getDynamicRuleCount(), "invalid regex skipped (11 -> 10)");

        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());

        // Windows exact
        TranslationResult rWin = engine.translateDetailed("Settings");
        assertTrue(rWin.translated, "Settings translated");
        assertEquals("设置", rWin.text, "Settings text");
        assertEquals(TranslationResult.SOURCE_EXACT, rWin.source, "Settings source EXACT");

        // Cache hit on second call
        TranslationResult rCache = engine.translateDetailed("Settings");
        assertTrue(rCache.translated, "Settings cached translated");
        assertEquals("设置", rCache.text, "Settings cached text");
        assertEquals(TranslationResult.SOURCE_CACHE, rCache.source, "Settings source CACHE");

        // Mobile pack overrides Windows base
        TranslationResult rMob = engine.translateDetailed("Turbo");
        assertEquals("极速自动", rMob.text, "Mobile overrides Turbo");
        assertEquals(TranslationResult.SOURCE_MOBILE, rMob.source, "Turbo source MOBILE");

        TranslationResult rMob2 = engine.translateDetailed("Request Review");
        assertEquals("请求审核", rMob2.text, "Mobile overrides Request Review");
        assertEquals(TranslationResult.SOURCE_MOBILE, rMob2.source, "Request Review source MOBILE");

        // Whitespace preservation & normalization
        assertEquals("  请求审核  ", engine.translate("  Request Review  "), "preserve surrounding spaces");
        assertEquals("请求审核", engine.translate("Request   Review"), "normalize internal whitespace");

        // Case-insensitive lowerMap lookup
        assertEquals("请求审核", engine.translate("request review"), "lowerMap match");
        // Unsafe 1-2 char keys excluded from lowerMap (exact "OK" works, lowercase "ok" does not!)
        assertEquals("确定", engine.translate("OK"), "exact OK matches");
        assertEquals("ok", engine.translate("ok"), "2-char lowercase ok excluded from lowerMap");
        // Unsafe code tokens excluded from lowerMap ("null" exact works, "NULL" via lowerMap does not!)
        assertEquals("NULL", engine.translate("NULL"), "code token excluded from lowerMap");

        // Long curated description (> 220 chars) STILL translates before ContentShield!
        String longDesc = "When enabled, Antigravity automatically synchronizes workspace sessions, "
                + "background agent notifications, approval queues, and terminal diffs across your "
                + "paired desktop and Android devices over an encrypted relay connection for seamless remote control.";
        assertTrue(longDesc.length() > 220, "curated description > 220 chars");
        TranslationResult rLong = engine.translateDetailed(longDesc);
        assertTrue(rLong.translated, "long curated description translates");
        assertEquals(TranslationResult.SOURCE_EXACT, rLong.source, "long curated source EXACT");

        // Trailing punctuation strip & CJK mapping
        assertEquals("设置：", engine.translate("Settings:"), "colon -> CJK colon");
        assertEquals("继续？", engine.translate("Continue?"), "question -> CJK question");
        assertEquals("完成！", engine.translate("Done!"), "excl -> CJK excl");
        assertEquals("已连接。", engine.translate("Connected."), "period -> CJK period");
        assertEquals("加载中...", engine.translate("Loading..."), "ellipsis preserved");
        assertEquals("更多 ›", engine.translate("More ›"), "chevron preserved");
        assertEquals("下一步 →", engine.translate("Next →"), "arrow preserved");

        // Non-Latin fast short-circuit
        TranslationResult rZh = engine.translateDetailed("已经是中文 123");
        assertFalse(rZh.translated, "Chinese untouched");
        assertEquals(TranslationResult.SOURCE_NONE, rZh.source, "Chinese source NONE");

        // keepOptionNamesEnglish toggle
        engine.updateConfig(TranslationConfig.defaults().toBuilder().keepOptionNamesEnglish(true).build());
        TranslationResult rKeepOpt = engine.translateDetailed("Turbo");
        assertFalse(rKeepOpt.translated, "keepOptionNamesEnglish keeps Turbo");
        assertEquals("Turbo", rKeepOpt.text, "Turbo stays English");
        assertEquals("Request Review", engine.translate("Request Review"), "Request Review stays English");
        assertEquals("设置", engine.translate("Settings"), "Non-option Settings still translates");

        // Disabled engine short-circuit
        engine.updateConfig(TranslationConfig.defaults().toBuilder().enabled(false).build());
        assertEquals("Settings", engine.translate("Settings"), "disabled engine returns original");
    }

    private static void testCustomRules() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());

        String rawRules = "# Comment line\n"
                + "// Another comment\n"
                + "\n"
                + "Turbo = 涡轮增压\n"
                + "Request Review\n"
                + "Settings =\n"
                + "Custom Label = 自定义标签\n";
        Map<String, String> parsed = DictionaryData.parseCustomRules(rawRules);
        assertEquals(4, parsed.size(), "parsed 4 custom rules");
        assertEquals("涡轮增压", parsed.get("Turbo"), "override value");
        assertEquals("", parsed.get("Request Review"), "bare line -> empty keep-original");
        assertEquals("", parsed.get("Settings"), "empty RHS -> empty keep-original");

        engine.setCustomRules(parsed);

        TranslationResult rOverride = engine.translateDetailed("Turbo");
        assertTrue(rOverride.translated, "custom override translated");
        assertEquals("涡轮增压", rOverride.text, "custom override beats mobile");
        assertEquals(TranslationResult.SOURCE_CUSTOM, rOverride.source, "custom source");

        TranslationResult rKeepBare = engine.translateDetailed("Request Review");
        assertFalse(rKeepBare.translated, "bare custom line keeps English");
        assertEquals("Request Review", rKeepBare.text, "Request Review kept in English");
        assertEquals(TranslationResult.SOURCE_CUSTOM, rKeepBare.source, "keep-original source CUSTOM");

        TranslationResult rKeepEmpty = engine.translateDetailed("Settings");
        assertFalse(rKeepEmpty.translated, "empty RHS keeps English");
        assertEquals("Settings", rKeepEmpty.text, "Settings kept in English");

        assertEquals("  自定义标签  ", engine.translate("  Custom Label  "), "custom rule whitespace preserved");
    }

    private static void testDynamicRules() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());

        // Prefix bucketed exact match
        TranslationResult r1 = engine.translateDetailed("Connected · Direct");
        assertEquals("已连接 · 局域网直连", r1.text, "Connected · Direct via dynamic rule");
        assertEquals(TranslationResult.SOURCE_DYNAMIC, r1.source, "source DYNAMIC");

        // __digit__ bucket
        assertEquals("已更改 12 个文件", engine.translate("12 files changed"), "__digit__ rule");
        assertEquals("已更改 1 个文件", engine.translate("1 file changed"), "__digit__ singular");

        // __other__ bucket
        assertEquals("(5 项待处理)", engine.translate("(5 pending)"), "__other__ rule");

        // Order-preserving two-pointer merge: wildcard before bucket wins; bucket before wildcard wins!
        assertEquals("通配优先:abc", engine.translate("PriorityCheck: abc"), "wildcard orderIndex < bucket orderIndex");
        assertEquals("分桶优先:xyz", engine.translate("BucketFirst: xyz"), "bucket orderIndex < wildcard orderIndex");

        // Recursive translateGroups (1 level and 2 levels!)
        assertEquals("模式：极速自动", engine.translate("Mode Turbo"), "translateGroups depth 1");
        assertEquals("当前 [模式：极速自动]", engine.translate("Active [Mode Turbo]"), "translateGroups depth 2");

        // Depth guard: infinite self-matching rule must terminate cleanly
        DynamicRule selfLoop = DynamicRuleEngine.compileRule(
                "r_loop", 0, Collections.singletonList("loop"),
                "^Loop (.+)$", "i", "Loop $1", new int[] {1});
        DictionaryData loopData = DictionaryData.fromMaps(null, null, null, Collections.singletonList(selfLoop));
        TranslationEngine loopEngine = new TranslationEngine(loopData, TranslationConfig.defaults());
        assertEquals("Loop test", loopEngine.translate("Loop test"), "self-loop guarded by depth <= 2");

        // Crash-proof $ and \ inside captured group (no Matcher.appendReplacement crash!)
        assertEquals("费用：$100\\day", engine.translate("Cost: $100\\day"), "safe $ and \\ in captured group");
        assertEquals("费用：%1$s", engine.translate("Cost: %1$s"), "safe %1$s in captured group");
    }

    private static void testSegmentComposerAndCoreWords() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());

        // Segment Composer: parenthetical A (B)
        TranslationResult rParen = engine.translateDetailed("Review Changes (Beta)");
        assertEquals("审查更改 (测试版)", rParen.text, "parenthetical both translated");
        assertEquals(TranslationResult.SOURCE_SEGMENT, rParen.source, "source SEGMENT");
        assertEquals("文件 (3)", engine.translate("Files (3)"), "parenthetical with number");

        // Segment Composer: delimiters
        assertEquals("状态：已连接", engine.translate("Status: Connected"), "colon separator");
        assertEquals("设置 > 高级", engine.translate("Settings > Advanced"), "chevron separator");
        assertEquals("继续 → 完成", engine.translate("Continue → Done"), "arrow separator");
        assertEquals("设置 | 高级", engine.translate("Settings | Advanced"), "pipe separator");
        assertEquals("已连接 • Pixel 9", engine.translate("Connected • Pixel 9"), "partial proper-noun segment");

        // Segment Composer MUST ABORT when any segment looks like code or path!
        assertEquals("Status: NullPointerException", engine.translate("Status: NullPointerException"), "abort on PascalCase code");
        assertEquals("Status: /usr/local/bin", engine.translate("Status: /usr/local/bin"), "abort on Unix path");
        assertEquals("Status: hook_compose_layout", engine.translate("Status: hook_compose_layout"), "abort on snake_case");
        assertEquals("Status: MainActivity.java", engine.translate("Status: MainActivity.java"), "abort on filename");
        assertEquals("UnknownA · UnknownB", engine.translate("UnknownA · UnknownB"), "abort when 0 segments match");

        // 100%-Hit Guarded coreWords Phrase Translator
        TranslationResult rCw1 = engine.translateDetailed("Remote History");
        assertEquals("远程历史", rCw1.text, "coreWords 2-word phrase");
        assertEquals(TranslationResult.SOURCE_CORE_WORDS, rCw1.source, "source CORE_WORDS");

        assertEquals("全部设备", engine.translate("All Devices"), "coreWords plural -s");
        assertEquals("活跃策略", engine.translate("Active Policies"), "coreWords plural -ies -> -y");
        assertEquals("错误框", engine.translate("Error Boxes"), "coreWords plural -es");
        assertEquals("远程历史：", engine.translate("Remote History:"), "coreWords with trailing colon");
        assertEquals("2 远程代理", engine.translate("2 Remote Agents"), "coreWords with number");
        assertEquals("自动保存", engine.translate("Auto-Save"), "coreWords hyphenated compound");

        // CRITICAL: Zero half-translated Chinglish when ANY word is unknown!
        TranslationResult rHalf = engine.translateDetailed("Remote Flubber");
        assertFalse(rHalf.translated, "half-known phrase MUST NOT translate");
        assertEquals("Remote Flubber", rHalf.text, "zero half-translated Chinglish");

        // Disable translateAllEnglish -> neither Segment Composer nor coreWords runs!
        engine.updateConfig(TranslationConfig.defaults().toBuilder().translateAllEnglish(false).build());
        assertEquals("Review Changes (Beta)", engine.translate("Review Changes (Beta)"), "segment disabled when translateAllEnglish=false");
        assertEquals("Remote History", engine.translate("Remote History"), "coreWords disabled when translateAllEnglish=false");
        assertEquals("设置", engine.translate("Settings"), "exact still works when translateAllEnglish=false");
    }

    private static void testContentShield() throws Exception {
        // Code/path/URL/email/identifier/shortcut/version -> MUST shield
        String[] shieldedSamples = new String[] {
                "https://github.com/antigravity-cn-community/Antigravity-Chinese-Localization",
                "http://localhost:8080/api",
                "ws://127.0.0.1:9000",
                "content://com.antigravity.zh.provider/captures",
                "mailto:dev@example.com",
                "alice.dev@example.org",
                "/home/antigravity/src/MainActivity.java",
                "C:\\Users\\Dev\\Projects\\app.ts",
                "./build.sh",
                "app/src/main/java/Foo.java",
                "package.json",
                ".gitignore",
                "550e8400-e29b-41d4-a716-446655440000",
                "a1b2c3d4e5",
                "0xdeadbeef",
                "v2.42.1",
                "1.0.0-beta.1",
                "--release 17",
                "-rf",
                "Ctrl+Shift+P",
                "Cmd+K",
                "⌘K",
                "translateFormatTemplate",
                "hook_compose_layout",
                "MAX_CACHE_SIZE",
                "com.google.android.apps.antigravity",
                "MainActivity",
                "const fn = (x) => { return x + 1; }",
                "SELECT id, name FROM users WHERE active = 1",
                "import java.util.List;",
                "{\"enabled\": true}",
                "System.out.println(\"hello\");",
                "at com.antigravity.zh.Engine.run(Engine.java:42)",
                "```java\nint x = 1;\n```"
        };
        for (String sample : shieldedSamples) {
            assertTrue(ContentShield.looksLikeCodeOrPath(sample), "MUST shield: " + sample);
            assertTrue(ContentShield.shouldSkip(sample, true), "shouldSkip true for: " + sample);
        }

        // Normal UI strings -> MUST NOT shield
        String[] uiSamples = new String[] {
                "Request Review",
                "Settings",
                "Yes/No",
                "Auto-save",
                "Connected · Direct",
                "%1$s connected",
                "Updated %d minutes ago",
                "Loading...",
                "Settings > Advanced",
                "Review Changes (Beta)",
                "3 files changed"
        };
        for (String ui : uiSamples) {
            assertFalse(ContentShield.looksLikeCodeOrPath(ui), "MUST NOT shield UI string: " + ui);
            assertFalse(ContentShield.shouldSkip(ui, true), "shouldSkip false for UI string: " + ui);
        }

        // Long uncurated AI prose (> 220 chars)
        String prose = "Here is a detailed explanation of why the distributed consensus algorithm requires "
                + "a strict quorum of nodes before committing state transitions to durable storage, "
                + "along with several recommendations for tuning heartbeat timeouts under flaky mobile networks.";
        assertTrue(prose.length() > 220, "prose length > 220");
        assertTrue(ContentShield.shouldSkip(prose, true), "long prose skipped when shield enabled");
        assertFalse(ContentShield.shouldSkip(prose, false), "long prose not skipped when shield disabled");

        // Protected Android resource names vs UI resource names
        String[] protectedRes = new String[] {
                "firebase_database_url",
                "google_api_key",
                "pref_key_dark_mode",
                "notification_channel_id",
                "content_provider_authority",
                "oauth_redirect_uri",
                "font_family_medium",
                "analytics_event_click",
                "deep_link_route_chat",
                "mime_type_json",
                "regex_email_validator",
                "app_package_name",
                "path_password_eye",
                "token_refresh_endpoint"
        };
        for (String r : protectedRes) {
            assertTrue(ContentShield.isProtectedResourceName(r), "MUST protect resource: " + r);
        }

        String[] uiRes = new String[] {
                "settings_title",
                "action_search",
                "font_size_label",
                "review_changes",
                "google_sign_in_button",
                "error_network_timeout",
                "button_approve",
                "remote_agents_empty_message"
        };
        for (String r : uiRes) {
            assertFalse(ContentShield.isProtectedResourceName(r), "MUST allow UI resource: " + r);
        }

        // Verify longMissCache kicks in for shielded long prose
        DictionaryData data = buildSyntheticDictionary();
        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());
        TranslationResult firstProse = engine.translateDetailed(prose);
        assertEquals(TranslationResult.SOURCE_SHIELDED, firstProse.source, "first long prose SHIELDED");
        TranslationResult secondProse = engine.translateDetailed(prose);
        assertEquals(TranslationResult.SOURCE_CACHE, secondProse.source, "second long prose hit longMissCache");
    }

    private static void testFormatTemplate() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());

        // Valid positional preservation
        assertEquals("已连接到 %1$s",
                engine.translateFormatTemplate("Connected to %1$s", "RES"),
                "valid %1$s template");

        // Valid positional reordering
        assertEquals("共有 %2$d 个文件属于 %1$s",
                engine.translateFormatTemplate("%1$s has %2$d files", "RES"),
                "valid positional reorder");

        // Bad non-positional swap -> MUST reject and return original!
        assertEquals("%s has %d items",
                engine.translateFormatTemplate("%s has %d items", "RES"),
                "reject swapped non-positional %s/%d");

        // Missing specifier -> MUST reject!
        assertEquals("Loaded %d items",
                engine.translateFormatTemplate("Loaded %d items", "RES"),
                "reject dropped specifier");

        // Mismatched type (%d -> %s) -> MUST reject!
        assertEquals("Count: %d",
                engine.translateFormatTemplate("Count: %d", "RES"),
                "reject mismatched specifier type");

        // Stray % (%% -> %) -> MUST reject!
        assertEquals("Progress %d%%",
                engine.translateFormatTemplate("Progress %d%%", "RES"),
                "reject stray unescaped %");

        // Verify String.format actually succeeds on all returned outputs!
        assertEquals("已连接到 Pixel", String.format(engine.translateFormatTemplate("Connected to %1$s", "RES"), "Pixel"), "String.format valid 1");
        assertEquals("共有 5 个文件属于 工作区", String.format(engine.translateFormatTemplate("%1$s has %2$d files", "RES"), "工作区", 5), "String.format valid 2");
        assertEquals("foo has 3 items", String.format(engine.translateFormatTemplate("%s has %d items", "RES"), "foo", 3), "String.format fallback safe");
    }

    private static void testMultilineAndCapture() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        TranslationConfig cfg = TranslationConfig.defaults().toBuilder()
                .captureUntranslated(true)
                .build();
        TranslationEngine engine = new TranslationEngine(data, cfg);

        List<String> captured = new ArrayList<>();
        engine.setUntranslatedListener((layer, text) -> captured.add(layer + "|" + text));

        // Compose merged node multiline translation
        String composeNode = "Remote Agents\nConnected · Direct\n3 files changed\nUnseen Mobile Label";
        String expectedNode = "远程代理\n已连接 · 局域网直连\n已更改 3 个文件\nUnseen Mobile Label";
        assertEquals(expectedNode, engine.translateMultiline(composeNode, "COMPOSE"), "Compose multiline");

        // Verbatim multiline exact dictionary entry wins over line split
        assertEquals("第一行\n第二行", engine.translateMultiline("Line One\nLine Two", "VIEW"), "verbatim multiline");

        // Fenced code block inside multiline stays untouched
        String withCode = "Settings\n```java\nSettings();\n```\nContinue";
        String expectedWithCode = "设置\n```java\nSettings();\n```\n继续";
        assertEquals(expectedWithCode, engine.translateMultiline(withCode, "COMPOSE"), "fenced code preserved");

        // Capture dedup & shielding check
        engine.translate("Unseen Mobile Label", "COMPOSE"); // duplicate, should NOT re-fire
        engine.translate("https://example.com/should-not-capture", "VIEW"); // shielded
        engine.translate("hook_compose_layout", "VIEW"); // shielded identifier
        engine.translate("Another Missing Label", "VIEW");

        assertEquals(2, captured.size(), "captured exactly 2 deduplicated non-shielded misses");
        assertEquals("COMPOSE|Unseen Mobile Label", captured.get(0), "capture 1");
        assertEquals("VIEW|Another Missing Label", captured.get(1), "capture 2");
    }

    private static void testCaptureStore() throws Exception {
        File tmpFile = File.createTempFile("ag_zh_capture_test_", ".tsv");
        tmpFile.delete(); // start clean
        try {
            CaptureStore store = new CaptureStore(tmpFile);
            store.record("VIEW", "First Missing Label");
            Thread.sleep(5);
            store.record("COMPOSE", "Second Missing Label");
            store.record("COMPOSE", "Second Missing Label");
            Thread.sleep(5);
            store.record("VIEW", "Label\tWith\nSpecial\\Chars");
            store.record("VIEW", "纯中文不记录"); // no Latin -> ignored

            assertEquals(3, store.size(), "3 unique Latin entries recorded");
            List<CaptureStore.Entry> entries = store.getEntries();
            assertEquals("Label\tWith\nSpecial\\Chars", entries.get(0).text, "sorted by lastSeenMs desc");
            assertEquals(2, findEntry(entries, "Second Missing Label").count, "dedup count incremented");

            // Reload from disk TSV and verify persistence
            CaptureStore reloaded = new CaptureStore(tmpFile);
            assertEquals(3, reloaded.size(), "reloaded 3 entries from TSV");
            assertEquals("Label\tWith\nSpecial\\Chars",
                    findEntry(reloaded.getEntries(), "Label\tWith\nSpecial\\Chars").text,
                    "escaped TSV round-trip");

            // Export as custom rules template -> parse back cleanly
            String template = reloaded.exportAsCustomRulesTemplate();
            assertTrue(template.contains("Second Missing Label = "), "template contains entry");
            Map<String, String> parsedRules = DictionaryData.parseCustomRules(template);
            assertTrue(parsedRules.containsKey("Second Missing Label"), "template parseable by parseCustomRules");

            // Export as JSON -> parse back cleanly
            String json = reloaded.exportAsJson();
            Map<String, Object> parsedJson = SimpleJson.parseObject(json);
            assertEquals(3L, parsedJson.get("count"), "JSON count");

            // Import from mixed logcat dump (noise lines ignored when [AG-ZH][MISS] present)
            String logcat = "12-22 10:00:01.100  1000  1000 I ActivityManager: Start proc com.google.android.apps.antigravity\n"
                    + "12-22 10:00:02.200  1000  1000 I LSPosed-Bridge: [AG-ZH][MISS][VIEW] Approve Plan\n"
                    + "12-22 10:00:02.250  1000  1000 I LSPosed-Bridge: [AG-ZH][MISS] layer=NOTIF text=Agent Finished Task\n"
                    + "12-22 10:00:03.000  1000  1000 D SurfaceFlinger: unrelated noise\n";
            int importedLog = reloaded.importFromText(logcat);
            assertEquals(2, importedLog, "imported 2 logcat miss lines, ignored noise");
            assertEquals("VIEW", findEntry(reloaded.getEntries(), "Approve Plan").layer, "parsed [VIEW] layer");
            assertEquals("NOTIF", findEntry(reloaded.getEntries(), "Agent Finished Task").layer, "parsed layer=NOTIF");

            // Import from raw lines & TSV
            int importedRaw = reloaded.importFromText("# comment\nRaw Imported Button\n5\t1700000000000\tRES\tFrom Tsv Entry\n");
            assertEquals(2, importedRaw, "imported 1 raw + 1 TSV");
            assertEquals(5, findEntry(reloaded.getEntries(), "From Tsv Entry").count, "TSV count preserved");

            // Cap eviction at 500 entries
            reloaded.clear();
            assertEquals(0, reloaded.size(), "cleared");
            StringBuilder bulk = new StringBuilder();
            for (int i = 0; i < 520; i++) {
                bulk.append("Missing Label Item ").append(i).append('\n');
            }
            reloaded.importFromText(bulk.toString());
            assertEquals(CaptureStore.MAX_ENTRIES, reloaded.size(), "capped at 500 entries");
        } finally {
            tmpFile.delete();
        }
    }

    private static CaptureStore.Entry findEntry(List<CaptureStore.Entry> list, String text) {
        for (CaptureStore.Entry e : list) {
            if (text.equals(e.text)) {
                return e;
            }
        }
        throw new AssertionError("Entry not found: " + text);
    }

    private static void testThroughputBenchmark() throws Exception {
        DictionaryData data = buildSyntheticDictionary();
        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());
        String[] inputs = new String[] {
                "Settings",
                "Turbo",
                "Request Review",
                "Connected · Direct",
                "5 files changed",
                "Review Changes (Beta)",
                "Remote History",
                "Remote Flubber",
                "https://example.com/docs",
                "hook_compose_layout"
        };

        // Warmup
        for (int i = 0; i < 500; i++) {
            engine.translate(inputs[i % inputs.length]);
        }
        engine.clearCache();

        int iterations = 10_000;
        long t0 = System.nanoTime();
        for (int i = 0; i < iterations; i++) {
            String s = (i < 1000) ? ("Unique Label " + i) : inputs[i % inputs.length];
            engine.translate(s);
        }
        long elapsedMs = Math.max(1L, (System.nanoTime() - t0) / 1_000_000L);
        long opsPerSec = (iterations * 1000L) / elapsedMs;
        System.out.println("       Benchmark: " + iterations + " translations in " + elapsedMs
                + " ms (" + opsPerSec + " ops/sec)");
        assertTrue(elapsedMs < 2000L, "10,000 translations must complete well under 2s (took " + elapsedMs + "ms)");
    }

    private static void testRealCorpusAssets(File assetsDir) throws Exception {
        File winFile = new File(assetsDir, "windows-base-zh-CN.json");
        File mobFile = new File(assetsDir, "mobile-zh-CN.json");
        File coreFile = new File(assetsDir, "core-words.json");
        File dynFile = new File(assetsDir, "dynamic-rules.json");
        assertTrue(winFile.isFile(), "missing " + winFile);
        assertTrue(mobFile.isFile(), "missing " + mobFile);
        assertTrue(coreFile.isFile(), "missing " + coreFile);
        assertTrue(dynFile.isFile(), "missing " + dynFile);

        DictionaryData data;
        try (InputStream w = new FileInputStream(winFile);
             InputStream m = new FileInputStream(mobFile);
             InputStream c = new FileInputStream(coreFile);
             InputStream d = new FileInputStream(dynFile)) {
            data = DictionaryData.loadFromStreams(w, m, c, d);
        }

        System.out.println("       Real corpus loaded: windows=" + data.getWindowsCount()
                + ", mobile=" + data.getMobileCount()
                + ", totalExact=" + data.getTotalExactCount()
                + ", coreWords=" + data.getCoreWordCount()
                + ", dynamicRules=" + data.getDynamicRuleCount());

        assertTrue(data.getWindowsCount() > 5000, "real windows corpus > 5000 entries");
        assertTrue(data.getMobileCount() > 20, "real mobile pack > 20 entries");
        assertTrue(data.getCoreWordCount() > 50, "real core words > 50 entries");
        assertTrue(data.getDynamicRuleCount() > 10, "real dynamic rules > 10 entries");

        TranslationEngine engine = new TranslationEngine(data, TranslationConfig.defaults());
        String[] mustTranslate = new String[] {
                "Settings",
                "Request Review",
                "Turbo",
                "Review Changes",
                "Remote Agents",
                "All devices",
                "Needs you",
                "Remote Control",
                "Connected · Direct on your local network",
                "Connected · Relayed remotely",
                "Connecting to MacBook Pro...",
                "Connected to WSL: Ubuntu",
                "Offline · Last seen 5 minutes ago",
                "Unpair Pixel 9?"
        };
        for (String s : mustTranslate) {
            TranslationResult r = engine.translateDetailed(s);
            assertTrue(r.translated, "Real corpus must translate: " + s);
            System.out.println("       \"" + s + "\" -> \"" + r.text + "\" [" + r.source + "]");
        }

        // Verify recursive translateGroups worked on real rule r_0008 ("Offline · Last seen 5 minutes ago")
        String offline = engine.translate("Offline · Last seen 5 minutes ago");
        assertTrue(offline.contains("离线") && offline.contains("5") && !offline.contains("minutes"),
                "Real recursive translateGroups translated time phrase: " + offline);

        // ContentShield must still protect code/URLs against the real corpus
        assertEquals("https://github.com/google/antigravity",
                engine.translate("https://github.com/google/antigravity"),
                "URL shielded on real corpus");
        assertEquals("/data/local/tmp/test.apk",
                engine.translate("/data/local/tmp/test.apk"),
                "Path shielded on real corpus");

        // Real-corpus 10,000-call benchmark
        engine.clearCache();
        long t0 = System.nanoTime();
        for (int i = 0; i < 10_000; i++) {
            engine.translate(mustTranslate[i % mustTranslate.length]);
        }
        long elapsedMs = Math.max(1L, (System.nanoTime() - t0) / 1_000_000L);
        System.out.println("       Real-corpus 10,000 translations: " + elapsedMs + " ms ("
                + (10_000L * 1000L / elapsedMs) + " ops/sec)");
        assertTrue(elapsedMs < 2000L, "Real-corpus 10,000 translations < 2s");
    }
}
