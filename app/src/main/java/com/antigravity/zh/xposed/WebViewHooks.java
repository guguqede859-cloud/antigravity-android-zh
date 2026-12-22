package com.antigravity.zh.xposed;

import android.net.Uri;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Opt-in WebView localization hook (disabled by default: config.hookWebView == false).
 * Enforces a strict HTTPS host allowlist (https://antigravity.google and
 * https://antigravity.google.com ONLY) so localhost, 127.0.0.1, file:, data:, blob:,
 * about:, and arbitrary user web/HTML/SVG previews are never touched.
 */
final class WebViewHooks {

    private static final String HOST_PRIMARY = "antigravity.google";
    private static final String HOST_ALT = "antigravity.google.com";

    private static final Set<Class<?>> HOOKED_CLIENT_CLASSES =
            Collections.newSetFromMap(new ConcurrentHashMap<Class<?>, Boolean>());

    private WebViewHooks() {
    }

    static void install(final HookRuntime runtime, XC_LoadPackage.LoadPackageParam lpparam) {
        final XC_MethodHook pageFinishedHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                if (!runtime.isWebViewHookEnabled()) {
                    return;
                }
                if (param.args == null || param.args.length < 2) {
                    return;
                }
                if (!(param.args[0] instanceof WebView) || !(param.args[1] instanceof String)) {
                    return;
                }
                injectIfAllowed(runtime, (WebView) param.args[0], (String) param.args[1]);
            }
        };

        // 1. Hook base WebViewClient.onPageFinished(WebView, String)
        HOOKED_CLIENT_CLASSES.add(WebViewClient.class);
        XposedHelpers.findAndHookMethod(
                WebViewClient.class,
                "onPageFinished",
                WebView.class,
                String.class,
                pageFinishedHook);

        // 2. Hook WebView.setWebViewClient(WebViewClient) to safely hook subclass overrides
        XposedHelpers.findAndHookMethod(
                WebView.class,
                "setWebViewClient",
                WebViewClient.class,
                new XC_MethodHook() {
                    @Override
                    protected void beforeHookedMethod(MethodHookParam param) {
                        if (param.args == null || param.args.length == 0
                                || !(param.args[0] instanceof WebViewClient)) {
                            return;
                        }
                        Class<?> clientClass = param.args[0].getClass();
                        hookClientSubclassIfNeeded(clientClass, pageFinishedHook);
                    }
                });
    }

    private static void hookClientSubclassIfNeeded(
            Class<?> clientClass, XC_MethodHook pageFinishedHook) {
        if (clientClass == null || clientClass == WebViewClient.class) {
            return;
        }
        // Walk up to WebViewClient and hook the first subclass that declares onPageFinished.
        Class<?> cur = clientClass;
        while (cur != null && cur != WebViewClient.class && WebViewClient.class.isAssignableFrom(cur)) {
            if (!HOOKED_CLIENT_CLASSES.add(cur)) {
                return;
            }
            try {
                Method declared = cur.getDeclaredMethod("onPageFinished", WebView.class, String.class);
                XposedBridge.hookMethod(declared, pageFinishedHook);
                return;
            } catch (NoSuchMethodException ignored) {
                cur = cur.getSuperclass();
            } catch (Throwable ignored) {
                return;
            }
        }
    }

    /**
     * Strict HTTPS host allowlist check.
     * ONLY allows https://antigravity.google and https://antigravity.google.com.
     */
    static boolean isAllowedUrl(String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        try {
            Uri uri = Uri.parse(url);
            if (uri == null) {
                return false;
            }
            String scheme = uri.getScheme();
            if (scheme == null || !"https".equalsIgnoreCase(scheme)) {
                return false;
            }
            String host = uri.getHost();
            if (host == null || host.isEmpty()) {
                return false;
            }
            String normalizedHost = host.toLowerCase(Locale.ROOT);
            return HOST_PRIMARY.equals(normalizedHost) || HOST_ALT.equals(normalizedHost);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void injectIfAllowed(final HookRuntime runtime, final WebView webView, String url) {
        if (webView == null || !isAllowedUrl(url)) {
            return;
        }
        String script = runtime.getWebViewScript();
        if (script == null || script.isEmpty()) {
            return;
        }
        String windowsJson = runtime.getWindowsDictJson();
        String mobileJson = runtime.getMobileDictJson();
        String customJson = runtime.getCustomRulesJson();

        final String payload = "(function(){"
                + "if(!window.__AG_ZH_INSTALL__){" + script + "}"
                + "if(typeof window.__AG_ZH_INSTALL__==='function'){"
                + "window.__AG_ZH_INSTALL__(" + windowsJson + "," + mobileJson + "," + customJson + ");"
                + "}"
                + "})();";

        try {
            webView.post(new Runnable() {
                @Override
                public void run() {
                    try {
                        // Double-check current WebView URL on UI thread before evaluating.
                        String currentUrl = webView.getUrl();
                        if (isAllowedUrl(currentUrl) && runtime.isWebViewHookEnabled()) {
                            webView.evaluateJavascript(payload, null);
                        }
                    } catch (Throwable ignored) {
                        // Ignore destroyed WebView.
                    }
                }
            });
        } catch (Throwable ignored) {
            // Never disrupt page load.
        }
    }
}
