package com.antigravity.zh.engine;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * First-token prefix-bucketed dynamic regex rule engine ported from Windows
 * Antigravity-Chinese-Localization.
 *
 * Uses prefix buckets + wildcard rules with an order-preserving two-pointer merge
 * so candidate evaluation is O(bucket + wildcards) while strictly respecting original
 * rule priority order.
 */
public final class DynamicRuleEngine {
    public static final String KEY_DIGIT = "__digit__";
    public static final String KEY_OTHER = "__other__";

    private static final DynamicRuleEngine EMPTY = new DynamicRuleEngine(Collections.<DynamicRule>emptyList());

    private final List<DynamicRule> allRules;
    private final Map<String, List<DynamicRule>> prefixBuckets;
    private final List<DynamicRule> wildcardRules;

    public DynamicRuleEngine(List<DynamicRule> rules) {
        List<DynamicRule> safeRules = rules == null ? Collections.<DynamicRule>emptyList() : new ArrayList<>(rules);
        this.allRules = Collections.unmodifiableList(safeRules);

        Map<String, List<DynamicRule>> buckets = new HashMap<>();
        List<DynamicRule> wildcards = new ArrayList<>();

        for (DynamicRule rule : safeRules) {
            if (rule == null || rule.pattern == null) {
                continue;
            }
            if (rule.isWildcard()) {
                wildcards.add(rule);
            } else {
                Set<String> seenKeys = new HashSet<>();
                boolean addedToWildcard = false;
                for (String rawKey : rule.keys) {
                    if (rawKey == null) {
                        continue;
                    }
                    String key = rawKey.trim().toLowerCase(Locale.ROOT);
                    if (key.isEmpty() || "*".equals(key) || "__wildcard__".equals(key)) {
                        if (!addedToWildcard) {
                            wildcards.add(rule);
                            addedToWildcard = true;
                        }
                        continue;
                    }
                    if (seenKeys.add(key)) {
                        List<DynamicRule> bucket = buckets.get(key);
                        if (bucket == null) {
                            bucket = new ArrayList<>(4);
                            buckets.put(key, bucket);
                        }
                        bucket.add(rule);
                    }
                }
                if (seenKeys.isEmpty() && !addedToWildcard) {
                    wildcards.add(rule);
                }
            }
        }

        Map<String, List<DynamicRule>> frozenBuckets = new HashMap<>(buckets.size());
        for (Map.Entry<String, List<DynamicRule>> e : buckets.entrySet()) {
            frozenBuckets.put(e.getKey(), Collections.unmodifiableList(e.getValue()));
        }
        this.prefixBuckets = Collections.unmodifiableMap(frozenBuckets);
        this.wildcardRules = Collections.unmodifiableList(wildcards);
    }

    public static DynamicRuleEngine empty() {
        return EMPTY;
    }

    /**
     * Compiles a rule safely; returns null on invalid regex syntax instead of throwing.
     */
    public static DynamicRule compileRule(
            String id,
            int orderIndex,
            List<String> keys,
            String patternStr,
            String flags,
            String replacement,
            int[] translateGroups) {
        if (patternStr == null || patternStr.isEmpty()) {
            return null;
        }
        int regexFlags = 0;
        if (flags != null) {
            for (int i = 0; i < flags.length(); i++) {
                char f = flags.charAt(i);
                switch (f) {
                    case 'i':
                    case 'I':
                        regexFlags |= Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
                        break;
                    case 'm':
                    case 'M':
                        regexFlags |= Pattern.MULTILINE;
                        break;
                    case 's':
                    case 'S':
                        regexFlags |= Pattern.DOTALL;
                        break;
                    case 'u':
                    case 'U':
                        regexFlags |= Pattern.UNICODE_CHARACTER_CLASS;
                        break;
                    default:
                        break;
                }
            }
        }
        try {
            Pattern compiled = Pattern.compile(patternStr, regexFlags);
            return new DynamicRule(id, orderIndex, keys, compiled, replacement, translateGroups);
        } catch (PatternSyntaxException ignored) {
            return null;
        }
    }

