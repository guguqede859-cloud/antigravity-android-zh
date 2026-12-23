package com.antigravity.zh.overlay;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import com.antigravity.zh.common.CaptureStore;
import com.antigravity.zh.common.ModuleConstants;
import com.antigravity.zh.common.PrefsHelper;
import com.antigravity.zh.engine.ContentShield;
import com.antigravity.zh.engine.TranslationConfig;
import com.antigravity.zh.engine.TranslationEngine;
import com.antigravity.zh.ui.EngineHolder;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;

/**
 * Non-root AccessibilityService fallback mode that localizes visible UI labels in
 * com.google.android.apps.antigravity via a non-touchable TYPE_ACCESSIBILITY_OVERLAY window.
 */
public final class AntigravityAccessibilityService extends AccessibilityService {

    private static final long SCROLL_SETTLE_DELAY_MS = 140L;
    private static final long CONTENT_SCAN_DEBOUNCE_MS = 60L;
    private static final int MAX_TRAVERSAL_DEPTH = 32;
    private static final int MAX_OVERLAY_ITEMS = 160;
    private static final int MIN_NODE_WIDTH_PX = 16;
    private static final int MIN_NODE_HEIGHT_PX = 12;
    private static final int MAX_SESSION_CAPTURED = 500;
    private static final int MAX_CAPTURE_LEN = 160;

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final Set<String> sessionCaptured = new LinkedHashSet<>();

    private WindowManager windowManager;
    private OverlayView overlayView;
    private boolean overlayAttached = false;
    private boolean configReceiverRegistered = false;

    private volatile TranslationConfig config;
    private boolean isTargetForeground = false;
    private boolean isScrolling = false;

    private ExecutorService captureExecutor;

    private final Runnable scanRunnable = new Runnable() {
        @Override
        public void run() {
            if (!isScrolling) {
                scanActiveWindow();
            }
        }
    };

    private final Runnable scrollSettleRunnable = new Runnable() {
        @Override
        public void run() {
            isScrolling = false;
            scanActiveWindow();
        }
    };

    private final BroadcastReceiver configReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            reloadConfig();
            if (!isOverlayEnabled()) {
                clearOverlayNow();
            } else {
                scheduleContentScan(0L);
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        windowManager = (WindowManager) getSystemService(WINDOW_SERVICE);
        captureExecutor = Executors.newSingleThreadExecutor(new ThreadFactory() {
            @Override
            public Thread newThread(Runnable r) {
                Thread t = new Thread(r, "ag-zh-a11y-capture");
                t.setDaemon(true);
                t.setPriority(Thread.MIN_PRIORITY);
                return t;
            }
        });

        reloadConfig();
        registerConfigReceiver();

        if (isOverlayEnabled()) {
            ensureOverlayAttached();
            scheduleContentScan(CONTENT_SCAN_DEBOUNCE_MS);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null) {
            return;
        }
        if (!isOverlayEnabled()) {
            clearOverlayNow();
            return;
        }

        int eventType = event.getEventType();
        CharSequence pkgCs = event.getPackageName();
        String pkg = pkgCs != null ? pkgCs.toString() : null;

        if (eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            if (pkg != null && !ModuleConstants.TARGET_PACKAGE.equals(pkg)) {
                isTargetForeground = false;
                isScrolling = false;
                cancelPendingScans();
                clearOverlayNow();
                return;
            }
            if (ModuleConstants.TARGET_PACKAGE.equals(pkg)) {
                isTargetForeground = true;
                isScrolling = false;
                ensureOverlayAttached();
                scheduleContentScan(CONTENT_SCAN_DEBOUNCE_MS);
            }
            return;
        }

        if (eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            if (pkg != null && !ModuleConstants.TARGET_PACKAGE.equals(pkg)) {
                isTargetForeground = false;
                clearOverlayNow();
                return;
            }
            // Clear immediately during scroll to eliminate smear, then re-scan once settled.
            isScrolling = true;
            mainHandler.removeCallbacks(scanRunnable);
            mainHandler.removeCallbacks(scrollSettleRunnable);
            clearOverlayNow();
            mainHandler.postDelayed(scrollSettleRunnable, SCROLL_SETTLE_DELAY_MS);
            return;
        }

        if (eventType == AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) {
            if (pkg != null && !ModuleConstants.TARGET_PACKAGE.equals(pkg)) {
                if (!isTargetForeground) {
                    return;
                }
                // Verify whether the active root actually left the target package.
                AccessibilityNodeInfo root = null;
                try {
                    root = getRootInActiveWindow();
                    if (root == null || !isTargetNode(root)) {
                        isTargetForeground = false;
                        cancelPendingScans();
                        clearOverlayNow();
                    }
                } finally {
                    safeRecycle(root);
                }
                return;
            }

            if (isScrolling) {
                mainHandler.removeCallbacks(scrollSettleRunnable);
                mainHandler.postDelayed(scrollSettleRunnable, SCROLL_SETTLE_DELAY_MS);
                return;
            }

            isTargetForeground = true;
            scheduleContentScan(CONTENT_SCAN_DEBOUNCE_MS);
        }
    }

