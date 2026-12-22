package com.antigravity.zh.engine;

/**
 * Detailed outcome of a single translation request.
 */
public final class TranslationResult {
    public static final String SOURCE_NONE = "NONE";
    public static final String SOURCE_SHIELDED = "SHIELDED";
    public static final String SOURCE_CUSTOM = "CUSTOM";
    public static final String SOURCE_EXACT = "EXACT";
    public static final String SOURCE_MOBILE = "MOBILE";
    public static final String SOURCE_DYNAMIC = "DYNAMIC";
    public static final String SOURCE_SEGMENT = "SEGMENT";
    public static final String SOURCE_CORE_WORDS = "CORE_WORDS";
    public static final String SOURCE_CACHE = "CACHE";

    public final String text;
    public final boolean translated;
    public final String source;
    public final long elapsedNanos;

    public TranslationResult(String text, boolean translated, String source, long elapsedNanos) {
        this.text = text;
        this.translated = translated;
        this.source = source != null ? source : SOURCE_NONE;
        this.elapsedNanos = elapsedNanos;
    }

    @Override
    public String toString() {
        return "TranslationResult{"
                + "translated=" + translated
                + ", source='" + source + '\''
                + ", elapsedNanos=" + elapsedNanos
                + ", text='" + text + '\''
                + '}';
    }
}
