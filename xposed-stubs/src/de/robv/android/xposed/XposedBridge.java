package de.robv.android.xposed;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Member;
import java.util.Set;

import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * Compile-only Xposed API 82 stub for XposedBridge.
 */
public final class XposedBridge {

    @Deprecated
    public static int XPOSED_BRIDGE_VERSION;

    private XposedBridge() {
    }

    public static int getXposedVersion() {
        throw new UnsupportedOperationException("Stub!");
    }

    public static synchronized void log(String text) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static synchronized void log(Throwable t) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static XC_MethodHook.Unhook hookMethod(Member hookMethod, XC_MethodHook callback) {
        throw new UnsupportedOperationException("Stub!");
    }

    @Deprecated
    public static void unhookMethod(Member hookMethod, XC_MethodHook callback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Set<XC_MethodHook.Unhook> hookAllMethods(
            Class<?> hookClass, String methodName, XC_MethodHook callback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Set<XC_MethodHook.Unhook> hookAllConstructors(
            Class<?> hookClass, XC_MethodHook callback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static void hookLoadPackage(XC_LoadPackage callback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Object invokeOriginalMethod(Member method, Object thisObject, Object[] args)
            throws NullPointerException, IllegalAccessException,
            IllegalArgumentException, InvocationTargetException {
        throw new UnsupportedOperationException("Stub!");
    }

    public static final class CopyOnWriteSortedSet<E> {
        public CopyOnWriteSortedSet() {
            throw new UnsupportedOperationException("Stub!");
        }

        public synchronized boolean add(E e) {
            throw new UnsupportedOperationException("Stub!");
        }

        public synchronized boolean remove(E e) {
            throw new UnsupportedOperationException("Stub!");
        }

        public Object[] getSnapshot() {
            throw new UnsupportedOperationException("Stub!");
        }
    }
}
