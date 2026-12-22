package com.antigravity.zh.xposed;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.LocaleList;
import android.text.Spanned;

import com.antigravity.zh.engine.ContentShield;

import java.util.IllegalFormatException;
import java.util.Locale;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Hooks android.content.res.Resources string, text, quantity, and array getters
 * with ThreadLocal re-entrancy guards, ContentShield protected-resource filtering,
 * and format-specifier-safe template translation.
 */
final class ResourceHooks {

    private static final String EXTRA_FORMAT_FALLBACK = "ag_zh_fmt_fallback";

    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private ResourceHooks() {
    }

    static void install(final HookRuntime runtime, XC_LoadPackage.LoadPackageParam lpparam) {
        // 1. Resources.getText(int)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getText",
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof CharSequence)) {
                            return;
                        }
                        CharSequence cs = (CharSequence) result;
                        if (cs.length() == 0) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            Resources res = (Resources) param.thisObject;
                            int id = (Integer) param.args[0];
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            CharSequence translated = translateResourceCharSequence(runtime, cs, "RES");
                            if (translated != null) {
                                param.setResult(translated);
                            }
                        } catch (Throwable ignored) {
                            // Never disrupt resource loading.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 2. Resources.getString(int)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getString",
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof String)) {
                            return;
                        }
                        String raw = (String) result;
                        if (raw.isEmpty() || !ContentShield.hasLatinLetters(raw)) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            Resources res = (Resources) param.thisObject;
                            int id = (Integer) param.args[0];
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            String translated = translateResourceString(runtime, raw, "RES");
                            if (translated != null && !translated.equals(raw)) {
                                param.setResult(translated);
                            }
                        } catch (Throwable ignored) {
                            // Never disrupt resource loading.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 3. Resources.getString(int, Object...)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getString",
                int.class,
                Object[].class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Resources res = (Resources) param.thisObject;
                        int id = (Integer) param.args[0];
                        Object[] formatArgs = (Object[]) param.args[1];

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            String rawTemplate = res.getString(id);
                            if (rawTemplate != null && ContentShield.hasLatinLetters(rawTemplate)) {
                                String translatedTemplate =
                                        runtime.translateFormatTemplate(rawTemplate, "RES_FMT");
                                if (translatedTemplate != null
                                        && !translatedTemplate.equals(rawTemplate)) {
                                    try {
                                        String formatted = String.format(
                                                getLocale(res), translatedTemplate, formatArgs);
                                        param.setResult(formatted);
                                        return;
                                    } catch (IllegalFormatException ignored) {
                                        // Fall back to post-format translation.
                                    }
                                }
                            }
                            param.setObjectExtra(EXTRA_FORMAT_FALLBACK, Boolean.TRUE);
                        } catch (Throwable ignored) {
                            // Let original method handle missing resources or exceptions.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!Boolean.TRUE.equals(param.getObjectExtra(EXTRA_FORMAT_FALLBACK))) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof String)) {
                            return;
                        }
                        String formatted = (String) result;
                        if (formatted.isEmpty() || !ContentShield.hasLatinLetters(formatted)) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            String translated = runtime.translateSmart(formatted, "RES_FMT");
                            if (translated != null && !translated.equals(formatted)) {
                                param.setResult(translated);
                            }
                        } catch (Throwable ignored) {
                            // Keep original formatted string.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 4. Resources.getQuantityText(int, int)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getQuantityText",
                int.class,
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof CharSequence)) {
                            return;
                        }
                        CharSequence cs = (CharSequence) result;
                        if (cs.length() == 0) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            Resources res = (Resources) param.thisObject;
                            int id = (Integer) param.args[0];
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            CharSequence translated =
                                    translateResourceCharSequence(runtime, cs, "RES_PLURAL");
                            if (translated != null) {
                                param.setResult(translated);
                            }
                        } catch (Throwable ignored) {
                            // Keep original quantity text.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 5. Resources.getQuantityString(int, int, Object...)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getQuantityString",
                int.class,
                int.class,
                Object[].class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Resources res = (Resources) param.thisObject;
                        int id = (Integer) param.args[0];
                        int quantity = (Integer) param.args[1];
                        Object[] formatArgs = (Object[]) param.args[2];

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            CharSequence rawCs = res.getQuantityText(id, quantity);
                            String rawTemplate = rawCs != null ? rawCs.toString() : null;
                            if (rawTemplate != null && ContentShield.hasLatinLetters(rawTemplate)) {
                                String translatedTemplate =
                                        runtime.translateFormatTemplate(rawTemplate, "RES_PLURAL");
                                if (translatedTemplate != null
                                        && !translatedTemplate.equals(rawTemplate)) {
                                    try {
                                        String formatted = String.format(
                                                getLocale(res), translatedTemplate, formatArgs);
                                        param.setResult(formatted);
                                        return;
                                    } catch (IllegalFormatException ignored) {
                                        // Fall back to post-format translation.
                                    }
                                }
                            }
                            param.setObjectExtra(EXTRA_FORMAT_FALLBACK, Boolean.TRUE);
                        } catch (Throwable ignored) {
                            // Let original method execute normally.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }

                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!Boolean.TRUE.equals(param.getObjectExtra(EXTRA_FORMAT_FALLBACK))) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof String)) {
                            return;
                        }
                        String formatted = (String) result;
                        if (formatted.isEmpty() || !ContentShield.hasLatinLetters(formatted)) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            String translated = runtime.translateSmart(formatted, "RES_PLURAL");
                            if (translated != null && !translated.equals(formatted)) {
                                param.setResult(translated);
                            }
                        } catch (Throwable ignored) {
                            // Keep original formatted string.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 6. Resources.getTextArray(int)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getTextArray",
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof CharSequence[])) {
                            return;
                        }
                        CharSequence[] array = (CharSequence[]) result;
                        if (array.length == 0) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            Resources res = (Resources) param.thisObject;
                            int id = (Integer) param.args[0];
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            for (int i = 0; i < array.length; i++) {
                                CharSequence item = array[i];
                                if (item == null || item.length() == 0) {
                                    continue;
                                }
                                CharSequence translated =
                                        translateResourceCharSequence(runtime, item, "RES_ARR");
                                if (translated != null) {
                                    array[i] = translated;
                                }
                            }
                        } catch (Throwable ignored) {
                            // Keep partially or originally loaded array.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 7. Resources.getStringArray(int)
        XposedHelpers.findAndHookMethod(
                Resources.class,
                "getStringArray",
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        if (param.hasThrowable() || Boolean.TRUE.equals(IN_HOOK.get())) {
                            return;
                        }
                        if (!runtime.isResourceHookEnabled()) {
                            return;
                        }
                        Object result = param.getResult();
                        if (!(result instanceof String[])) {
                            return;
                        }
                        String[] array = (String[]) result;
                        if (array.length == 0) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            Resources res = (Resources) param.thisObject;
                            int id = (Integer) param.args[0];
                            if (isProtectedResource(res, id)) {
                                return;
                            }
                            for (int i = 0; i < array.length; i++) {
                                String item = array[i];
                                if (item == null || item.isEmpty()
                                        || !ContentShield.hasLatinLetters(item)) {
                                    continue;
                                }
                                String translated = translateResourceString(runtime, item, "RES_ARR");
                                if (translated != null && !translated.equals(item)) {
                                    array[i] = translated;
                                }
                            }
                        } catch (Throwable ignored) {
                            // Keep original array on failure.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });
    }

    private static boolean isProtectedResource(Resources res, int id) {
        if (res == null || id == 0) {
            return true;
        }
        try {
            String entryName = res.getResourceEntryName(id);
            return entryName != null && ContentShield.isProtectedResourceName(entryName);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String translateResourceString(HookRuntime runtime, String raw, String layer) {
        if (hasFormatSpecifier(raw)) {
            return runtime.translateFormatTemplate(raw, layer);
        }
        return runtime.translateSmart(raw, layer);
    }

    private static CharSequence translateResourceCharSequence(
            HookRuntime runtime, CharSequence cs, String layer) {
        if (cs instanceof Spanned) {
            // Let span-safe helper preserve full-range spans or skip partial inline spans.
            if (!hasFormatSpecifier(cs.toString())) {
                return HookRuntime.translateCharSequence(runtime, cs, layer);
            }
            return null;
        }
        String raw = cs.toString();
        if (raw.isEmpty() || !ContentShield.hasLatinLetters(raw)) {
            return null;
        }
        String translated = translateResourceString(runtime, raw, layer);
        if (translated == null || translated.equals(raw)) {
            return null;
        }
        return translated;
    }

    private static boolean hasFormatSpecifier(String s) {
        int idx = s.indexOf('%');
        if (idx < 0) {
            return false;
        }
        int len = s.length();
        while (idx >= 0 && idx + 1 < len) {
            char next = s.charAt(idx + 1);
            if (next == '%') {
                idx = s.indexOf('%', idx + 2);
                continue;
            }
            int p = idx + 1;
            // Optional argument index: e.g. 1$
            int digitsStart = p;
            while (p < len && s.charAt(p) >= '0' && s.charAt(p) <= '9') {
                p++;
            }
            if (p > digitsStart && p < len && s.charAt(p) == '$') {
                p++;
            } else {
                p = digitsStart;
            }
            // Optional flags, width, precision
            while (p < len) {
                char c = s.charAt(p);
                if (c == '-' || c == '#' || c == '+' || c == ' ' || c == '0'
                        || c == ',' || c == '(' || c == '.' || (c >= '0' && c <= '9')) {
                    p++;
                } else {
                    break;
                }
            }
            if (p < len) {
                char conv = s.charAt(p);
                if (conv == 's' || conv == 'S' || conv == 'd' || conv == 'f'
                        || conv == 'c' || conv == 'C' || conv == 'x' || conv == 'X'
                        || conv == 'o' || conv == 'g' || conv == 'G' || conv == 'e'
                        || conv == 'E' || conv == 'b' || conv == 'B' || conv == 'h'
                        || conv == 'H') {
                    return true;
                }
            }
            idx = s.indexOf('%', idx + 1);
        }
        return false;
    }

    private static Locale getLocale(Resources res) {
        try {
            Configuration cfg = res.getConfiguration();
            if (cfg != null) {
                LocaleList locales = cfg.getLocales();
                if (locales != null && !locales.isEmpty()) {
                    return locales.get(0);
                }
            }
        } catch (Throwable ignored) {
            // Fall through to default locale.
        }
        return Locale.getDefault();
    }
}
