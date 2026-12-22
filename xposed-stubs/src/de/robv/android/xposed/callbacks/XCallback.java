package de.robv.android.xposed.callbacks;

import android.os.Bundle;

import de.robv.android.xposed.XposedBridge.CopyOnWriteSortedSet;

/**
 * Compile-only Xposed API 82 stub for XCallback.
 */
public abstract class XCallback implements Comparable<XCallback> {

    public static final int PRIORITY_DEFAULT = 50;
    public static final int PRIORITY_LOWEST = -10000;
    public static final int PRIORITY_HIGHEST = 10000;

    public final int priority;

    @Deprecated
    public XCallback() {
        this.priority = PRIORITY_DEFAULT;
    }

    public XCallback(int priority) {
        this.priority = priority;
    }

    public static abstract class Param {
        public final Object[] callbacks;

        @Deprecated
        protected Param() {
            this.callbacks = null;
        }

        protected Param(CopyOnWriteSortedSet<? extends XCallback> callbacks) {
            throw new UnsupportedOperationException("Stub!");
        }

        public synchronized Bundle getExtra() {
            throw new UnsupportedOperationException("Stub!");
        }

        public Object getObjectExtra(String key) {
            throw new UnsupportedOperationException("Stub!");
        }

        public void setObjectExtra(String key, Object o) {
            throw new UnsupportedOperationException("Stub!");
        }
    }

    public static void callAll(Param param) {
        throw new UnsupportedOperationException("Stub!");
    }

    protected void call(Param param) throws Throwable {
    }

    @Override
    public int compareTo(XCallback other) {
        throw new UnsupportedOperationException("Stub!");
    }
}
