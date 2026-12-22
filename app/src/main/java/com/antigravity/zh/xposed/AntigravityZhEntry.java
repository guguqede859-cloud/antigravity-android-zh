package com.antigravity.zh.xposed;

import com.antigravity.zh.common.ModuleConstants;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodReplacement;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * LSPosed / Xposed entry point for Antigravity Android ZH localization.
 * Registered via assets/xposed_init.
 */
public final class AntigravityZhEntry implements IXposedHookZygoteInit, IXposedHookLoadPackage {

    static volatile String modulePath;
    private static volatile boolean targetHooksInstalled = false;

    @Override
    public void initZygote(StartupParam startupParam) {
        if (startupParam != null) {
            modulePath = startupParam.modulePath;
        }
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null) {
            return;
        }

        if (ModuleConstants.MODULE_PACKAGE.equals(lpparam.packageName)) {
            hookSelfStatus(lpparam);
            return;
        }

        if (!ModuleConstants.TARGET_PACKAGE.equals(lpparam.packageName)) {
            return;
        }

        synchronized (AntigravityZhEntry.class) {
            if (targetHooksInstalled) {
                return;
            }
            targetHooksInstalled = true;
        }

        HookRuntime runtime;
        try {
            runtime = HookRuntime.initialize(modulePath, lpparam);
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] HookRuntime initialization failed: " + t);
            XposedBridge.log(t);
            return;
        }

        if (runtime == null) {
            XposedBridge.log("[AG-ZH] HookRuntime unavailable (modulePath=" + modulePath + "); aborting hooks.");
            return;
        }

        int installedCount = 0;

        try {
            ResourceHooks.install(runtime, lpparam);
            installedCount++;
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] ResourceHooks install failed: " + t);
            XposedBridge.log(t);
        }

        try {
            ViewHooks.install(runtime, lpparam);
            installedCount++;
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] ViewHooks install failed: " + t);
            XposedBridge.log(t);
        }

        try {
            ComposeLayoutHooks.install(runtime, lpparam);
            installedCount++;
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] ComposeLayoutHooks install failed: " + t);
            XposedBridge.log(t);
        }

        try {
            NotificationHooks.install(runtime, lpparam);
            installedCount++;
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] NotificationHooks install failed: " + t);
            XposedBridge.log(t);
        }

        try {
            WebViewHooks.install(runtime, lpparam);
            installedCount++;
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] WebViewHooks install failed: " + t);
            XposedBridge.log(t);
        }

        XposedBridge.log("[AG-ZH] Active in " + lpparam.processName
                + " (" + installedCount + "/5 hook modules installed, dict="
                + runtime.getEngine().getDictionaryData().getTotalExactCount()
                + " exact, "
                + runtime.getEngine().getDictionaryData().getDynamicRuleCount()
                + " dynamic rules)");
    }

    private static void hookSelfStatus(XC_LoadPackage.LoadPackageParam lpparam) {
        try {
            Class<?> statusClass = XposedHelpers.findClass(
                    "com.antigravity.zh.common.ModuleStatus", lpparam.classLoader);
            XposedHelpers.findAndHookMethod(
                    statusClass,
                    "isLSPosedActive",
                    XC_MethodReplacement.returnConstant(Boolean.TRUE));
            XposedHelpers.findAndHookMethod(
                    statusClass,
                    "getXposedApiVersion",
                    XC_MethodReplacement.returnConstant(Integer.valueOf(XposedBridge.getXposedVersion())));
        } catch (Throwable t) {
            XposedBridge.log("[AG-ZH] Failed to hook ModuleStatus in self package: " + t);
            XposedBridge.log(t);
        }
    }
}