    @Override
    public void onInterrupt() {
        cancelPendingScans();
        clearOverlayNow();
    }

    @Override
    public void onDestroy() {
        cancelPendingScans();
        unregisterConfigReceiver();
        detachOverlay();
        if (captureExecutor != null) {
            captureExecutor.shutdownNow();
            captureExecutor = null;
        }
        super.onDestroy();
    }

    private void reloadConfig() {
        try {
            EngineHolder.reloadConfig(this);
            config = PrefsHelper.loadConfig(PrefsHelper.getModulePrefs(this));
        } catch (Throwable ignored) {
            if (config == null) {
                config = TranslationConfig.defaults();
            }
        }
    }

    private boolean isOverlayEnabled() {
        TranslationConfig cfg = this.config;
        return cfg != null && cfg.enabled && cfg.overlayEnabled;
    }

    private void registerConfigReceiver() {
        if (configReceiverRegistered) {
            return;
        }
        IntentFilter filter = new IntentFilter(ModuleConstants.ACTION_CONFIG_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(configReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(configReceiver, filter);
            }
            configReceiverRegistered = true;
        } catch (Throwable ignored) {
            // Receiver registration failure should not crash the service.
        }
    }

    private void unregisterConfigReceiver() {
        if (!configReceiverRegistered) {
            return;
        }
        try {
            unregisterReceiver(configReceiver);
        } catch (Throwable ignored) {
            // Already unregistered.
        } finally {
            configReceiverRegistered = false;
        }
    }