    public int getRuleCount() {
        return allRules.size();
    }

    public int getBucketCount() {
        return prefixBuckets.size();
    }

    public int getWildcardCount() {
        return wildcardRules.size();
    }

    /**
     * Extracts the primary first-token bucket key for an input string.
     */
    public static String extractFirstTokenKey(String text) {
        if (text == null || text.isEmpty()) {
            return KEY_OTHER;
        }
        char c0 = text.charAt(0);
        if (c0 >= '0' && c0 <= '9') {
            return KEY_DIGIT;
        }
        if ((c0 >= 'A' && c0 <= 'Z') || (c0 >= 'a' && c0 <= 'z')) {
            int i = 1;
            int len = text.length();
            while (i < len) {
                char c = text.charAt(i);
                if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '_') {
                    i++;
                } else {
                    break;
                }
            }
            return text.substring(0, i).toLowerCase(Locale.ROOT);
        }
        return KEY_OTHER;
    }

    private static String extractAlphaOnlyPrefix(String alnumKey) {
        int i = 0;
        int len = alnumKey.length();
        while (i < len) {
            char c = alnumKey.charAt(i);
            if (c >= 'a' && c <= 'z') {
                i++;
            } else {
                break;
            }
        }
        return i > 0 && i < len ? alnumKey.substring(0, i) : null;
    }

    /**
     * Applies the highest-priority matching rule to {@code text}.
     * Returns null if no rule matched or no change was produced.
     */
    public String apply(String text, Function<String, String> groupTranslator) {
        if (text == null || text.isEmpty() || allRules.isEmpty()) {
            return null;
        }

        String primaryKey = extractFirstTokenKey(text);
        List<DynamicRule> bucket = prefixBuckets.get(primaryKey);

        // If primaryKey has trailing digits/underscores (e.g. "oauth2"), also check alpha-only bucket ("oauth").
        List<DynamicRule> altBucket = null;
        if (!KEY_DIGIT.equals(primaryKey) && !KEY_OTHER.equals(primaryKey)) {
            String alphaKey = extractAlphaOnlyPrefix(primaryKey);
            if (alphaKey != null) {
                altBucket = prefixBuckets.get(alphaKey);
            }
        }

        List<DynamicRule> mergedBucket;
        if (altBucket == null || altBucket.isEmpty()) {
            mergedBucket = bucket;
        } else if (bucket == null || bucket.isEmpty()) {
            mergedBucket = altBucket;
        } else {
            mergedBucket = mergeTwoSorted(bucket, altBucket);
        }

        List<DynamicRule> wildcards = this.wildcardRules;
        int bSize = mergedBucket == null ? 0 : mergedBucket.size();
        int wSize = wildcards.size();
        if (bSize == 0 && wSize == 0) {
            return null;
        }

        // Order-preserving two-pointer merge over bucket and wildcardRules by rule.orderIndex.
        int bi = 0;
        int wi = 0;
        while (bi < bSize || wi < wSize) {
            DynamicRule rule;
            if (bi < bSize && (wi >= wSize || mergedBucket.get(bi).orderIndex <= wildcards.get(wi).orderIndex)) {
                rule = mergedBucket.get(bi++);
                if (wi < wSize && wildcards.get(wi).orderIndex == rule.orderIndex) {
                    wi++;
                }
            } else {
                rule = wildcards.get(wi++);
            }

            String applied = tryApplyRule(rule, text, groupTranslator);
            if (applied != null && !applied.equals(text)) {
                return applied;
            }
        }

        return null;
    }

    private static List<DynamicRule> mergeTwoSorted(List<DynamicRule> a, List<DynamicRule> b) {
        List<DynamicRule> out = new ArrayList<>(a.size() + b.size());
        int i = 0;
        int j = 0;
        while (i < a.size() && j < b.size()) {
            DynamicRule ra = a.get(i);
            DynamicRule rb = b.get(j);
            if (ra.orderIndex < rb.orderIndex) {
                out.add(ra);
                i++;
            } else if (rb.orderIndex < ra.orderIndex) {
                out.add(rb);
                j++;
            } else {
                out.add(ra);
                i++;
                j++;
            }
        }
        while (i < a.size()) {
            out.add(a.get(i++));
        }
        while (j < b.size()) {
            out.add(b.get(j++));
        }
        return out;
    }

    private static String tryApplyRule(DynamicRule rule, String text, Function<String, String> groupTranslator) {
        Matcher matcher = rule.pattern.matcher(text);
        if (!matcher.find()) {
            return null;
        }
        // Fast path: full-string match (most rules are anchored ^...$)
        if (matcher.start() == 0 && matcher.end() == text.length()) {
            return renderReplacement(matcher, rule, groupTranslator);
        }
        // Unanchored rule: splice all non-overlapping matches safely without Matcher.appendReplacement.
        StringBuilder sb = new StringBuilder(text.length() + 16);
        int lastEnd = 0;
        do {
            sb.append(text, lastEnd, matcher.start());
            sb.append(renderReplacement(matcher, rule, groupTranslator));
            lastEnd = matcher.end();
        } while (matcher.find());
        sb.append(text, lastEnd, text.length());
        return sb.toString();
    }

    /**
     * Safely expands $1..$9 / $10 / ${1} references without using Matcher.appendReplacement,
     * so '$' or '\' inside captured user input can never trigger IllegalArgumentException.
     */
    private static String renderReplacement(
            Matcher matcher,
            DynamicRule rule,
            Function<String, String> groupTranslator) {
        int groupCount = matcher.groupCount();
        String[] groups = new String[groupCount + 1];
        groups[0] = matcher.group(0);
        for (int g = 1; g <= groupCount; g++) {
            String val = matcher.group(g);
            if (val == null) {
                val = "";
            } else if (!val.isEmpty() && groupTranslator != null && rule.shouldTranslateGroup(g)) {
                String translated = groupTranslator.apply(val);
                if (translated != null) {
                    val = translated;
                }
            }
            groups[g] = val;
        }

        String rep = rule.replacement;
        int len = rep.length();
        StringBuilder sb = new StringBuilder(len + 16);
        int i = 0;
        while (i < len) {
            char c = rep.charAt(i);
            if (c == '\\' && i + 1 < len) {
                char next = rep.charAt(i + 1);
                if (next == '$' || next == '\\') {
                    sb.append(next);
                    i += 2;
                    continue;
                }
                sb.append(c);
                i++;
            } else if (c == '$' && i + 1 < len) {
                char next = rep.charAt(i + 1);
                if (next == '{') {
                    int close = rep.indexOf('}', i + 2);
                    if (close > i + 2) {
                        int idx = parseNonNegativeInt(rep, i + 2, close);
                        if (idx >= 0 && idx <= groupCount) {
                            sb.append(groups[idx]);
                            i = close + 1;
                            continue;
                        }
                    }
                    sb.append('$');
                    i++;
                } else if (next >= '0' && next <= '9') {
                    int idx = next - '0';
                    int consumed = 2;
                    // Support 2-digit group refs ($10+) only when that group index exists.
                    if (i + 2 < len) {
                        char d2 = rep.charAt(i + 2);
                        if (d2 >= '0' && d2 <= '9') {
                            int twoDigit = idx * 10 + (d2 - '0');
                            if (twoDigit <= groupCount) {
                                idx = twoDigit;
                                consumed = 3;
                            }
                        }
                    }
                    if (idx <= groupCount) {
                        sb.append(groups[idx]);
                        i += consumed;
                    } else {
                        sb.append('$');
                        i++;
                    }
                } else {
                    sb.append('$');
                    i++;
                }
            } else {
                sb.append(c);
                i++;
            }
        }
        return sb.toString();
    }

    private static int parseNonNegativeInt(String s, int start, int end) {
        int val = 0;
        for (int i = start; i < end; i++) {
            char c = s.charAt(i);
            if (c < '0' || c > '9') {
                return -1;
            }
            val = val * 10 + (c - '0');
            if (val > 999) {
                return -1;
            }
        }
        return val;
    }
}
