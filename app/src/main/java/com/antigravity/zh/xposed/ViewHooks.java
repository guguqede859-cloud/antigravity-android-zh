package com.antigravity.zh.xposed;

import android.graphics.drawable.Drawable;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toolbar;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Hooks classic Android View widgets (TextView and Toolbar).
 * Strictly protects EditText user input in setText (while still translating setHint
 * and setError) and skips monospace TextViews used for code/terminal output.
 */
final class ViewHooks {

    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private ViewHooks() {
    }

    static void install(final HookRuntime runtime, XC_LoadPackage.LoadPackageParam lpparam) {
        // 1. TextView.setText(CharSequence, TextView.BufferType)
        XposedHelpers.findAndHookMethod(
                TextView.class,
                "setText",
                CharSequence.class,
                TextView.BufferType.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isViewHookEnabled()) {
                            return;
                        }
                        if (!(param.thisObject instanceof TextView)) {
                            return;
                        }
                        // CRITICAL: never rewrite user-editable text inside EditText subclasses.
                        if (param.thisObject instanceof EditText) {
                            return;
                        }
                        TextView tv = (TextView) param.thisObject;
                        // CRITICAL: never translate monospace code / terminal / log TextViews.
                        if (HookRuntime.isMonospace(tv.getTypeface())) {
                            return;
                        }
                        Object arg0 = param.args[0];
                        if (!(arg0 instanceof CharSequence)) {
                            return;
                        }

                        IN_HOOK.set(Boolean.TRUE);
                        try {
                            CharSequence translated = HookRuntime.translateCharSequence(
                                    runtime, (CharSequence) arg0, "VIEW");
                            if (translated != null) {
                                param.args[0] = translated;
                            }
                        } catch (Throwable ignored) {
                            // Leave original text untouched.
                        } finally {
                            IN_HOOK.set(Boolean.FALSE);
                        }
                    }
                });

        // 2. TextView.setHint(CharSequence) — intentionally allows EditText hints!
        XposedHelpers.findAndHookMethod(
                TextView.class,
                "setHint",
                CharSequence.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isViewHookEnabled()) {
                            return;
                        }
                        if (param.thisObject instanceof TextView) {
                            TextView tv = (TextView) param.thisObject;
                            if (HookRuntime.isMonospace(tv.getTypeface())) {
                                return;
                            }
                        }
                        translateFirstArg(runtime, param, "VIEW_HINT");
                    }
                });

        // 3. TextView.setError(CharSequence)
        XposedHelpers.findAndHookMethod(
                TextView.class,
                "setError",
                CharSequence.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isViewHookEnabled()) {
                            return;
                        }
                        translateFirstArg(runtime, param, "VIEW_ERR");
                    }
                });

        // 4. TextView.setError(CharSequence, Drawable)
        XposedHelpers.findAndHookMethod(
                TextView.class,
                "setError",
                CharSequence.class,
                Drawable.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isViewHookEnabled()) {
                            return;
                        }
                        translateFirstArg(runtime, param, "VIEW_ERR");
                    }
                });

        // 5. android.widget.Toolbar.setTitle / setSubtitle
        hookToolbarClass(runtime, Toolbar.class);

        // Best-effort hook for androidx.appcompat.widget.Toolbar if present and unobfuscated.
        try {
            Class<?> appCompatToolbar = XposedHelpers.findClassIfExists(
                    "androidx.appcompat.widget.Toolbar", lpparam.classLoader);
            if (appCompatToolbar != null) {
                hookToolbarClass(runtime, appCompatToolbar);
            }
        } catch (Throwable ignored) {
            // Optional hook.
        }
    }

    private static void hookToolbarClass(final HookRuntime runtime, Class<?> toolbarClass) {
        XC_MethodHook titleHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isViewHookEnabled()) {
                    return;
                }
                translateFirstArg(runtime, param, "TOOLBAR");
            }
        };

        try {
            XposedHelpers.findAndHookMethod(toolbarClass, "setTitle", CharSequence.class, titleHook);
        } catch (Throwable ignored) {
            // Ignore if signature absent on subclass.
        }
        try {
            XposedHelpers.findAndHookMethod(toolbarClass, "setSubtitle", CharSequence.class, titleHook);
        } catch (Throwable ignored) {
            // Ignore if signature absent on subclass.
        }
    }

    private static void translateFirstArg(
            HookRuntime runtime, XC_MethodHook.MethodHookParam param, String layer) {
        if (param.args == null || param.args.length == 0) {
            return;
        }
        Object arg0 = param.args[0];
        if (!(arg0 instanceof CharSequence)) {
            return;
        }
        IN_HOOK.set(Boolean.TRUE);
        try {
            CharSequence translated =
                    HookRuntime.translateCharSequence(runtime, (CharSequence) arg0, layer);
            if (translated != null) {
                param.args[0] = translated;
            }
        } catch (Throwable ignored) {
            // Keep original argument.
        } finally {
            IN_HOOK.set(Boolean.FALSE);
        }
    }
}
