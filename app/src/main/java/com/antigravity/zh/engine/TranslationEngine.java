package com.antigravity.zh.engine;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Multi-tier thread-safe English-to-Chinese UI translation engine with bounded LRU cache,
 * FNV-1a-32 long-miss cache, ContentShield immunity, prefix-bucketed dynamic rules,
 * composite segment translator, 100%-hit coreWords phrase translator, format specifier guard,
 * and Compose multiline support.
 */
public final class TranslationEngine {
    public static final int LRU_CACHE_CAPACITY = 8000;
    public static final int LONG_MISS_CACHE_CAPACITY = 512;
    private static final int LONG_MISS_MIN_LEN = 160;
    private static final int MAX_EXACT_LOOKUP_LEN = 500;
    private static final int MAX_RECURSION_DEPTH = 2;
    private static final int MAX_CORE_WORDS_PHRASE_LEN = 64;
    private static final int MAX_CORE_WORDS_COUNT = 6;
    private static final int MAX_CAPTURE_DEDUP = 1000;
    private static final int MIN_CAPTURE_LEN = 2;
    private static final int MAX_CAPTURE_LEN = 120;

    private static final Pattern FORMAT_SPEC_PATTERN = Pattern.compile(
            "%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z%]"
    );
    private static final Pattern POSITIONAL_SPEC_PATTERN = Pattern.compile("^%\\d+\\$");
    private static final Pattern PARENTHETICAL_PATTERN = Pattern.compile("^(.+?)\\s+\\(([^()]+)\\)$");
    private static final Pattern PURE_WORD_PATTERN = Pattern.compile("^[A-Za-z]+(?:-[A-Za-z]+)?$");
    private static final Pattern NUMBER_OR_SYMBOL_TOKEN = Pattern.compile("^[0-9.,%+#&:/-]+$");

    private static final String[] COMPOSITE_SEPARATORS = new String[] {
            " · ",
            " • ",
            " | ",
            " / ",
            " — ",
            " - ",
            ": ",
            " > ",
            " → "
    };

