package com.antigravity.zh.engine;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Immunity guards ported from Windows Antigravity-Chinese-Localization and extended
 * for Android resource names, code snippets, file paths, URLs, identifiers, and long prose.
 */
public final class ContentShield {
    private static final int MAX_UNCURATED_PROSE_LEN = 220;

    private static final Set<String> EXACT_PROTECTED_RES_NAMES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "google_api_key",
            "google_app_id",
            "google_crash_reporting_api_key",
            "google_storage_bucket",
            "default_web_client_id",
            "gcm_defaultsenderid",
            "firebase_database_url",
            "project_id",
            "ga_trackingid",
            "androidx_startup",
            "font"
    )));

    private static final String[] PROTECTED_RES_PREFIXES = new String[] {
            "pref_key_",
            "prefs_key_",
            "preference_key_",
            "url_",
            "uri_",
            "endpoint_",
            "host_",
            "hostname_",
            "domain_",
            "authority_",
            "provider_",
            "file_provider_",
            "fileprovider_",
            "package_",
            "pkg_",
            "mime_",
            "regex_",
            "regexp_",
            "pattern_",
            "firebase_",
            "gcm_",
            "fcm_",
            "com_google_",
            "com_crashlytics_",
            "crashlytics_",
            "analytics_",
            "telemetry_",
            "metric_",
            "channel_id",
            "notification_channel_id",
            "notif_channel_id",
            "route_",
            "deeplink_",
            "deep_link_",
            "scheme_",
            "intent_action_",
            "font_family",
            "font_path",
            "font_provider_",
            "typeface_",
            "token_",
            "secret_",
            "api_key",
            "client_id",
            "oauth_",
            "scope_",
            "sql_",
            "db_table_",
            "db_column_",
            "androidx_",
            "material_motion_",
            "m3_sys_motion_",
            "m3_ref_typeface_",
            "mtrl_",
            "path_password_"
    };

    private static final String[] PROTECTED_RES_SUFFIXES = new String[] {
            "_url",
            "_uri",
            "_endpoint",
            "_host",
            "_hostname",
            "_domain",
            "_authority",
            "_authorities",
            "_package",
            "_package_name",
            "_pkg",
            "_key",
            "_pref_key",
            "_prefs_key",
            "_preference_key",
            "_token",
            "_secret",
            "_mime",
            "_mime_type",
            "_mimetype",
            "_regex",
            "_regexp",
            "_pattern",
            "_channel_id",
            "_group_id",
            "_route",
            "_deeplink",
            "_deep_link",
            "_scheme",
            "_font_family",
            "_typeface",
            "_class",
            "_class_name",
            "_classname",
            "_component",
            "_intent_action",
            "_provider",
            "_file_provider",
            "_analytics_id",
            "_tracking_id",
            "_api_key",
            "_client_id",
            "_app_id",
            "_sender_id",
            "_bucket",
            "_svg_path",
            "_vector_path",
            "_file_path",
            "_filepath",
            "_uuid",
            "_date_pattern",
            "_format_iso"
    };

    private static final String[] PROTECTED_RES_CONTAINS = new String[] {
            "_url_",
            "_uri_",
            "_authority_",
            "_mime_",
            "_regex_",
            "_regexp_",
            "_channel_id_",
            "_pref_key_",
            "_font_family_",
            "_typeface_",
            "_analytics_",
            "_firebase_",
            "_deeplink_",
            "_deep_link_",
            "_api_key_",
            "_token_",
            "_provider_authority",
            "_intent_action_",
            "_package_name_"
    };

    private static final String[] UI_RES_SUFFIXES = new String[] {
            "_title",
            "_label",
            "_text",
            "_hint",
            "_desc",
            "_description",
            "_summary",
            "_message",
            "_button",
            "_btn",
            "_placeholder",
            "_subtitle",
            "_tooltip",
            "_header"
    };

    private static final Set<String> FILE_EXTENSIONS = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "java", "kt", "kts", "ts", "tsx", "js", "jsx", "mjs", "cjs", "py", "go", "rs",
            "c", "cc", "cpp", "h", "hpp", "cs", "rb", "php", "swift", "dart", "scala",
            "json", "xml", "yaml", "yml", "toml", "md", "txt", "sh", "bash", "zsh", "bat", "ps1",
            "gradle", "apk", "aab", "dex", "jar", "aar", "so", "dll", "exe", "dmg",
            "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "mp4", "mp3", "wav", "pdf",
            "html", "htm", "css", "scss", "less", "sql", "log", "tsv", "csv",
            "lock", "env", "conf", "cfg", "ini", "properties", "class", "zip", "tar", "gz", "tgz", "7z"
    )));

    private static final Pattern SCHEME_PATTERN = Pattern.compile(
            "(?i)(?:^|\\s)(?:https?|wss?|ftp|file|content|android-app|chrome|about|vscode|antigravity)://|(?i)^(?:mailto|tel|data):"
    );
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
    );
    private static final Pattern DOMAIN_PATTERN = Pattern.compile(
            "^(?:localhost:\\d+|\\d{1,3}(?:\\.\\d{1,3}){3}(?::\\d+)?|(?:[A-Za-z0-9-]+\\.)+(?:com|org|net|io|dev|app|ai|cn|jp|gov|edu|co|me|gg|xyz|cloud|google|local)(?::\\d+)?(?:/\\S*)?)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern WINDOWS_PATH_PATTERN = Pattern.compile("^[A-Za-z]:[\\\\/].*");
    private static final Pattern UNIX_PATH_PATTERN = Pattern.compile("^(?:/|\\./|\\.\\./|~/)[^\\s]+$");
    private static final Pattern UUID_PATTERN = Pattern.compile(
            "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    );
    private static final Pattern HEX_HASH_PATTERN = Pattern.compile("^(?:0x[0-9a-fA-F]{4,64}|[0-9a-fA-F]{7,64})$");
    private static final Pattern VERSION_TAG_PATTERN = Pattern.compile(
            "^[vV]?\\d+\\.\\d+(?:\\.\\d+)?(?:[-+][0-9A-Za-z.-]+)?$"
    );
    private static final Pattern CLI_FLAG_PATTERN = Pattern.compile(
            "^(?:--[A-Za-z0-9][A-Za-z0-9_-]*(?:=\\S+|\\s+\\S+)?|-[A-Za-z]{1,4}(?:\\s+\\S+)?)$"
    );
    private static final Pattern SHORTCUT_PATTERN = Pattern.compile(
            "^(?:(?:Ctrl|Cmd|Command|Alt|Option|Opt|Shift|Meta|Super|Win|Fn)\\+)+(?:[A-Za-z0-9]|F\\d{1,2}|Tab|Enter|Return|Esc|Escape|Space|Del|Delete|Backspace|Home|End|PgUp|PgDn|Up|Down|Left|Right|\\[|\\]|/|\\\\|,|\\.|;|-|=)$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern MAC_SHORTCUT_PATTERN = Pattern.compile("^[⌘⇧⌥⌃]+[A-Za-z0-9]$");
    private static final Pattern REVERSE_DNS_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*(?:\\.[a-z][a-z0-9_]*){2,}$");
    private static final Pattern FUNC_CALL_PATTERN = Pattern.compile("^[a-zA-Z_$][a-zA-Z0-9_$.]*\\([^\\n]{0,120}\\);?$");
    private static final Pattern SQL_PATTERN = Pattern.compile(
            "(?i)^(?:SELECT\\s+.+\\s+FROM\\s+|INSERT\\s+INTO\\s+|UPDATE\\s+\\S+\\s+SET\\s+|DELETE\\s+FROM\\s+|CREATE\\s+(?:TABLE|INDEX|VIEW)\\s+|ALTER\\s+TABLE\\s+|DROP\\s+TABLE\\s+)"
    );
    private static final Pattern CODE_KEYWORD_START = Pattern.compile(
            "^(?:import\\s+[\\w.{*]|export\\s+(?:default|const|let|var|function|class|interface|type)\\s+|package\\s+[a-z][a-z0-9_.]+|function\\s+[\\w$]+\\s*\\(|(?:const|let|var)\\s+[\\w$]+\\s*=|(?:public|private|protected)\\s+(?:static\\s+|final\\s+)*(?:class|interface|enum|void|[A-Z]\\w*)\\s+|class\\s+[A-Z]\\w*\\s*(?:extends|implements|\\{)|def\\s+[a-zA-Z_]\\w*\\s*\\(|fn\\s+[a-zA-Z_]\\w*\\s*\\(|return\\s+[^\\s].*;|#include\\s*[<\"])"
    );
    private static final Pattern CLI_COMMAND_START = Pattern.compile(
            "^(?:\\$\\s+\\S+|(?:git|npm|pnpm|yarn|npx|adb|sudo|chmod|chown|docker|kubectl|curl|wget|javac|java|python3?|pip3?|gradle|\\./gradlew|./build\\.sh)\\s+(?:clone|pull|push|checkout|commit|status|diff|rebase|merge|log|branch|stash|reset|add|install|run|exec|build|test|shell|devices|apt-get|ps|up|down|-).*)$"
    );
    private static final Pattern STACK_TRACE_PATTERN = Pattern.compile(
            "^at\\s+[a-zA-Z0-9_.$]+\\([A-Za-z0-9_.]+:\\d+\\)$"
    );
    private static final Pattern MODEL_OR_CODE_KEBAB = Pattern.compile(
            "^[a-z][a-z0-9]*-(?:[a-z0-9]*\\d[a-z0-9.]*)(?:-[a-z0-9.]+)*$"
    );

    private ContentShield() {
    }

    public static boolean hasLatinLetters(String s) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        for (int i = 0, len = s.length(); i < len; i++) {
            char c = s.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')) {
                return true;
            }
        }
        return false;
    }

    public static boolean isProtectedResourceName(String entryName) {
        if (entryName == null || entryName.isEmpty()) {
            return false;
        }
        String lower = entryName.toLowerCase(Locale.ROOT);
        if (EXACT_PROTECTED_RES_NAMES.contains(lower)) {
            return true;
        }
        for (String suffix : PROTECTED_RES_SUFFIXES) {
            if (lower.endsWith(suffix)) {
                return true;
            }
        }
        for (String sub : PROTECTED_RES_CONTAINS) {
            if (lower.indexOf(sub) >= 0) {
                return true;
            }
        }
        // Check if this explicitly ends with a UI text suffix before broad prefix checks.
        boolean hasUiSuffix = false;
        for (String uiSuffix : UI_RES_SUFFIXES) {
            if (lower.endsWith(uiSuffix)) {
                hasUiSuffix = true;
                break;
            }
        }
        for (String prefix : PROTECTED_RES_PREFIXES) {
            if (lower.startsWith(prefix)) {
                // Keep genuinely internal namespaces protected regardless of suffix.
                if (prefix.startsWith("firebase_") || prefix.startsWith("com_google_")
                        || prefix.startsWith("com_crashlytics_") || prefix.startsWith("crashlytics_")
                        || prefix.startsWith("androidx_") || prefix.startsWith("m3_")
                        || prefix.startsWith("mtrl_") || prefix.startsWith("material_motion_")
                        || prefix.startsWith("path_password_") || prefix.startsWith("pref_key_")
                        || prefix.startsWith("prefs_key_") || prefix.startsWith("preference_key_")
                        || prefix.startsWith("channel_id") || prefix.startsWith("notification_channel_id")
                        || prefix.startsWith("notif_channel_id") || prefix.startsWith("font_family")
                        || prefix.startsWith("typeface_") || prefix.startsWith("authority_")
                        || prefix.startsWith("file_provider_") || prefix.startsWith("fileprovider_")
                        || prefix.startsWith("intent_action_") || prefix.startsWith("analytics_")) {
                    return true;
                }
                return !hasUiSuffix;
            }
        }
        return false;
    }

    public static boolean looksLikeCodeOrPath(String trimmed) {
        if (trimmed == null || trimmed.isEmpty()) {
            return false;
        }
        if (trimmed.indexOf("```") >= 0) {
            return true;
        }
        if (SCHEME_PATTERN.matcher(trimmed).find()) {
            return true;
        }
        if (WINDOWS_PATH_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        if (SHORTCUT_PATTERN.matcher(trimmed).matches() || MAC_SHORTCUT_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        if (VERSION_TAG_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        if (CLI_FLAG_PATTERN.matcher(trimmed).matches()) {
            return true;
        }
        if (SQL_PATTERN.matcher(trimmed).find()) {
            return true;
        }
        if (CODE_KEYWORD_START.matcher(trimmed).find()) {
            return true;
        }
        if (CLI_COMMAND_START.matcher(trimmed).matches()) {
            return true;
        }
        if (STACK_TRACE_PATTERN.matcher(trimmed).matches()) {
            return true;
        }

        boolean hasWhitespace = containsWhitespace(trimmed);
        if (!hasWhitespace) {
            if (UNIX_PATH_PATTERN.matcher(trimmed).matches()) {
                return true;
            }
            if (EMAIL_PATTERN.matcher(trimmed).matches()) {
                return true;
            }
            if (UUID_PATTERN.matcher(trimmed).matches()) {
                return true;
            }
            if (isHexHash(trimmed)) {
                return true;
            }
            if (DOMAIN_PATTERN.matcher(trimmed).matches()) {
                return true;
            }
            if (REVERSE_DNS_PATTERN.matcher(trimmed).matches()) {
                return true;
            }
            if (looksLikeOpaqueToken(trimmed)) {
                return true;
            }
            if (looksLikeFilePathOrFilename(trimmed)) {
                return true;
            }
            if (looksLikeCodeIdentifier(trimmed)) {
                return true;
            }
            if (MODEL_OR_CODE_KEBAB.matcher(trimmed).matches()) {
                return true;
            }
        }

        if (FUNC_CALL_PATTERN.matcher(trimmed).matches()) {
            // Avoid flagging simple parenthetical UI labels like "Settings (2)" (which have a space before '(').
            int paren = trimmed.indexOf('(');
            String beforeParen = trimmed.substring(0, paren);
            if (beforeParen.indexOf('.') >= 0 || beforeParen.indexOf('_') >= 0
                    || looksLikeCamelOrPascalIdentifier(beforeParen)
                    || trimmed.endsWith(";") || trimmed.endsWith("()")) {
                return true;
            }
        }

        // Code operators and structural tokens.
        if (containsCodeOperators(trimmed)) {
            return true;
        }

        // JSON / code block braces: e.g. {"a": 1} or if (x) { return; }
        int openBrace = trimmed.indexOf('{');
        int closeBrace = trimmed.lastIndexOf('}');
        if (openBrace >= 0 && closeBrace > openBrace) {
            String inner = trimmed.substring(openBrace + 1, closeBrace);
            if (inner.indexOf(':') >= 0 || inner.indexOf(';') >= 0
                    || inner.indexOf('=') >= 0 || inner.indexOf('"') >= 0
                    || inner.indexOf('(') >= 0) {
                return true;
            }
        }

        // Annotation line like @Override, @SuppressWarnings("deprecation")
        if (trimmed.startsWith("@") && trimmed.length() >= 3 && Character.isUpperCase(trimmed.charAt(1))
                && !hasWhitespace) {
            return true;
        }

        return false;
    }

    public static boolean shouldSkip(String text, boolean shieldEnabled) {
        if (text == null) {
            return true;
        }
        String trimmed = text.trim();
        if (trimmed.isEmpty() || !hasLatinLetters(trimmed)) {
            return true;
        }
        if (!shieldEnabled) {
            return false;
        }
        if (trimmed.length() > MAX_UNCURATED_PROSE_LEN) {
            return true;
        }
        return looksLikeCodeOrPath(trimmed);
    }

    private static boolean containsWhitespace(String s) {
        for (int i = 0, len = s.length(); i < len; i++) {
            if (Character.isWhitespace(s.charAt(i))) {
                return true;
            }
        }
        return false;
    }

    private static boolean isHexHash(String s) {
        if (!HEX_HASH_PATTERN.matcher(s).matches()) {
            return false;
        }
        if (s.startsWith("0x") || s.startsWith("0X") || s.length() >= 16) {
            return true;
        }
        // Require at least one digit for 7..15 char hex strings so English words like "decade" or "facade" aren't flagged.
        for (int i = 0, len = s.length(); i < len; i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') {
                return true;
            }
        }
        return false;
    }

    private static boolean looksLikeOpaqueToken(String s) {
        if (s.startsWith("eyJ") && s.indexOf('.') > 3) {
            return true;
        }
        if (s.startsWith("sk-") || s.startsWith("ghp_") || s.startsWith("gho_")
                || s.startsWith("ghu_") || s.startsWith("AIza")) {
            return s.length() >= 12;
        }
        if (s.length() >= 28) {
            int digits = 0;
            int uppers = 0;
            int lowers = 0;
            for (int i = 0, len = s.length(); i < len; i++) {
                char c = s.charAt(i);
                if (c >= '0' && c <= '9') {
                    digits++;
                } else if (c >= 'A' && c <= 'Z') {
                    uppers++;
                } else if (c >= 'a' && c <= 'z') {
                    lowers++;
                } else if (c != '_' && c != '-' && c != '+' && c != '/' && c != '=' && c != '.') {
                    return false;
                }
            }
            return digits >= 3 && (uppers >= 2 || lowers >= 2);
        }
        return false;
    }

    private static boolean looksLikeFilePathOrFilename(String s) {
        // Hidden dotfiles like .gitignore, .env, .bashrc
        if (s.length() >= 3 && s.charAt(0) == '.' && isAsciiLetter(s.charAt(1)) && !s.startsWith("..")) {
            return true;
        }
        int slashCount = 0;
        for (int i = 0, len = s.length(); i < len; i++) {
            char c = s.charAt(i);
            if (c == '/' || c == '\\') {
                slashCount++;
            }
        }
        if (slashCount >= 2) {
            return true;
        }
        // Check known file extension (after last '.')
        int lastDot = s.lastIndexOf('.');
        if (lastDot > 0 && lastDot < s.length() - 1) {
            // Reject ellipsis like "Loading..."
            if (s.charAt(lastDot - 1) != '.') {
                String ext = s.substring(lastDot + 1).toLowerCase(Locale.ROOT);
                if (FILE_EXTENSIONS.contains(ext)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean looksLikeCodeIdentifier(String s) {
        // snake_case or SCREAMING_SNAKE_CASE (must contain '_' flanked by identifier chars)
        int underscore = s.indexOf('_');
        if (underscore >= 0) {
            boolean validIdent = true;
            boolean hasLetter = false;
            for (int i = 0, len = s.length(); i < len; i++) {
                char c = s.charAt(i);
                if (isAsciiLetter(c)) {
                    hasLetter = true;
                } else if (!(c >= '0' && c <= '9') && c != '_') {
                    validIdent = false;
                    break;
                }
            }
            if (validIdent && hasLetter && s.length() >= 3) {
                return true;
            }
        }
        return looksLikeCamelOrPascalIdentifier(s);
    }

    private static boolean looksLikeCamelOrPascalIdentifier(String s) {
        int len = s.length();
        if (len < 3) {
            return false;
        }
        char first = s.charAt(0);
        if (!isAsciiLetter(first)) {
            return false;
        }
        boolean hasLower = false;
        int lowerToUpperTransitions = 0;
        for (int i = 0; i < len; i++) {
            char c = s.charAt(i);
            if (c >= 'a' && c <= 'z') {
                hasLower = true;
            } else if (c >= 'A' && c <= 'Z') {
                if (i > 0 && isLowerOrDigit(s.charAt(i - 1))) {
                    lowerToUpperTransitions++;
                }
            } else if (!(c >= '0' && c <= '9')) {
                return false;
            }
        }
        if (!hasLower) {
            return false;
        }
        // camelCase: starts lowercase and has at least one internal uppercase letter (e.g. isEnabled, translateText)
        if (first >= 'a' && first <= 'z' && lowerToUpperTransitions >= 1) {
            return true;
        }
        // PascalCase code identifier: starts uppercase, has lower letters, and has >= 1 internal lower->Upper transition (e.g. MainActivity, NullPointerException)
        return (first >= 'A' && first <= 'Z' && lowerToUpperTransitions >= 1);
    }

    private static boolean containsCodeOperators(String s) {
        if (s.indexOf("=>") >= 0
                || s.indexOf("::") >= 0
                || s.indexOf("!==") >= 0
                || s.indexOf("===") >= 0
                || s.indexOf("&&") >= 0
                || s.indexOf("||") >= 0
                || s.indexOf("/*") >= 0
                || s.indexOf("*/") >= 0
                || s.indexOf("</") >= 0
                || s.indexOf("/>") >= 0
                || s.indexOf("<?") >= 0
                || s.indexOf("->") >= 0) {
            return true;
        }
        // Code comment "//" (URLs were already handled above)
        int doubleSlash = s.indexOf("//");
        if (doubleSlash >= 0) {
            return true;
        }
        // Code variable/interpolation like ${foo} or $HOME
        int dollarBrace = s.indexOf("${");
        if (dollarBrace >= 0 && s.indexOf('}', dollarBrace) > dollarBrace) {
            return true;
        }
        // Semicolon-terminated statement (e.g. "x = 1;" or "foo();")
        if (s.endsWith(";") && (s.indexOf('=') >= 0 || s.indexOf('(') >= 0)) {
            return true;
        }
        return false;
    }

    private static boolean isAsciiLetter(char c) {
        return (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z');
    }

    private static boolean isLowerOrDigit(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9');
    }
}
