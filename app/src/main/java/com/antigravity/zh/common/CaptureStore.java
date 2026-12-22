package com.antigravity.zh.common;

import com.antigravity.zh.engine.ContentShield;
import com.antigravity.zh.engine.SimpleJson;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Thread-safe, deduplicated persistent store (cap 500 entries) for captured
 * untranslated UI strings. Stored as TSV: count\tlastSeenMs\tlayer\tescapedText.
 * Pure Java (no Android dependencies).
 */
public final class CaptureStore {
    public static final int MAX_ENTRIES = 500;
    private static final String LOG_MARKER = "[AG-ZH][MISS]";

    public static final class Entry {
        public final String text;
        public final String layer;
        public final int count;
        public final long lastSeenMs;

        public Entry(String text, String layer, int count, long lastSeenMs) {
            this.text = text;
            this.layer = layer;
            this.count = count;
            this.lastSeenMs = lastSeenMs;
        }

        @Override
        public String toString() {
            return "Entry{layer='" + layer + "', count=" + count
                    + ", lastSeenMs=" + lastSeenMs + ", text='" + text + "'}";
        }
    }

    private final File file;
    private final Map<String, Entry> entries = new LinkedHashMap<>();

    public CaptureStore(File file) {
        this.file = file;
        loadFromDisk();
    }

    public synchronized void record(String layer, String text) {
        if (recordInternal(layer, text, 1, System.currentTimeMillis())) {
            persistToDisk();
        }
    }

