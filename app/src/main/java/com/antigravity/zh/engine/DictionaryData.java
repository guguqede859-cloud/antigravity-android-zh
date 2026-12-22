package com.antigravity.zh.engine;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Immutable dictionary bundle holding Windows base entries, Android mobile pack
 * overrides, core words, and compiled prefix-bucketed dynamic regex rules.
 */
public final class DictionaryData {
    private static final Set<String> UNSAFE_LOWER_SINGLE_TOKENS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "null", "true", "false", "void", "int", "var", "let", "const",
            "nan", "undefined", "stdin", "stdout", "stderr", "utf8", "utf-8",
            "json", "xml", "yaml", "html", "css", "http", "https", "ftp", "ssh",
            "localhost", "bash", "zsh", "sudo", "chmod", "chown", "grep", "curl", "wget"
    )));

    private final Map<String, String> windowsMap;
    private final Map<String, String> mobileMap;
    private final Map<String, String> windowsNormMap;
    private final Map<String, String> mobileNormMap;
    private final Map<String, String> windowsLowerMap;
    private final Map<String, String> mobileLowerMap;
    private final Map<String, String> coreWordsMap;
    private final DynamicRuleEngine dynamicRuleEngine;
    private final int totalExactCount;

    private DictionaryData(
            Map<String, String> windowsRaw,
            Map<String, String> mobileRaw,
            Map<String, String> coreWordsRaw,
            List<DynamicRule> rules) {
        Map<String, String> winExact = new HashMap<>();
        Map<String, String> winNorm = new HashMap<>();
        Map<String, String> winLower = new HashMap<>();
        populateExactIndexes(windowsRaw, winExact, winNorm, winLower);

        Map<String, String> mobExact = new HashMap<>();
        Map<String, String> mobNorm = new HashMap<>();
        Map<String, String> mobLower = new HashMap<>();
        populateExactIndexes(mobileRaw, mobExact, mobNorm, mobLower);

        Set<String> mergedKeys = new HashSet<>(winExact.size() + mobExact.size());
        mergedKeys.addAll(winExact.keySet());
        mergedKeys.addAll(mobExact.keySet());
        this.totalExactCount = mergedKeys.size();

        Map<String, String> coreWords = new HashMap<>();
        if (coreWordsRaw != null) {
            for (Map.Entry<String, String> e : coreWordsRaw.entrySet()) {
                if (e.getKey() == null || e.getValue() == null) {
                    continue;
                }
                String k = e.getKey().trim().toLowerCase(Locale.ROOT);
                String v = e.getValue().trim();
                if (!k.isEmpty() && !v.isEmpty()) {
                    coreWords.put(k, v);
                }
            }
        }

        this.windowsMap = Collections.unmodifiableMap(winExact);
        this.mobileMap = Collections.unmodifiableMap(mobExact);
        this.windowsNormMap = Collections.unmodifiableMap(winNorm);
        this.mobileNormMap = Collections.unmodifiableMap(mobNorm);
        this.windowsLowerMap = Collections.unmodifiableMap(winLower);
        this.mobileLowerMap = Collections.unmodifiableMap(mobLower);
        this.coreWordsMap = Collections.unmodifiableMap(coreWords);
        this.dynamicRuleEngine = (rules == null || rules.isEmpty())
                ? DynamicRuleEngine.empty()
                : new DynamicRuleEngine(rules);
    }

    public static DictionaryData fromMaps(
            Map<String, String> windowsBase,
            Map<String, String> mobilePack,
            Map<String, String> coreWords,
            List<DynamicRule> dynamicRules) {
        return new DictionaryData(windowsBase, mobilePack, coreWords, dynamicRules);
    }

    public static DictionaryData loadFromStreams(
            InputStream windowsBase,
            InputStream mobilePack,
            InputStream coreWords,
            InputStream dynamicRules) throws IOException {
        Map<String, String> winMap = windowsBase != null
                ? SimpleJson.parseStringMap(windowsBase)
                : Collections.<String, String>emptyMap();
        Map<String, String> mobMap = mobilePack != null
                ? SimpleJson.parseStringMap(mobilePack)
                : Collections.<String, String>emptyMap();
        Map<String, String> coreMap = coreWords != null
                ? SimpleJson.parseStringMap(coreWords)
                : Collections.<String, String>emptyMap();
        List<DynamicRule> rules = dynamicRules != null
                ? parseDynamicRules(SimpleJson.readUtf8(dynamicRules))
                : Collections.<DynamicRule>emptyList();
        return new DictionaryData(winMap, mobMap, coreMap, rules);
    }

    /**
     * Parses user custom rules text:
     * - Blank lines and lines starting with '#' or '//' are ignored.
     * - "English = 中文" overrides the translation for "English".
     * - "English =" or bare "English" (no '=') maps to "" meaning keep original English.
     */
    public static Map<String, String> parseCustomRules(String rawText) {
        if (rawText == null || rawText.trim().isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> rules = new LinkedHashMap<>();
        String[] lines = rawText.split("\\r?\\n");
        for (String line : lines) {
            if (line == null) {
                continue;
            }
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) {
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq == 0) {
                continue;
            }
            if (eq > 0) {
                String key = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                if (!key.isEmpty()) {
                    rules.put(key, value);
                }
            } else {
                rules.put(trimmed, "");
            }
        }
        return Collections.unmodifiableMap(rules);
    }

    public int getWindowsCount() {
        return windowsMap.size();
    }

    public int getMobileCount() {
        return mobileMap.size();
    }

    public int getCoreWordCount() {
        return coreWordsMap.size();
    }

    public int getDynamicRuleCount() {
        return dynamicRuleEngine.getRuleCount();
    }

    public int getTotalExactCount() {
        return totalExactCount;
    }

    String lookupMobileExact(String key) {
        return mobileMap.get(key);
    }

    String lookupWindowsExact(String key) {
        return windowsMap.get(key);
    }

    String lookupMobileNormalized(String normalizedKey) {
        return mobileNormMap.get(normalizedKey);
    }

    String lookupWindowsNormalized(String normalizedKey) {
        return windowsNormMap.get(normalizedKey);
    }

    String lookupMobileLower(String lowerKey) {
        return mobileLowerMap.get(lowerKey);
    }

    String lookupWindowsLower(String lowerKey) {
        return windowsLowerMap.get(lowerKey);
    }

    String lookupCoreWord(String lowerWord) {
        return coreWordsMap.get(lowerWord);
    }

    DynamicRuleEngine getDynamicRuleEngine() {
        return dynamicRuleEngine;
    }

    static String normalizeWhitespace(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        int len = s.length();
        StringBuilder sb = null;
        boolean inSpace = false;
        int start = 0;
        while (start < len && isCollapsibleSpace(s.charAt(start))) {
            start++;
        }
        int end = len;
        while (end > start && isCollapsibleSpace(s.charAt(end - 1))) {
            end--;
        }
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (isCollapsibleSpace(c)) {
                if (inSpace || c != ' ') {
                    if (sb == null) {
                        sb = new StringBuilder(end - start);
                        sb.append(s, start, i);
                    }
                    if (!inSpace) {
                        sb.append(' ');
                    }
                } else if (sb != null) {
                    sb.append(' ');
                }
                inSpace = true;
            } else {
                if (sb != null) {
                    sb.append(c);
                }
                inSpace = false;
            }
        }
        if (sb != null) {
            return sb.toString();
        }
        return (start == 0 && end == len) ? s : s.substring(start, end);
    }

    private static boolean isCollapsibleSpace(char c) {
        return c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\u00A0' || Character.isWhitespace(c);
    }

    private static void populateExactIndexes(
            Map<String, String> source,
            Map<String, String> exactMap,
            Map<String, String> normMap,
            Map<String, String> lowerMap) {
        if (source == null || source.isEmpty()) {
            return;
        }
        for (Map.Entry<String, String> entry : source.entrySet()) {
            String rawKey = entry.getKey();
            String rawVal = entry.getValue();
            if (rawKey == null || rawVal == null) {
                continue;
            }
            String key = rawKey.trim();
            String val = rawVal.trim();
            if (key.isEmpty() || val.isEmpty()) {
                continue;
            }
            exactMap.put(key, val);

            String norm = normalizeWhitespace(key);
            if (!norm.isEmpty() && !normMap.containsKey(norm)) {
                normMap.put(norm, val);
            }

            if (isSafeLowerKey(norm)) {
                String lower = norm.toLowerCase(Locale.ROOT);
                // Prefer Title/Mixed-case UI entry over all-lowercase duplicate when both exist.
                if (!lowerMap.containsKey(lower) || !norm.equals(lower)) {
                    lowerMap.put(lower, val);
                }
            }
        }
    }

    private static boolean isSafeLowerKey(String normKey) {
        if (normKey == null || normKey.length() < 3) {
            return false;
        }
        if (!ContentShield.hasLatinLetters(normKey)) {
            return false;
        }
        boolean hasSpace = normKey.indexOf(' ') >= 0;
        if (!hasSpace) {
            String lower = normKey.toLowerCase(Locale.ROOT);
            if (UNSAFE_LOWER_SINGLE_TOKENS.contains(lower)) {
                return false;
            }
            if (ContentShield.looksLikeCodeOrPath(normKey)) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    public static List<DynamicRule> parseDynamicRules(String json) {
        if (json == null || json.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Object root = SimpleJson.parse(json);
        List<Object> rawRules;
        if (root instanceof Map) {
            Object rulesObj = ((Map<String, Object>) root).get("rules");
            if (!(rulesObj instanceof List)) {
                return Collections.emptyList();
            }
            rawRules = (List<Object>) rulesObj;
        } else if (root instanceof List) {
            rawRules = (List<Object>) root;
        } else {
            return Collections.emptyList();
        }

        List<DynamicRule> compiled = new ArrayList<>(rawRules.size());
        int index = 0;
        for (Object item : rawRules) {
            if (!(item instanceof Map)) {
                continue;
            }
            Map<String, Object> obj = (Map<String, Object>) item;
            String id = asString(obj.get("id"));
            String pattern = asString(obj.get("pattern"));
            String flags = asString(obj.get("flags"));
            String replacement = asString(obj.get("replacement"));
            if (pattern == null || pattern.isEmpty() || replacement == null) {
                continue;
            }

            List<String> keys = null;
            Object keysObj = obj.get("keys");
            if (keysObj instanceof List) {
                List<Object> rawKeys = (List<Object>) keysObj;
                if (!rawKeys.isEmpty()) {
                    keys = new ArrayList<>(rawKeys.size());
                    for (Object k : rawKeys) {
                        if (k instanceof String) {
                            keys.add((String) k);
                        }
                    }
                }
            }

            int[] translateGroups = null;
            Object tgObj = obj.get("translateGroups");
            if (tgObj instanceof List) {
                List<Object> rawTg = (List<Object>) tgObj;
                if (!rawTg.isEmpty()) {
                    List<Integer> ints = new ArrayList<>(rawTg.size());
                    for (Object g : rawTg) {
                        if (g instanceof Number) {
                            int gi = ((Number) g).intValue();
                            if (gi > 0) {
                                ints.add(Integer.valueOf(gi));
                            }
                        }
                    }
                    if (!ints.isEmpty()) {
                        translateGroups = new int[ints.size()];
                        for (int i = 0; i < ints.size(); i++) {
                            translateGroups[i] = ints.get(i).intValue();
                        }
                    }
                }
            }

            DynamicRule rule = DynamicRuleEngine.compileRule(
                    id, index, keys, pattern, flags, replacement, translateGroups);
            if (rule != null) {
                compiled.add(rule);
                index++;
            }
        }
        return compiled;
    }

    private static String asString(Object o) {
        return o instanceof String ? (String) o : null;
    }
}
