package com.antigravity.zh.xposed;

import android.app.Notification;
import android.app.PendingIntent;
import android.graphics.drawable.Icon;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Hooks android.app.Notification.Builder and Notification.Action.Builder
 * so notification titles, bodies, subtexts, and action labels (Approve/Deny/Allow)
 * are translated cleanly before posting.
 */
final class NotificationHooks {

    private static final ThreadLocal<Boolean> IN_HOOK = new ThreadLocal<Boolean>() {
        @Override
        protected Boolean initialValue() {
            return Boolean.FALSE;
        }
    };

    private NotificationHooks() {
    }

    static void install(final HookRuntime runtime, XC_LoadPackage.LoadPackageParam lpparam) {
        // 1. Notification.Builder.setContentTitle(CharSequence)
        XposedHelpers.findAndHookMethod(
                Notification.Builder.class,
                "setContentTitle",
                CharSequence.class,
                createCharSequenceArgHook(runtime, 0, "NOTIF_TITLE"));

        // 2. Notification.Builder.setContentText(CharSequence)
        XposedHelpers.findAndHookMethod(
                Notification.Builder.class,
                "setContentText",
                CharSequence.class,
                createCharSequenceArgHook(runtime, 0, "NOTIF_TEXT"));

        // 3. Notification.Builder.setSubText(CharSequence)
        XposedHelpers.findAndHookMethod(
                Notification.Builder.class,
                "setSubText",
                CharSequence.class,
                createCharSequenceArgHook(runtime, 0, "NOTIF_SUB"));

        // 4. Notification.Builder.addAction(int, CharSequence, PendingIntent)
        XposedHelpers.findAndHookMethod(
                Notification.Builder.class,
                "addAction",
                int.class,
                CharSequence.class,
                PendingIntent.class,
                createCharSequenceArgHook(runtime, 1, "NOTIF_ACT"));

        // 5. Notification.Action.Builder(Icon, CharSequence, PendingIntent)
        XposedHelpers.findAndHookConstructor(
                Notification.Action.Builder.class,
                Icon.class,
                CharSequence.class,
                PendingIntent.class,
                createCharSequenceArgHook(runtime, 1, "NOTIF_ACT"));

        // 6. Notification.Action.Builder(int, CharSequence, PendingIntent)
        XposedHelpers.findAndHookConstructor(
                Notification.Action.Builder.class,
                int.class,
                CharSequence.class,
                PendingIntent.class,
                createCharSequenceArgHook(runtime, 1, "NOTIF_ACT"));

        // 7. Best-effort BigTextStyle.bigText(CharSequence) for expanded notification bodies
        try {
            XposedHelpers.findAndHookMethod(
                    Notification.BigTextStyle.class,
                    "bigText",
                    CharSequence.class,
                    createCharSequenceArgHook(runtime, 0, "NOTIF_BIG"));
        } catch (Throwable ignored) {
            // Optional enhancement.
        }
    }

    private static XC_MethodHook createCharSequenceArgHook(
            final HookRuntime runtime, final int argIndex, final String layer) {
        return new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                if (Boolean.TRUE.equals(IN_HOOK.get()) || !runtime.isNotificationHookEnabled()) {
                    return;
                }
                if (param.args == null || param.args.length <= argIndex) {
                    return;
                }
                Object arg = param.args[argIndex];
                if (!(arg instanceof CharSequence)) {
                    return;
                }

                IN_HOOK.set(Boolean.TRUE);
                try {
                    CharSequence translated =
                            HookRuntime.translateCharSequence(runtime, (CharSequence) arg, layer);
                    if (translated != null) {
                        param.args[argIndex] = translated;
                    }
                } catch (Throwable ignored) {
                    // Keep original notification text.
                } finally {
                    IN_HOOK.set(Boolean.FALSE);
                }
            }
        };
    }
}