    private static final Set<String> OPTION_NAMES_LOWER = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "planning",
            "fast",
            "off",
            "auto",
            "turbo",
            "always proceed",
            "agent decides",
            "request review",
            "ask every time",
            "agent-driven development",
            "agent-assisted development",
            "review-driven development",
            "custom configuration",
            "standard",
            "strict",
            "minimal",
            "default",
            "manual",
            "direct",
            "relay"
    )));

    public interface UntranslatedListener {
        void onUntranslated(String layer, String text);
    }

    private static final class CachedEntry {
        final String text;
        final boolean translated;

        CachedEntry(String text, boolean translated) {
            this.text = text;
            this.translated = translated;
        }
    }

    private static final class ExactMatch {
        final String text;
        final String source;

        ExactMatch(String text, String source) {
            this.text = text;
            this.source = source;
        }
    }

    private static final class PunctSplit {
        final String stem;
        final String mappedSuffix;

        PunctSplit(String stem, String mappedSuffix) {
            this.stem = stem;
            this.mappedSuffix = mappedSuffix;
        }
    }

    private final DictionaryData data;
    private volatile TranslationConfig config;
    private volatile Map<String, String> customRules = Collections.emptyMap();
    private volatile Map<String, String> customRulesLower = Collections.emptyMap();
    private volatile UntranslatedListener untranslatedListener;

    private final Object cacheLock = new Object();
    private final LinkedHashMap<String, CachedEntry> lruCache =
            new LinkedHashMap<String, CachedEntry>(1024, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedEntry> eldest) {
                    return size() > LRU_CACHE_CAPACITY;
                }
            };
    private final LinkedHashMap<Long, Boolean> longMissCache =
            new LinkedHashMap<Long, Boolean>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
                    return size() > LONG_MISS_CACHE_CAPACITY;
                }
            };

    private final Object captureLock = new Object();
    private final LinkedHashMap<String, Boolean> capturedSet =
            new LinkedHashMap<String, Boolean>(256, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
                    return size() > MAX_CAPTURE_DEDUP;
                }
            };

    public TranslationEngine(DictionaryData data, TranslationConfig config) {
        this.data = data != null
                ? data
                : DictionaryData.fromMaps(null, null, null, null);
        this.config = config != null ? config : TranslationConfig.defaults();
    }

    public void updateConfig(TranslationConfig config) {
        TranslationConfig next = config != null ? config : TranslationConfig.defaults();
        TranslationConfig prev = this.config;
        this.config = next;
        if (!next.equals(prev)) {
            clearCache();
        }
    }

    public void setCustomRules(Map<String, String> customRules) {
        if (customRules == null || customRules.isEmpty()) {
            this.customRules = Collections.emptyMap();
            this.customRulesLower = Collections.emptyMap();
        } else {
            Map<String, String> exact = new LinkedHashMap<>(customRules.size());
            Map<String, String> lower = new HashMap<>(customRules.size());
            for (Map.Entry<String, String> e : customRules.entrySet()) {
                if (e.getKey() == null) {
                    continue;
                }
                String k = e.getKey().trim();
                String v = e.getValue() == null ? "" : e.getValue().trim();
                if (!k.isEmpty()) {
                    exact.put(k, v);
                    lower.put(k.toLowerCase(Locale.ROOT), v);
                }
            }
            this.customRules = Collections.unmodifiableMap(exact);
            this.customRulesLower = Collections.unmodifiableMap(lower);
        }
        clearCache();
    }

    public void setUntranslatedListener(UntranslatedListener listener) {
        this.untranslatedListener = listener;
    }

    public DictionaryData getDictionaryData() {
        return data;
    }

    public TranslationConfig getConfig() {
        return config;
    }

    public void clearCache() {
        synchronized (cacheLock) {
            lruCache.clear();
            longMissCache.clear();
        }
        synchronized (captureLock) {
            capturedSet.clear();
        }
    }

    public TranslationResult translateDetailed(String input) {
        return translateDetailed(input, null);
    }

    public TranslationResult translateDetailed(String input, String layerTag) {
        long startNanos = System.nanoTime();
        if (input == null || input.isEmpty()) {
            return new TranslationResult(input, false, TranslationResult.SOURCE_NONE, elapsed(startNanos));
        }

        TranslationConfig cfg = this.config;
        if (!cfg.enabled || !ContentShield.hasLatinLetters(input)) {
            return new TranslationResult(input, false, TranslationResult.SOURCE_NONE, elapsed(startNanos));
        }

        // Fast cache probe
        CachedEntry cached;
        boolean longMissHit = false;
        long missKey = 0L;
        synchronized (cacheLock) {
            cached = lruCache.get(input);
            if (cached == null && input.length() > LONG_MISS_MIN_LEN) {
                missKey = longMissKey(input);
                longMissHit = longMissCache.containsKey(missKey);
            }
        }
        if (cached != null) {
            return new TranslationResult(cached.text, cached.translated, TranslationResult.SOURCE_CACHE, elapsed(startNanos));
        }
        if (longMissHit) {
            return new TranslationResult(input, false, TranslationResult.SOURCE_CACHE, elapsed(startNanos));
        }

        TranslationResult result = translatePipeline(input, cfg, layerTag, 0, startNanos);

        // Cache storage
        if (!result.translated && input.length() > LONG_MISS_MIN_LEN) {
            long key = missKey != 0L ? missKey : longMissKey(input);
            synchronized (cacheLock) {
                longMissCache.put(Long.valueOf(key), Boolean.TRUE);
            }
        } else {
            synchronized (cacheLock) {
                lruCache.put(input, new CachedEntry(result.text, result.translated));
            }
        }

        if (!result.translated
                && !TranslationResult.SOURCE_CUSTOM.equals(result.source)
                && !TranslationResult.SOURCE_SHIELDED.equals(result.source)) {
            maybeCaptureUntranslated(cfg, layerTag, input);
        }

        return result;
    }

    public String translate(String input) {
        return translateDetailed(input, null).text;
    }

    public String translate(String input, String layerTag) {
        return translateDetailed(input, layerTag).text;
    }

    /**
     * Translates a Java/Android String.format template while strictly enforcing that
     * the multiset of format specifiers (and the order of non-positional specifiers,
     * with zero stray '%') is preserved — preventing IllegalFormatException crashes.
     */
    public String translateFormatTemplate(String template, String layerTag) {
        if (template == null || template.isEmpty()) {
            return template;
        }
        TranslationConfig cfg = this.config;
        if (!cfg.enabled || !ContentShield.hasLatinLetters(template)) {
            return template;
        }

        List<String> origSpecs = extractFormatSpecifiers(template);
        if (origSpecs.isEmpty()) {
            return translate(template, layerTag);
        }

        String translated = translate(template, layerTag);
        if (translated == null || translated.equals(template)) {
            return template;
        }

        if (!isValidFormatTranslation(origSpecs, translated)) {
            return template;
        }
        return translated;
    }

    /**
     * Translates multi-line text line-by-line (used for Jetpack Compose merged
     * Accessibility nodes), while keeping fenced code blocks intact and checking
     * verbatim multi-line dictionary entries first.
     */
    public String translateMultiline(String input, String layerTag) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        TranslationConfig cfg = this.config;
        if (!cfg.enabled || !ContentShield.hasLatinLetters(input)) {
            return input;
        }
        if (input.indexOf('\n') < 0) {
            return translate(input, layerTag);
        }

        // First check if the entire multiline string has a custom rule or exact dictionary hit.
        TranslationResult wholeExact = tryExactOrCustomWhole(input, cfg);
        if (wholeExact != null) {
            return wholeExact.text;
        }

        StringBuilder out = new StringBuilder(input.length() + 16);
        boolean changed = false;
        boolean inCodeFence = false;
        int len = input.length();
        int lineStart = 0;

        while (lineStart <= len) {
            int nl = input.indexOf('\n', lineStart);
            int lineEnd = (nl >= 0) ? nl : len;
            boolean hasCr = lineEnd > lineStart && input.charAt(lineEnd - 1) == '\r';
            int contentEnd = hasCr ? lineEnd - 1 : lineEnd;

            String line = input.substring(lineStart, contentEnd);
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                inCodeFence = !inCodeFence;
                out.append(line);
            } else if (inCodeFence || trimmed.isEmpty() || !ContentShield.hasLatinLetters(line)) {
                out.append(line);
            } else {
                String translatedLine = translate(line, layerTag);
                if (translatedLine != null && !translatedLine.equals(line)) {
                    changed = true;
                    out.append(translatedLine);
                } else {
                    out.append(line);
                }
            }

            if (hasCr) {
                out.append('\r');
            }
            if (nl >= 0) {
                out.append('\n');
                lineStart = nl + 1;
            } else {
                break;
            }
        }

        return changed ? out.toString() : input;
    }

    private TranslationResult tryExactOrCustomWhole(String input, TranslationConfig cfg) {
        int len = input.length();
        int start = 0;
        while (start < len && Character.isWhitespace(input.charAt(start))) {
            start++;
        }
        int end = len;
        while (end > start && Character.isWhitespace(input.charAt(end - 1))) {
            end--;
        }
        if (start >= end) {
            return null;
        }
        String leading = input.substring(0, start);
        String core = input.substring(start, end);
        String trailing = input.substring(end);

        String customVal = lookupCustom(core);
        if (customVal != null) {
            if (customVal.isEmpty()) {
                return new TranslationResult(input, false, TranslationResult.SOURCE_CUSTOM, 0L);
            }
            String out = leading + customVal + trailing;
            return new TranslationResult(out, !out.equals(input), TranslationResult.SOURCE_CUSTOM, 0L);
        }

        if (core.length() <= MAX_EXACT_LOOKUP_LEN) {
            ExactMatch exact = lookupExact(core);
            if (exact != null) {
                String out = leading + exact.text + trailing;
                return new TranslationResult(out, !out.equals(input), exact.source, 0L);
            }
        }
        return null;
    }

    private TranslationResult translatePipeline(
            String input,
            TranslationConfig cfg,
            String layerTag,
            int depth,
            long startNanos) {
        int len = input.length();
        int start = 0;
        while (start < len && Character.isWhitespace(input.charAt(start))) {
            start++;
        }
        int end = len;
        while (end > start && Character.isWhitespace(input.charAt(end - 1))) {
            end--;
        }
        if (start >= end) {
            return new TranslationResult(input, false, TranslationResult.SOURCE_NONE, elapsed(startNanos));
        }

        String leading = start > 0 ? input.substring(0, start) : "";
        String core = (start == 0 && end == len) ? input : input.substring(start, end);
        String trailing = end < len ? input.substring(end) : "";

        // Tier 3: Custom rules (override or explicit keep-original English)
        String customVal = lookupCustom(core);
        if (customVal != null) {
            if (customVal.isEmpty()) {
                return new TranslationResult(input, false, TranslationResult.SOURCE_CUSTOM, elapsed(startNanos));
            }
            String out = leading + customVal + trailing;
            return new TranslationResult(out, !out.equals(input), TranslationResult.SOURCE_CUSTOM, elapsed(startNanos));
        }

        // Tier 4: Optional keepOptionNamesEnglish guard (default false)
        if (cfg.keepOptionNamesEnglish && OPTION_NAMES_LOWER.contains(core.toLowerCase(Locale.ROOT))) {
            return new TranslationResult(input, false, TranslationResult.SOURCE_SHIELDED, elapsed(startNanos));
        }

        // Tier 5: Exact dictionary (mobile -> windows -> normalized -> lower), checked BEFORE ContentShield up to 500 chars
        if (core.length() <= MAX_EXACT_LOOKUP_LEN) {
            ExactMatch exact = lookupExact(core);
            if (exact != null) {
                String out = leading + exact.text + trailing;
                return new TranslationResult(out, !out.equals(input), exact.source, elapsed(startNanos));
            }
        }

        // Tier 6: ContentShield check (code, paths, URLs, emails, identifiers, long uncurated prose > 220 chars)
        if (ContentShield.shouldSkip(core, cfg.contentShieldEnabled)) {
            return new TranslationResult(input, false, TranslationResult.SOURCE_SHIELDED, elapsed(startNanos));
        }

        // Tier 7: Trailing punctuation strip & CJK mapping -> retry exact/lower
        PunctSplit punct = stripTrailingPunctuation(core);
        if (punct != null && !punct.stem.isEmpty()) {
            String customStem = lookupCustom(punct.stem);
            if (customStem != null) {
                if (customStem.isEmpty()) {
                    return new TranslationResult(input, false, TranslationResult.SOURCE_CUSTOM, elapsed(startNanos));
                }
                String out = leading + customStem + punct.mappedSuffix + trailing;
                return new TranslationResult(out, !out.equals(input), TranslationResult.SOURCE_CUSTOM, elapsed(startNanos));
            }
            ExactMatch stemExact = lookupExact(punct.stem);
            if (stemExact != null) {
                String out = leading + stemExact.text + punct.mappedSuffix + trailing;
                return new TranslationResult(out, !out.equals(input), stemExact.source, elapsed(startNanos));
            }
        }

        // Tier 8: Prefix-bucketed DynamicRuleEngine (with recursive translateGroups guarded by depth <= 2)
        if (depth <= MAX_RECURSION_DEPTH) {
            final int nextDepth = depth + 1;
            String dynamicOut = data.getDynamicRuleEngine().apply(core, sub -> {
                if (nextDepth > MAX_RECURSION_DEPTH || sub == null || sub.isEmpty() || !ContentShield.hasLatinLetters(sub)) {
                    return sub;
                }
                TranslationResult subRes = translatePipeline(sub, cfg, layerTag, nextDepth, System.nanoTime());
                return subRes.text;
            });
            if (dynamicOut != null && !dynamicOut.equals(core)) {
                String out = leading + dynamicOut + trailing;
                return new TranslationResult(out, true, TranslationResult.SOURCE_DYNAMIC, elapsed(startNanos));
            }
        }

        // Tier 9: Full-English fallbacks (Segment Composer + 100%-hit guarded coreWords phrase translator)
        if (cfg.translateAllEnglish) {
            if (depth < MAX_RECURSION_DEPTH) {
                String composed = trySegmentComposer(core, cfg, layerTag, depth + 1);
                if (composed != null && !composed.equals(core)) {
                    String out = leading + composed + trailing;
                    return new TranslationResult(out, true, TranslationResult.SOURCE_SEGMENT, elapsed(startNanos));
                }
            }

            String coreWordsOut = tryCoreWordsPhrase(core);
            if (coreWordsOut != null && !coreWordsOut.equals(core)) {
                String out = leading + coreWordsOut + trailing;
                return new TranslationResult(out, true, TranslationResult.SOURCE_CORE_WORDS, elapsed(startNanos));
            }
        }

        return new TranslationResult(input, false, TranslationResult.SOURCE_NONE, elapsed(startNanos));
    }

    private String lookupCustom(String core) {
        Map<String, String> exact = this.customRules;
        if (exact.isEmpty()) {
            return null;
        }
        String hit = exact.get(core);
        if (hit != null) {
            return hit;
        }
        return this.customRulesLower.get(core.toLowerCase(Locale.ROOT));
    }

    private ExactMatch lookupExact(String core) {
        String mob = data.lookupMobileExact(core);
        if (mob != null) {
            return new ExactMatch(mob, TranslationResult.SOURCE_MOBILE);
        }
        String win = data.lookupWindowsExact(core);
        if (win != null) {
            return new ExactMatch(win, TranslationResult.SOURCE_EXACT);
        }

        String norm = DictionaryData.normalizeWhitespace(core);
        if (!norm.equals(core)) {
            mob = data.lookupMobileNormalized(norm);
            if (mob != null) {
                return new ExactMatch(mob, TranslationResult.SOURCE_MOBILE);
            }
            win = data.lookupWindowsNormalized(norm);
            if (win != null) {
                return new ExactMatch(win, TranslationResult.SOURCE_EXACT);
            }
        } else {
            // Also check normalized maps in case the dictionary key itself had collapsible spaces.
            mob = data.lookupMobileNormalized(norm);
            if (mob != null) {
                return new ExactMatch(mob, TranslationResult.SOURCE_MOBILE);
            }
            win = data.lookupWindowsNormalized(norm);
            if (win != null) {
                return new ExactMatch(win, TranslationResult.SOURCE_EXACT);
            }
        }

        String lower = norm.toLowerCase(Locale.ROOT);
        mob = data.lookupMobileLower(lower);
        if (mob != null) {
            return new ExactMatch(mob, TranslationResult.SOURCE_MOBILE);
        }
        win = data.lookupWindowsLower(lower);
        if (win != null) {
            return new ExactMatch(win, TranslationResult.SOURCE_EXACT);
        }
        return null;
    }

    private static PunctSplit stripTrailingPunctuation(String core) {
        int len = core.length();
        if (len < 2) {
            return null;
        }
        if (core.endsWith("...") && len > 3) {
            String stem = core.substring(0, len - 3).trim();
            return stem.isEmpty() ? null : new PunctSplit(stem, "...");
        }
        char last = core.charAt(len - 1);
        String mapped = null;
        boolean preserveLeadingSpace = false;
        switch (last) {
            case '…':
                mapped = "…";
                break;
            case ':':
                mapped = "：";
                break;
            case '?':
                mapped = "？";
                break;
            case '!':
                mapped = "！";
                break;
            case '.':
                mapped = "。";
                break;
            case '›':
                mapped = "›";
                preserveLeadingSpace = true;
                break;
            case '→':
                mapped = "→";
                preserveLeadingSpace = true;
                break;
            default:
                return null;
        }
        String rawStem = core.substring(0, len - 1);
        boolean hadSpace = preserveLeadingSpace && !rawStem.isEmpty() && Character.isWhitespace(rawStem.charAt(rawStem.length() - 1));
        String stem = rawStem.trim();
        if (stem.isEmpty()) {
            return null;
        }
        return new PunctSplit(stem, hadSpace ? (" " + mapped) : mapped);
    }

    /**
     * Segment Composer: splits composite UI labels on known UI delimiters or parenthetical
     * "A (B)", committing ONLY if at least one segment translated cleanly and NO segment
     * looks like code or a path.
     */
    private String trySegmentComposer(String core, TranslationConfig cfg, String layerTag, int nextDepth) {
        // 1. Parenthetical "A (B)"
        Matcher parenMatcher = PARENTHETICAL_PATTERN.matcher(core);
        if (parenMatcher.matches()) {
            String left = parenMatcher.group(1).trim();
            String right = parenMatcher.group(2).trim();
            if (!left.isEmpty() && !right.isEmpty()
                    && !ContentShield.looksLikeCodeOrPath(left)
                    && !ContentShield.looksLikeCodeOrPath(right)) {
                TranslationResult leftRes = translateSegment(left, cfg, layerTag, nextDepth);
                TranslationResult rightRes = translateSegment(right, cfg, layerTag, nextDepth);
                if (leftRes.translated || rightRes.translated) {
                    return leftRes.text + " (" + rightRes.text + ")";
                }
            }
        }

        // 2. Delimiter-separated segments
        for (String sep : COMPOSITE_SEPARATORS) {
            if (core.indexOf(sep) < 0) {
                continue;
            }
            List<String> parts = splitLiteral(core, sep);
            if (parts.size() < 2 || parts.size() > 6) {
                continue;
            }
            boolean anyCode = false;
            int translatedCount = 0;
            List<String> rendered = new ArrayList<>(parts.size());

            for (String part : parts) {
                String seg = part.trim();
                if (seg.isEmpty()) {
                    anyCode = true;
                    break;
                }
                if (ContentShield.looksLikeCodeOrPath(seg)) {
                    anyCode = true;
                    break;
                }
                if (!ContentShield.hasLatinLetters(seg)) {
                    rendered.add(seg);
                    continue;
                }
                TranslationResult segRes = translateSegment(seg, cfg, layerTag, nextDepth);
                if (segRes.translated) {
                    translatedCount++;
                }
                rendered.add(segRes.text);
            }

            if (!anyCode && translatedCount > 0) {
                String outSep = ": ".equals(sep) ? "：" : sep;
                StringBuilder sb = new StringBuilder(core.length() + 8);
                for (int i = 0; i < rendered.size(); i++) {
                    if (i > 0) {
                        sb.append(outSep);
                    }
                    sb.append(rendered.get(i));
                }
                return sb.toString();
            }
        }
        return null;
    }

    private TranslationResult translateSegment(String segment, TranslationConfig cfg, String layerTag, int depth) {
        if (!ContentShield.hasLatinLetters(segment)) {
            return new TranslationResult(segment, false, TranslationResult.SOURCE_NONE, 0L);
        }
        return translatePipeline(segment, cfg, layerTag, depth, System.nanoTime());
    }

    private static List<String> splitLiteral(String text, String sep) {
        List<String> parts = new ArrayList<>(4);
        int start = 0;
        int idx;
        int sepLen = sep.length();
        while ((idx = text.indexOf(sep, start)) >= 0) {
            parts.add(text.substring(start, idx));
            start = idx + sepLen;
        }
        parts.add(text.substring(start));
        return parts;
    }

    /**
     * 100%-Hit Guarded coreWords Phrase Translator:
     * For short UI labels (1..6 words, no path/code chars), translates ONLY if EVERY
     * alphabetic word resolves via exact/lower/coreWords (with simple plural/case normalization).
     * Guarantees zero half-translated Chinglish.
     */
    private String tryCoreWordsPhrase(String core) {
        String stem = core;
        String suffix = "";
        PunctSplit punct = stripTrailingPunctuation(core);
        if (punct != null) {
            stem = punct.stem;
            suffix = punct.mappedSuffix;
        }

        if (stem.isEmpty() || stem.length() > MAX_CORE_WORDS_PHRASE_LEN) {
            return null;
        }
        if (containsDisallowedCoreWordChar(stem)) {
            return null;
        }

        String norm = DictionaryData.normalizeWhitespace(stem);
        String[] tokens = norm.split(" ");
        if (tokens.length < 1 || tokens.length > MAX_CORE_WORDS_COUNT) {
            return null;
        }

        List<String> translatedTokens = new ArrayList<>(tokens.length);
        int alphaWordsResolved = 0;

        for (String token : tokens) {
            if (token.isEmpty()) {
                return null;
            }
            if (!ContentShield.hasLatinLetters(token)) {
                if (NUMBER_OR_SYMBOL_TOKEN.matcher(token).matches()) {
                    translatedTokens.add(token);
                    continue;
                }
                return null;
            }
            if (!PURE_WORD_PATTERN.matcher(token).matches()) {
                return null;
            }
            String zh = resolveCoreWord(token);
            if (zh == null || zh.isEmpty()) {
                // Strict 100%-hit guard: abort immediately on ANY unknown word!
                return null;
            }
            translatedTokens.add(zh);
            alphaWordsResolved++;
        }

        if (alphaWordsResolved == 0) {
            return null;
        }

        StringBuilder sb = new StringBuilder(stem.length() * 2);
        for (int i = 0; i < translatedTokens.size(); i++) {
            String tok = translatedTokens.get(i);
            if (i > 0) {
                String prev = translatedTokens.get(i - 1);
                if (needsSpaceBetween(prev, tok)) {
                    sb.append(' ');
                }
            }
            sb.append(tok);
        }
        sb.append(suffix);
        return sb.toString();
    }

    private String resolveCoreWord(String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        String hit = lookupSingleWordExactOrCore(token, lower);
        if (hit != null) {
            return hit;
        }

        // Simple plural normalization: -s, -es, -ies -> -y
        if (lower.endsWith("s") && lower.length() > 3) {
            String minusS = lower.substring(0, lower.length() - 1);
            hit = lookupSingleWordNormalized(minusS);
            if (hit != null) {
                return hit;
            }
        }
        if (lower.endsWith("ies") && lower.length() > 4) {
            String toY = lower.substring(0, lower.length() - 3) + "y";
            hit = lookupSingleWordNormalized(toY);
            if (hit != null) {
                return hit;
            }
        }
        if (lower.endsWith("es") && lower.length() > 4) {
            String minusEs = lower.substring(0, lower.length() - 2);
            hit = lookupSingleWordNormalized(minusEs);
            if (hit != null) {
                return hit;
            }
        }

        // Hyphenated compound word like "auto-save"
        int dash = token.indexOf('-');
        if (dash > 0 && dash < token.length() - 1) {
            String left = resolveCoreWord(token.substring(0, dash));
            String right = resolveCoreWord(token.substring(dash + 1));
            if (left != null && right != null) {
                return left + right;
            }
        }
        return null;
    }

    private String lookupSingleWordExactOrCore(String rawToken, String lower) {
        // Mobile / exact single word takes precedence if present
        String mob = data.lookupMobileExact(rawToken);
        if (mob != null) {
            return mob;
        }
        String core = data.lookupCoreWord(lower);
        if (core != null) {
            return core;
        }
        String win = data.lookupWindowsExact(rawToken);
        if (win != null) {
            return win;
        }
        String mobLower = data.lookupMobileLower(lower);
        if (mobLower != null) {
            return mobLower;
        }
        return data.lookupWindowsLower(lower);
    }

    private String lookupSingleWordNormalized(String lowerStem) {
        String core = data.lookupCoreWord(lowerStem);
        if (core != null) {
            return core;
        }
        String mobLower = data.lookupMobileLower(lowerStem);
        if (mobLower != null) {
            return mobLower;
        }
        return data.lookupWindowsLower(lowerStem);
    }

    private static boolean containsDisallowedCoreWordChar(String s) {
        for (int i = 0, len = s.length(); i < len; i++) {
            char c = s.charAt(i);
            switch (c) {
                case '/':
                case '\\':
                case '=':
                case '{':
                case '}':
                case '[':
                case ']':
                case '<':
                case '>':
                case ';':
                case '$':
                case '@':
                case '#':
                case '*':
                case '^':
                case '~':
                case '`':
                case '|':
                case '_':
                case '(':
                case ')':
                case '"':
                case '\'':
                    return true;
                default:
                    break;
            }
        }
        return false;
    }

    private static boolean needsSpaceBetween(String prev, String next) {
        if (prev.isEmpty() || next.isEmpty()) {
            return false;
        }
        char p = prev.charAt(prev.length() - 1);
        char n = next.charAt(0);
        boolean prevAsciiAlnum = isAsciiAlnum(p);
        boolean nextAsciiAlnum = isAsciiAlnum(n);
        // Add space when separating ASCII digits/letters from adjacent token, but join CJK directly.
        return prevAsciiAlnum || nextAsciiAlnum;
    }

    private static boolean isAsciiAlnum(char c) {
        return (c >= '0' && c <= '9') || (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
    }

    private void maybeCaptureUntranslated(TranslationConfig cfg, String layerTag, String input) {
        if (!cfg.captureUntranslated) {
            return;
        }
        UntranslatedListener listener = this.untranslatedListener;
        if (listener == null) {
            return;
        }
        String core = input.trim();
        if (core.length() < MIN_CAPTURE_LEN || core.length() > MAX_CAPTURE_LEN) {
            return;
        }
        if (core.indexOf('\n') >= 0 || core.indexOf('\r') >= 0) {
            return;
        }
        if (!ContentShield.hasLatinLetters(core) || ContentShield.looksLikeCodeOrPath(core)) {
            return;
        }

        boolean isNew;
        synchronized (captureLock) {
            if (capturedSet.containsKey(core)) {
                isNew = false;
            } else {
                capturedSet.put(core, Boolean.TRUE);
                isNew = true;
            }
        }
        if (isNew) {
            String layer = (layerTag != null && !layerTag.trim().isEmpty()) ? layerTag : "UNKNOWN";
            listener.onUntranslated(layer, core);
        }
    }

    private static List<String> extractFormatSpecifiers(String text) {
        List<String> specs = new ArrayList<>(4);
        Matcher m = FORMAT_SPEC_PATTERN.matcher(text);
        while (m.find()) {
            specs.add(m.group());
        }
        return specs;
    }

    private static boolean isValidFormatTranslation(List<String> origSpecs, String translated) {
        List<String> transSpecs = new ArrayList<>(origSpecs.size());
        Matcher m = FORMAT_SPEC_PATTERN.matcher(translated);
        int matchedPercentCount = 0;
        while (m.find()) {
            String spec = m.group();
            transSpecs.add(spec);
            matchedPercentCount += "%%".equals(spec) ? 2 : 1;
        }

        // Verify no stray unescaped '%' exists in translated template.
        int totalPercentCount = 0;
        for (int i = 0, len = translated.length(); i < len; i++) {
            if (translated.charAt(i) == '%') {
                totalPercentCount++;
            }
        }
        if (totalPercentCount != matchedPercentCount) {
            return false;
        }

        if (origSpecs.size() != transSpecs.size()) {
            return false;
        }

        // Exact multiset match for all specifiers.
        Map<String, Integer> origCounts = new HashMap<>(origSpecs.size());
        List<String> origNonPositional = new ArrayList<>();
        for (String s : origSpecs) {
            Integer c = origCounts.get(s);
            origCounts.put(s, Integer.valueOf(c == null ? 1 : c.intValue() + 1));
            if (!"%%".equals(s) && !POSITIONAL_SPEC_PATTERN.matcher(s).find()) {
                origNonPositional.add(s);
            }
        }

        Map<String, Integer> transCounts = new HashMap<>(transSpecs.size());
        List<String> transNonPositional = new ArrayList<>();
        for (String s : transSpecs) {
            Integer c = transCounts.get(s);
            transCounts.put(s, Integer.valueOf(c == null ? 1 : c.intValue() + 1));
            if (!"%%".equals(s) && !POSITIONAL_SPEC_PATTERN.matcher(s).find()) {
                transNonPositional.add(s);
            }
        }

        if (!origCounts.equals(transCounts)) {
            return false;
        }
        // Non-positional specifiers (%s, %d, etc.) must preserve exact sequence order.
        return origNonPositional.equals(transNonPositional);
    }

    /**
     * FNV-1a 32-bit hash for long-miss cache deduplication.
     */
    public static int fnv1a32(String s) {
        int hash = 0x811c9dc5;
        for (int i = 0, len = s.length(); i < len; i++) {
            char c = s.charAt(i);
            hash ^= (c & 0xFF);
            hash *= 0x01000193;
            if ((c >>> 8) != 0) {
                hash ^= ((c >>> 8) & 0xFF);
                hash *= 0x01000193;
            }
        }
        return hash;
    }

    private static long longMissKey(String s) {
        long h = fnv1a32(s) & 0xFFFFFFFFL;
        long len = s.length() & 0xFFFFFFFFL;
        return (h << 32) | len;
    }

    private static long elapsed(long startNanos) {
        return Math.max(0L, System.nanoTime() - startNanos);
    }
}