    private void ensureOverlayAttached() {
        if (overlayAttached || windowManager == null) {
            return;
        }
        try {
            if (overlayView == null) {
                overlayView = new OverlayView(this);
            }
            WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                            | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT);
            lp.gravity = Gravity.TOP | Gravity.START;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            windowManager.addView(overlayView, lp);
            overlayAttached = true;
        } catch (Throwable ignored) {
            overlayAttached = false;
        }
    }

    private void detachOverlay() {
        if (!overlayAttached || windowManager == null || overlayView == null) {
            return;
        }
        try {
            windowManager.removeView(overlayView);
        } catch (Throwable ignored) {
            // Ignore window teardown errors.
        } finally {
            overlayAttached = false;
            overlayView = null;
        }
    }

    private void clearOverlayNow() {
        if (overlayView != null) {
            overlayView.clear();
        }
    }

    private void cancelPendingScans() {
        mainHandler.removeCallbacks(scanRunnable);
        mainHandler.removeCallbacks(scrollSettleRunnable);
    }

    private void scheduleContentScan(long delayMs) {
        mainHandler.removeCallbacks(scanRunnable);
        if (delayMs <= 0L) {
            mainHandler.post(scanRunnable);
        } else {
            mainHandler.postDelayed(scanRunnable, delayMs);
        }
    }

    private void scanActiveWindow() {
        TranslationConfig cfg = this.config;
        if (cfg == null || !cfg.enabled || !cfg.overlayEnabled) {
            clearOverlayNow();
            return;
        }

        AccessibilityNodeInfo root = null;
        try {
            root = findTargetRoot();
            if (root == null) {
                isTargetForeground = false;
                clearOverlayNow();
                return;
            }

            isTargetForeground = true;
            ensureOverlayAttached();
            if (overlayView == null) {
                return;
            }

            TranslationEngine engine = EngineHolder.get(this);
            CaptureStore captureStore = cfg.captureUntranslated
                    ? EngineHolder.getCaptureStore(this)
                    : null;
            boolean isDark = OverlayView.isDarkMode(this);

            DisplayMetrics dm = getResources().getDisplayMetrics();
            int screenW = dm.widthPixels;
            int screenH = dm.heightPixels;

            List<OverlayView.OverlayItem> collected = new ArrayList<>(32);
            traverseNode(
                    root, 0, engine, cfg, captureStore, isDark, screenW, screenH, collected);
            overlayView.setItems(collected);
        } catch (Throwable ignored) {
            // Never crash AccessibilityService on malformed accessibility trees.
        } finally {
            safeRecycle(root);
        }
    }

    private void traverseNode(
            AccessibilityNodeInfo node,
            int depth,
            TranslationEngine engine,
            TranslationConfig cfg,
            CaptureStore captureStore,
            boolean isDark,
            int screenW,
            int screenH,
            List<OverlayView.OverlayItem> outItems) {
        if (node == null || depth > MAX_TRAVERSAL_DEPTH || outItems.size() >= MAX_OVERLAY_ITEMS) {
            return;
        }
        if (!node.isVisibleToUser()) {
            return;
        }
        // Skip editable user input fields completely.
        if (node.isEditable()) {
            return;
        }
        // Skip WebView preview subtrees to avoid clobbering user previews / HTML content.
        CharSequence classNameCs = node.getClassName();
        if (classNameCs != null && classNameCs.toString().contains("WebView")) {
            return;
        }

        // Post-order traversal: process children first so tighter leaf labels win over
        // container wrappers that expose concatenated or duplicate accessibility text.
        int childCount = node.getChildCount();
        for (int i = 0; i < childCount && outItems.size() < MAX_OVERLAY_ITEMS; i++) {
            AccessibilityNodeInfo child = null;
            try {
                child = node.getChild(i);
                if (child != null) {
                    traverseNode(
                            child, depth + 1, engine, cfg, captureStore,
                            isDark, screenW, screenH, outItems);
                }
            } catch (Throwable ignored) {
                // Skip inaccessible child node.
            } finally {
                safeRecycle(child);
            }
        }

        if (outItems.size() >= MAX_OVERLAY_ITEMS) {
            return;
        }

        CharSequence candidate = node.getText();
        if (candidate == null || candidate.length() == 0) {
            if (node.isClickable()) {
                candidate = node.getContentDescription();
            }
        }
        if (candidate == null || candidate.length() == 0) {
            return;
        }

        String raw = candidate.toString().trim();
        if (raw.isEmpty() || raw.length() > 800 || !ContentShield.hasLatinLetters(raw)) {
            return;
        }

        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        if (bounds.isEmpty()
                || bounds.width() < MIN_NODE_WIDTH_PX
                || bounds.height() < MIN_NODE_HEIGHT_PX) {
            return;
        }
        if (bounds.right <= 0 || bounds.bottom <= 0
                || bounds.left >= screenW || bounds.top >= screenH) {
            return;
        }

        if (overlapsExisting(bounds, outItems)) {
            return;
        }

        String translated = engine.translateMultiline(raw, "A11Y");
        if (translated != null && !translated.equals(raw)) {
            outItems.add(new OverlayView.OverlayItem(
                    bounds, translated, isDark, cfg.overlayStyle, cfg.overlayOpacity));
        } else if (captureStore != null
                && raw.length() >= 2
                && raw.length() <= MAX_CAPTURE_LEN
                && !ContentShield.looksLikeCodeOrPath(raw)) {
            recordUntranslatedAsync(captureStore, raw);
        }
    }

    private void recordUntranslatedAsync(final CaptureStore store, String raw) {
        final String cleaned = raw.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ').trim();
        if (cleaned.isEmpty()) {
            return;
        }
        synchronized (sessionCaptured) {
            if (sessionCaptured.size() >= MAX_SESSION_CAPTURED || !sessionCaptured.add(cleaned)) {
                return;
            }
        }
        ExecutorService exec = this.captureExecutor;
        if (exec != null && !exec.isShutdown()) {
            try {
                exec.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            store.record("A11Y", cleaned);
                        } catch (Throwable ignored) {
                            // Ignore disk write issues.
                        }
                    }
                });
            } catch (Throwable ignored) {
                // Ignore rejected task during shutdown.
            }
        }
    }

    private static boolean overlapsExisting(Rect candidate, List<OverlayView.OverlayItem> existing) {
        long candidateArea = (long) candidate.width() * candidate.height();
        if (candidateArea <= 0L) {
            return true;
        }
        for (int i = 0; i < existing.size(); i++) {
            Rect other = existing.get(i).bounds;
            if (!Rect.intersects(candidate, other)) {
                continue;
            }
            // Skip container rects that encompass an already-painted child rect.
            if (candidate.contains(other) || other.contains(candidate)) {
                return true;
            }
            int interW = Math.min(candidate.right, other.right) - Math.max(candidate.left, other.left);
            int interH = Math.min(candidate.bottom, other.bottom) - Math.max(candidate.top, other.top);
            if (interW <= 0 || interH <= 0) {
                continue;
            }
            long interArea = (long) interW * interH;
            long otherArea = (long) other.width() * other.height();
            long minArea = Math.min(candidateArea, otherArea);
            if (minArea > 0L && interArea * 100L >= minArea * 55L) {
                return true;
            }
        }
        return false;
    }

    private AccessibilityNodeInfo findTargetRoot() {
        AccessibilityNodeInfo active = null;
        try {
            active = getRootInActiveWindow();
            if (active != null && isTargetNode(active)) {
                return active;
            }
            safeRecycle(active);
            active = null;
        } catch (Throwable ignored) {
            safeRecycle(active);
            active = null;
        }

        // Fallback for Android 14+ floating accessibility buttons / split-screen:
        // inspect interactive application windows to locate Antigravity if visible.
        try {
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (int i = 0; i < windows.size(); i++) {
                    AccessibilityWindowInfo win = windows.get(i);
                    if (win == null || win.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) {
                        continue;
                    }
                    AccessibilityNodeInfo root = null;
                    try {
                        root = win.getRoot();
                        if (root != null && isTargetNode(root)) {
                            return root;
                        }
                    } catch (Throwable ignored) {
                        // Skip inaccessible window.
                    }
                    safeRecycle(root);
                }
            }
        } catch (Throwable ignored) {
            // Ignore getWindows() failures.
        }
        return null;
    }

    private static boolean isTargetNode(AccessibilityNodeInfo node) {
        CharSequence pkg = node.getPackageName();
        return pkg != null && ModuleConstants.TARGET_PACKAGE.equals(pkg.toString());
    }

    @SuppressWarnings("deprecation")
    private static void safeRecycle(AccessibilityNodeInfo node) {
        if (node != null) {
            try {
                node.recycle();
            } catch (Throwable ignored) {
                // No-op on API 33+ or already-recycled nodes.
            }
        }
    }
}