    public synchronized List<Entry> getEntries() {
        List<Entry> list = new ArrayList<>(entries.values());
        Collections.sort(list, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                int cmp = Long.compare(b.lastSeenMs, a.lastSeenMs);
                if (cmp != 0) {
                    return cmp;
                }
                cmp = Integer.compare(b.count, a.count);
                if (cmp != 0) {
                    return cmp;
                }
                return a.text.compareTo(b.text);
            }
        });
        return Collections.unmodifiableList(list);
    }

    public synchronized int size() {
        return entries.size();
    }

    public synchronized void clear() {
        entries.clear();
        if (file != null && file.exists()) {
            if (!file.delete()) {
                persistToDisk();
            }
        }
    }

    /**
     * Imports untranslated strings from:
     * 1) Logcat / Xposed logs containing "[AG-ZH][MISS]" markers (ignores unrelated log lines when marker is present),
     * 2) Persisted TSV lines ("count\tlastSeenMs\tlayer\tescapedText"),
     * 3) Raw newline-delimited English UI lines (ignoring blank and '#' comment lines).
     *
     * @return number of valid records processed/imported.
     */
    public synchronized int importFromText(String rawLogOrLines) {
        if (rawLogOrLines == null || rawLogOrLines.trim().isEmpty()) {
            return 0;
        }
        String[] lines = rawLogOrLines.split("\\r?\\n");
        boolean hasMarkerLines = false;
        for (String line : lines) {
            if (line.indexOf(LOG_MARKER) >= 0) {
                hasMarkerLines = true;
                break;
            }
        }

        int imported = 0;
        long baseNow = System.currentTimeMillis();
        for (int i = 0; i < lines.length; i++) {
            String rawLine = lines[i];
            if (rawLine == null) {
                continue;
            }
            if (hasMarkerLines) {
                int markerIdx = rawLine.indexOf(LOG_MARKER);
                if (markerIdx < 0) {
                    continue;
                }
                String tail = rawLine.substring(markerIdx + LOG_MARKER.length()).trim();
                if (tail.isEmpty()) {
                    continue;
                }
                String layer = "LOG";
                String text = tail;
                if (tail.startsWith("[")) {
                    int close = tail.indexOf(']');
                    if (close > 1) {
                        layer = sanitizeLayer(tail.substring(1, close));
                        text = tail.substring(close + 1).trim();
                        if (text.startsWith(":") || text.startsWith("-")) {
                            text = text.substring(1).trim();
                        }
                    }
                } else if (tail.startsWith("layer=")) {
                    int textKeyIdx = tail.indexOf(" text=");
                    if (textKeyIdx > "layer=".length()) {
                        layer = sanitizeLayer(tail.substring("layer=".length(), textKeyIdx));
                        text = tail.substring(textKeyIdx + " text=".length()).trim();
                    }
                }
                text = unescapeTsv(text);
                if (recordInternal(layer, text, 1, baseNow + i)) {
                    imported++;
                }
                continue;
            }

            String trimmed = rawLine.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }

            // Try TSV format: count\tlastSeenMs\tlayer\tescapedText
            if (tryImportTsvLine(rawLine)) {
                imported++;
                continue;
            }

            // Raw line fallback: support optional "English = " lines by taking LHS if RHS is empty.
            String candidate = trimmed;
            int eq = candidate.indexOf('=');
            if (eq > 0 && candidate.substring(eq + 1).trim().isEmpty()) {
                candidate = candidate.substring(0, eq).trim();
            }
            if (recordInternal("IMPORT", candidate, 1, baseNow + i)) {
                imported++;
            }
        }

        if (imported > 0) {
            persistToDisk();
        }
        return imported;
    }

    public synchronized String exportAsCustomRulesTemplate() {
        List<Entry> sorted = getEntries();
        StringBuilder sb = new StringBuilder(Math.max(128, sorted.size() * 48));
        sb.append("# Antigravity Android ZH - Captured Untranslated Strings\n");
        sb.append("# Format: English = 中文  (empty right side keeps original English)\n");
        if (sorted.isEmpty()) {
            sb.append("# (No captured entries yet)\n");
            return sb.toString();
        }
        for (Entry e : sorted) {
            String singleLine = e.text.replace('\r', ' ').replace('\n', ' ').trim();
            if (singleLine.isEmpty()) {
                continue;
            }
            sb.append("# [").append(e.layer).append("] x").append(e.count).append('\n');
            sb.append(singleLine).append(" = \n");
        }
        return sb.toString();
    }

    public synchronized String exportAsJson() {
        List<Entry> sorted = getEntries();
        List<Map<String, Object>> items = new ArrayList<>(sorted.size());
        for (Entry e : sorted) {
            Map<String, Object> obj = new LinkedHashMap<>();
            obj.put("text", e.text);
            obj.put("layer", e.layer);
            obj.put("count", Integer.valueOf(e.count));
            obj.put("lastSeenMs", Long.valueOf(e.lastSeenMs));
            items.add(obj);
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("count", Integer.valueOf(sorted.size()));
        root.put("entries", items);
        return SimpleJson.toJsonObject(root);
    }

    private boolean recordInternal(String layer, String text, int deltaCount, long timestampMs) {
        if (text == null) {
            return false;
        }
        String normalized = text.trim();
        if (normalized.isEmpty() || !ContentShield.hasLatinLetters(normalized)) {
            return false;
        }
        String cleanLayer = sanitizeLayer(layer);
        int safeCount = Math.max(1, deltaCount);
        long safeTs = timestampMs > 0L ? timestampMs : System.currentTimeMillis();

        Entry existing = entries.get(normalized);
        if (existing != null) {
            int newCount = existing.count + safeCount;
            long newTs = Math.max(existing.lastSeenMs, safeTs);
            String keptLayer = !"UNKNOWN".equals(cleanLayer) ? cleanLayer : existing.layer;
            entries.put(normalized, new Entry(normalized, keptLayer, newCount, newTs));
            return true;
        }

        if (entries.size() >= MAX_ENTRIES) {
            evictOldest();
        }
        entries.put(normalized, new Entry(normalized, cleanLayer, safeCount, safeTs));
        return true;
    }

    private void evictOldest() {
        String oldestKey = null;
        long oldestTs = Long.MAX_VALUE;
        for (Map.Entry<String, Entry> item : entries.entrySet()) {
            long ts = item.getValue().lastSeenMs;
            if (oldestKey == null || ts < oldestTs) {
                oldestKey = item.getKey();
                oldestTs = ts;
            }
        }
        if (oldestKey != null) {
            entries.remove(oldestKey);
        }
    }

    private boolean tryImportTsvLine(String line) {
        int tab1 = line.indexOf('\t');
        if (tab1 <= 0) {
            return false;
        }
        int tab2 = line.indexOf('\t', tab1 + 1);
        if (tab2 <= tab1 + 1) {
            return false;
        }
        int tab3 = line.indexOf('\t', tab2 + 1);
        if (tab3 <= tab2 + 1 || tab3 + 1 >= line.length()) {
            return false;
        }
        try {
            int count = Integer.parseInt(line.substring(0, tab1).trim());
            long lastSeenMs = Long.parseLong(line.substring(tab1 + 1, tab2).trim());
            if (count <= 0 || lastSeenMs <= 0L) {
                return false;
            }
            String layer = sanitizeLayer(line.substring(tab2 + 1, tab3));
            String text = unescapeTsv(line.substring(tab3 + 1));
            return recordInternal(layer, text, count, lastSeenMs);
        } catch (NumberFormatException ignored) {
            return false;
        }
    }

    private void loadFromDisk() {
        if (file == null || !file.isFile()) {
            return;
        }
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }
                tryImportTsvLine(line);
            }
        } catch (IOException ignored) {
            // Gracefully ignore unreadable/corrupt capture files.
        }
    }

    private void persistToDisk() {
        if (file == null) {
            return;
        }
        File parent = file.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File temp = new File(parent, file.getName() + ".tmp");
        try {
            writeTsv(temp);
            if (temp.renameTo(file)) {
                return;
            }
            // Fallback for filesystems where renameTo does not overwrite atomically.
            writeTsv(file);
            temp.delete();
        } catch (IOException ignored) {
            temp.delete();
        }
    }

    private void writeTsv(File target) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(target), StandardCharsets.UTF_8))) {
            for (Entry e : entries.values()) {
                writer.write(Integer.toString(e.count));
                writer.write('\t');
                writer.write(Long.toString(e.lastSeenMs));
                writer.write('\t');
                writer.write(sanitizeLayer(e.layer));
                writer.write('\t');
                writer.write(escapeTsv(e.text));
                writer.write('\n');
            }
        }
    }

    private static String sanitizeLayer(String layer) {
        if (layer == null) {
            return "UNKNOWN";
        }
        String trimmed = layer.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim();
        return trimmed.isEmpty() ? "UNKNOWN" : trimmed;
    }

    private static String escapeTsv(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                default:
                    sb.append(c);
                    break;
            }
        }
        return sb.toString();
    }

    private static String unescapeTsv(String s) {
        if (s.indexOf('\\') < 0) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char next = s.charAt(i + 1);
                switch (next) {
                    case '\\':
                        sb.append('\\');
                        i++;
                        break;
                    case 't':
                        sb.append('\t');
                        i++;
                        break;
                    case 'n':
                        sb.append('\n');
                        i++;
                        break;
                    case 'r':
                        sb.append('\r');
                        i++;
                        break;
                    default:
                        sb.append(c);
                        break;
                }
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }
}
