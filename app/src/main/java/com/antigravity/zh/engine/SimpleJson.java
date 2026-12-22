package com.antigravity.zh.engine;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Zero-dependency, RFC 8259 compliant recursive-descent JSON parser and serializer.
 * Pure Java (Android API 29+ and JVM 17+ compatible).
 */
public final class SimpleJson {
    private static final int MAX_DEPTH = 128;

    private SimpleJson() {
    }

    public static final class JsonException extends IllegalArgumentException {
        private static final long serialVersionUID = 1L;

        public JsonException(String message) {
            super(message);
        }
    }

    /**
     * Reads all UTF-8 bytes from an InputStream without relying on API 33+ InputStream.readAllBytes().
     */
    public static String readUtf8(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream(8192);
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    public static Object parse(String json) {
        if (json == null) {
            throw new JsonException("JSON input is null");
        }
        Parser parser = new Parser(json);
        Object value = parser.parseValue(0);
        parser.skipWhitespace();
        if (parser.pos < parser.len) {
            throw parser.error("Unexpected trailing character '" + parser.src.charAt(parser.pos) + "'");
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> parseObject(String json) {
        Object val = parse(json);
        if (!(val instanceof Map)) {
            throw new JsonException("Expected JSON object at root");
        }
        return (Map<String, Object>) val;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> parseArray(String json) {
        Object val = parse(json);
        if (!(val instanceof List)) {
            throw new JsonException("Expected JSON array at root");
        }
        return (List<Object>) val;
    }

    /**
     * Fast path for parsing flat string dictionaries ({ "key": "value", ... }).
     * Preserves key order via LinkedHashMap and skips null values gracefully.
     */
    public static Map<String, String> parseStringMap(String json) {
        if (json == null) {
            throw new JsonException("JSON input is null");
        }
        Parser parser = new Parser(json);
        Map<String, String> result = parser.parseFlatStringMap();
        parser.skipWhitespace();
        if (parser.pos < parser.len) {
            throw parser.error("Unexpected trailing character '" + parser.src.charAt(parser.pos) + "'");
        }
        return result;
    }

    public static Map<String, String> parseStringMap(InputStream in) throws IOException {
        if (in == null) {
            return new LinkedHashMap<>();
        }
        String text = readUtf8(in);
        if (text.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        return parseStringMap(text);
    }

    public static Map<String, Object> parseObject(InputStream in) throws IOException {
        if (in == null) {
            return new LinkedHashMap<>();
        }
        String text = readUtf8(in);
        if (text.trim().isEmpty()) {
            return new LinkedHashMap<>();
        }
        return parseObject(text);
    }

    /**
     * Escapes a string for inclusion inside JSON double quotes (without surrounding quotes).
     */
    public static String escape(String s) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder(s.length() + 16);
        appendEscaped(sb, s);
        return sb.toString();
    }

    /**
     * Returns a JSON-quoted string literal, or "null" if s is null.
     */
    public static String quote(String s) {
        if (s == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(s.length() + 18);
        sb.append('"');
        appendEscaped(sb, s);
        sb.append('"');
        return sb.toString();
    }

    public static String toJsonObject(Map<String, ?> map) {
        if (map == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(Math.max(64, map.size() * 24));
        appendObject(sb, map);
        return sb.toString();
    }

    public static String toJsonArray(Collection<?> list) {
        if (list == null) {
            return "null";
        }
        StringBuilder sb = new StringBuilder(Math.max(32, list.size() * 16));
        appendArray(sb, list);
        return sb.toString();
    }

    public static String toJson(Object value) {
        StringBuilder sb = new StringBuilder(64);
        appendValue(sb, value);
        return sb.toString();
    }

    private static void appendValue(StringBuilder sb, Object value) {
        if (value == null) {
            sb.append("null");
        } else if (value instanceof String) {
            sb.append('"');
            appendEscaped(sb, (String) value);
            sb.append('"');
        } else if (value instanceof Boolean) {
            sb.append(((Boolean) value).booleanValue() ? "true" : "false");
        } else if (value instanceof Number) {
            if (value instanceof Double) {
                double d = ((Double) value).doubleValue();
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    sb.append("null");
                } else {
                    sb.append(value);
                }
            } else if (value instanceof Float) {
                float f = ((Float) value).floatValue();
                if (Float.isNaN(f) || Float.isInfinite(f)) {
                    sb.append("null");
                } else {
                    sb.append(value);
                }
            } else {
                sb.append(value);
            }
        } else if (value instanceof Map<?, ?>) {
            appendObject(sb, (Map<?, ?>) value);
        } else if (value instanceof Collection<?>) {
            appendArray(sb, (Collection<?>) value);
        } else {
            sb.append('"');
            appendEscaped(sb, String.valueOf(value));
            sb.append('"');
        }
    }

    private static void appendObject(StringBuilder sb, Map<?, ?> map) {
        sb.append('{');
        boolean first = true;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            sb.append('"');
            appendEscaped(sb, String.valueOf(entry.getKey()));
            sb.append("\":");
            appendValue(sb, entry.getValue());
        }
        sb.append('}');
    }

    private static void appendArray(StringBuilder sb, Collection<?> list) {
        sb.append('[');
        boolean first = true;
        for (Object item : list) {
            if (!first) {
                sb.append(',');
            }
            first = false;
            appendValue(sb, item);
        }
        sb.append(']');
    }

    private static void appendEscaped(StringBuilder sb, String s) {
        int len = s.length();
        int runStart = 0;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            String replacement = null;
            switch (c) {
                case '"':
                    replacement = "\\\"";
                    break;
                case '\\':
                    replacement = "\\\\";
                    break;
                case '\b':
                    replacement = "\\b";
                    break;
                case '\f':
                    replacement = "\\f";
                    break;
                case '\n':
                    replacement = "\\n";
                    break;
                case '\r':
                    replacement = "\\r";
                    break;
                case '\t':
                    replacement = "\\t";
                    break;
                default:
                    if (c < 0x20) {
                        if (i > runStart) {
                            sb.append(s, runStart, i);
                        }
                        sb.append("\\u00");
                        sb.append(HEX[(c >>> 4) & 0xF]);
                        sb.append(HEX[c & 0xF]);
                        runStart = i + 1;
                    }
                    break;
            }
            if (replacement != null) {
                if (i > runStart) {
                    sb.append(s, runStart, i);
                }
                sb.append(replacement);
                runStart = i + 1;
            }
        }
        if (runStart < len) {
            sb.append(s, runStart, len);
        }
    }

    private static final char[] HEX = "0123456789abcdef".toCharArray();

    private static final class Parser {
        final String src;
        final int len;
        int pos;

        Parser(String src) {
            this.src = src;
            this.len = src.length();
            this.pos = (this.len > 0 && src.charAt(0) == '\uFEFF') ? 1 : 0;
        }

        void skipWhitespace() {
            while (pos < len) {
                char c = src.charAt(pos);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                    pos++;
                } else {
                    break;
                }
            }
        }

        Object parseValue(int depth) {
            if (depth > MAX_DEPTH) {
                throw error("Maximum JSON nesting depth exceeded");
            }
            skipWhitespace();
            if (pos >= len) {
                throw error("Unexpected end of JSON input");
            }
            char c = src.charAt(pos);
            switch (c) {
                case '{':
                    return parseObjectInternal(depth + 1);
                case '[':
                    return parseArrayInternal(depth + 1);
                case '"':
                    return parseString();
                case 't':
                    return parseLiteral("true", Boolean.TRUE);
                case 'f':
                    return parseLiteral("false", Boolean.FALSE);
                case 'n':
                    return parseLiteral("null", null);
                default:
                    if (c == '-' || (c >= '0' && c <= '9')) {
                        return parseNumber();
                    }
                    throw error("Unexpected character '" + c + "'");
            }
        }

        Map<String, Object> parseObjectInternal(int depth) {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skipWhitespace();
            if (pos < len && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (pos >= len || src.charAt(pos) != '"') {
                    throw error("Expected object key string");
                }
                String key = parseString();
                skipWhitespace();
                expect(':');
                Object val = parseValue(depth);
                map.put(key, val);
                skipWhitespace();
                if (pos >= len) {
                    throw error("Unterminated JSON object");
                }
                char c = src.charAt(pos);
                if (c == ',') {
                    pos++;
                } else if (c == '}') {
                    pos++;
                    return map;
                } else {
                    throw error("Expected ',' or '}' in JSON object, got '" + c + "'");
                }
            }
        }

        Map<String, String> parseFlatStringMap() {
            skipWhitespace();
            expect('{');
            Map<String, String> map = new LinkedHashMap<>();
            skipWhitespace();
            if (pos < len && src.charAt(pos) == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipWhitespace();
                if (pos >= len || src.charAt(pos) != '"') {
                    throw error("Expected string key in JSON object");
                }
                String key = parseString();
                skipWhitespace();
                expect(':');
                skipWhitespace();
                if (pos >= len) {
                    throw error("Unexpected end of JSON object");
                }
                char c = src.charAt(pos);
                if (c == '"') {
                    String val = parseString();
                    map.put(key, val);
                } else if (c == 'n') {
                    parseLiteral("null", null);
                } else {
                    Object other = parseValue(1);
                    if (other != null) {
                        map.put(key, String.valueOf(other));
                    }
                }
                skipWhitespace();
                if (pos >= len) {
                    throw error("Unterminated JSON object");
                }
                char sep = src.charAt(pos);
                if (sep == ',') {
                    pos++;
                } else if (sep == '}') {
                    pos++;
                    return map;
                } else {
                    throw error("Expected ',' or '}' in JSON object, got '" + sep + "'");
                }
            }
        }

        List<Object> parseArrayInternal(int depth) {
            expect('[');
            List<Object> list = new ArrayList<>();
            skipWhitespace();
            if (pos < len && src.charAt(pos) == ']') {
                pos++;
                return list;
            }
            while (true) {
                Object item = parseValue(depth);
                list.add(item);
                skipWhitespace();
                if (pos >= len) {
                    throw error("Unterminated JSON array");
                }
                char c = src.charAt(pos);
                if (c == ',') {
                    pos++;
                } else if (c == ']') {
                    pos++;
                    return list;
                } else {
                    throw error("Expected ',' or ']' in JSON array, got '" + c + "'");
                }
            }
        }

        String parseString() {
            expect('"');
            int start = pos;
            StringBuilder sb = null;
            while (pos < len) {
                char c = src.charAt(pos);
                if (c == '"') {
                    String res = (sb == null) ? src.substring(start, pos) : sb.append(src, start, pos).toString();
                    pos++;
                    return res;
                }
                if (c == '\\') {
                    if (sb == null) {
                        sb = new StringBuilder(Math.max(16, (pos - start) + 16));
                    }
                    if (pos > start) {
                        sb.append(src, start, pos);
                    }
                    pos++;
                    if (pos >= len) {
                        throw error("Unterminated escape sequence");
                    }
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"':
                            sb.append('"');
                            break;
                        case '\\':
                            sb.append('\\');
                            break;
                        case '/':
                            sb.append('/');
                            break;
                        case 'b':
                            sb.append('\b');
                            break;
                        case 'f':
                            sb.append('\f');
                            break;
                        case 'n':
                            sb.append('\n');
                            break;
                        case 'r':
                            sb.append('\r');
                            break;
                        case 't':
                            sb.append('\t');
                            break;
                        case 'u':
                            if (pos + 4 > len) {
                                throw error("Truncated \\uXXXX escape");
                            }
                            int code = (hexVal(src.charAt(pos)) << 12)
                                    | (hexVal(src.charAt(pos + 1)) << 8)
                                    | (hexVal(src.charAt(pos + 2)) << 4)
                                    | hexVal(src.charAt(pos + 3));
                            pos += 4;
                            sb.append((char) code);
                            break;
                        default:
                            throw error("Invalid escape sequence '\\" + esc + "'");
                    }
                    start = pos;
                } else if (c < 0x20) {
                    throw error("Unescaped control character 0x" + Integer.toHexString(c) + " in JSON string");
                } else {
                    pos++;
                }
            }
            throw error("Unterminated JSON string");
        }

        int hexVal(char c) {
            if (c >= '0' && c <= '9') {
                return c - '0';
            }
            if (c >= 'a' && c <= 'f') {
                return 10 + (c - 'a');
            }
            if (c >= 'A' && c <= 'F') {
                return 10 + (c - 'A');
            }
            throw error("Invalid hex digit '" + c + "' in \\uXXXX escape");
        }

        Object parseLiteral(String expected, Object value) {
            int n = expected.length();
            if (pos + n > len || !src.regionMatches(pos, expected, 0, n)) {
                throw error("Expected literal '" + expected + "'");
            }
            pos += n;
            return value;
        }

        Number parseNumber() {
            int start = pos;
            boolean isFloat = false;
            if (pos < len && src.charAt(pos) == '-') {
                pos++;
            }
            if (pos >= len) {
                throw error("Invalid number");
            }
            char c = src.charAt(pos);
            if (c == '0') {
                pos++;
            } else if (c >= '1' && c <= '9') {
                pos++;
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            } else {
                throw error("Invalid number start '" + c + "'");
            }
            if (pos < len && src.charAt(pos) == '.') {
                isFloat = true;
                pos++;
                if (pos >= len || !isDigit(src.charAt(pos))) {
                    throw error("Expected digit after decimal point");
                }
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            if (pos < len && (src.charAt(pos) == 'e' || src.charAt(pos) == 'E')) {
                isFloat = true;
                pos++;
                if (pos < len && (src.charAt(pos) == '+' || src.charAt(pos) == '-')) {
                    pos++;
                }
                if (pos >= len || !isDigit(src.charAt(pos))) {
                    throw error("Expected digit in exponent");
                }
                while (pos < len && isDigit(src.charAt(pos))) {
                    pos++;
                }
            }
            String token = src.substring(start, pos);
            try {
                if (!isFloat) {
                    return Long.valueOf(token);
                }
            } catch (NumberFormatException ignored) {
                // Fall back to Double for very large integers.
            }
            try {
                return Double.valueOf(token);
            } catch (NumberFormatException e) {
                throw error("Invalid number '" + token + "'");
            }
        }

        private static boolean isDigit(char c) {
            return c >= '0' && c <= '9';
        }

        void expect(char expected) {
            if (pos >= len || src.charAt(pos) != expected) {
                throw error("Expected '" + expected + "'");
            }
            pos++;
        }

        JsonException error(String message) {
            return new JsonException(message + " at offset " + pos);
        }
    }
}
