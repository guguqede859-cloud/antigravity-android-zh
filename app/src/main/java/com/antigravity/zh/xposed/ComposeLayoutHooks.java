package com.antigravity.zh.xposed;

import android.text.BoringLayout;
import android.text.StaticLayout;
import android.text.TextPaint;

import com.antigravity.zh.engine.ContentShield;

import java.util.List;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * R8-proof Jetpack Compose text localization via unobfuscated AOSP text layout APIs:
 *   - android.text.StaticLayout$Builder.obtain(CharSequence, int, int, TextPaint, int)
 *   - android.text.BoringLayout.make(...) (all overloads)
 *   - Optional best-effort androidx.compose.ui.text.AnnotatedString constructors (plain text only)
 *
 * Enforces strict bounds validation, monospace paint skipping, Editable skipping, and
 * full-range span verification so code blocks, rich inline links, and input cursors never crash.
 */
final class ComposeLayoutHooks {

    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private ComposeLayoutHooks() {
    }

    static void install(final HookRuntime runtime, XC_LoadPackage.LoadPackageParam lpparam) {
        // 1. StaticLayout.Builder.obtain(CharSequence source, int start, int end, TextPaint paint, int width)
        XposedHelpers.findAndHookMethod(
                StaticLayout.Builder.class,
                "obtain",
                CharSequence.class,
                int.class,
                int.class,
                TextPaint.class,
                int.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get())
                                || !runtime.isComposeLayoutHookEnabled()) {
                            return;
                        }
                        Object arg0 = param.args[0];
                        if (!(arg0 instanceof CharSequence)) {
                            return;
                        }
                        CharSequence source = (CharSequence) arg0;
                        int start = (Integer) param.args[1];
                        int end = (Integer) param.args[2];
                        if (start < 0 || end <= start || end > source.length()) {
                            return;
                        }
                        TextPaint paint = (param.args[3] instanceof TextPaint)
                                ? (TextPaint) param.args[3]
                                : null;
                        if (paint != null && HookRuntime.isMonospace(paint.getTypeface())) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            CharSequence replacement = HookRuntime.translateCharSequenceRange(
                                    runtime, source, start, end, "COMPOSE_SL", false);
                            if (replacement != null) {
                                // Update source, start, and end atomically to stay in bounds.
                                param.args[0] = replacement;
                                param.args[1] = 0;
                                param.args[2] = replacement.length();
                            }
                        } catch (Throwable ignored) {
                            // Leave original layout arguments untouched.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 2. BoringLayout.make (all API overloads share args[0]=CharSequence, args[1]=TextPaint)
        XposedBridge.hookAllMethods(
                BoringLayout.class,
                "make",
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get())
                                || !runtime.isComposeLayoutHookEnabled()) {
                            return;
                        }
                        if (param.args == null || param.args.length < 2) {
                            return;
                        }
                        Object arg0 = param.args[0];
                        if (!(arg0 instanceof CharSequence)) {
                            return;
                        }
                        CharSequence source = (CharSequence) arg0;
                        if (source.length() == 0) {
                            return;
                        }
                        TextPaint paint = (param.args[1] instanceof TextPaint)
                                ? (TextPaint) param.args[1]
                                : null;
                        if (paint != null && HookRuntime.isMonospace(paint.getTypeface())) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            // BoringLayout is single-line only: disallow multiline replacements.
                            CharSequence replacement = HookRuntime.translateCharSequenceRange(
                                    runtime, source, 0, source.length(), "COMPOSE_BL", true);
                            if (replacement != null) {
                                param.args[0] = replacement;
                            }
                        } catch (Throwable ignored) {
                            // Leave original BoringLayout arguments untouched.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 3. Optional best-effort hook on unobfuscated Compose AnnotatedString constructors
        try {
            Class<?> annotatedStringClass = XposedHelpers.findClassIfExists(
                    "androidx.compose.ui.text.AnnotatedString", lpparam.classLoader);
            if (annotatedStringClass != null) {
                XposedBridge.hookAllConstructors(
                        annotatedStringClass,
                        new XC_MethodHook() {
                            @Override
                            protected void beforeHookedMethod(MethodHookParam param) {
                                if (Boolean.TRUE.equals(IN_HOOK.get())
                                        || !runtime.isComposeLayoutHookEnabled()) {
                                    return;
                                }
                                if (param.args == null || param.args.length == 0
                                        || !(param.args[0] instanceof String)) {
                                    return;
                                }
                                // Only translate AnnotatedString when no range annotations/styles
                                // exist; otherwise mutating text length can break range offsets.
                                for (int i = 1; i < param.args.length; i++) {
                                    Object extra = param.args[i];
                                    if (extra instanceof List && !((List<?>) extra).isEmpty()) {
                                        return;
                                    }
                                }
                                String raw = (String) param.args[0];
                                if (raw.isEmpty() || !ContentShield.hasLatinLetters(raw)) {
                                    return;
                                }

                                IN_HOOK.set(Boolean.TRUE);
                                try {
                                    String translated = runtime.translateSmart(raw, "COMPOSE_AS");
                                    if (translated != null && !translated.equals(raw)) {
                                        param.args[0] = translated;
                                    }
                                } catch (Throwable ignored) {
                                    // Keep original string.
                                } finally {
                                    IN_HOOK.set(Boolean.FALSE);
                                }
                            }
                        });
            }
        } catch (Throwable ignored) {
            // Expected when R8 obfuscates or strips AnnotatedString.
        }
    }
}
