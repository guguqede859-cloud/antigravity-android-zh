package de.robv.android.xposed;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Compile-only Xposed API 82 stub for XposedHelpers.
 */
public final class XposedHelpers {

    private XposedHelpers() {
    }

    public static Class<?> findClass(String className, ClassLoader classLoader) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Class<?> findClassIfExists(String className, ClassLoader classLoader) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Field findField(Class<?> clazz, String fieldName) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Field findFieldIfExists(Class<?> clazz, String fieldName) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Field findFirstFieldByExactType(Class<?> clazz, Class<?> type) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static XC_MethodHook.Unhook findAndHookMethod(
            Class<?> clazz, String methodName, Object... parameterTypesAndCallback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static XC_MethodHook.Unhook findAndHookMethod(
            String className, ClassLoader classLoader, String methodName,
            Object... parameterTypesAndCallback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Method findMethodExact(Class<?> clazz, String methodName, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Method findMethodExactIfExists(
            Class<?> clazz, String methodName, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Method findMethodExact(
            String className, ClassLoader classLoader, String methodName, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Method findMethodExactIfExists(
            String className, ClassLoader classLoader, String methodName, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Method findMethodExact(
            Class<?> clazz, String methodName, Class<?>... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Constructor<?> findConstructorExact(Class<?> clazz, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Constructor<?> findConstructorExactIfExists(
            Class<?> clazz, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Constructor<?> findConstructorExact(
            String className, ClassLoader classLoader, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Constructor<?> findConstructorExactIfExists(
            String className, ClassLoader classLoader, Object... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Constructor<?> findConstructorExact(Class<?> clazz, Class<?>... parameterTypes) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static XC_MethodHook.Unhook findAndHookConstructor(
            Class<?> clazz, Object... parameterTypesAndCallback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static XC_MethodHook.Unhook findAndHookConstructor(
            String className, ClassLoader classLoader, Object... parameterTypesAndCallback) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Object getObjectField(Object obj, String fieldName) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static void setObjectField(Object obj, String fieldName, Object value) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Object callMethod(Object obj, String methodName, Object... args) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static Object callStaticMethod(Class<?> clazz, String methodName, Object... args) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static final class ClassNotFoundError extends Error {
        private static final long serialVersionUID = -1070936889459514628L;

        public ClassNotFoundError(Throwable cause) {
            super(cause);
        }

        public ClassNotFoundError(String detailMessage, Throwable cause) {
            super(detailMessage, cause);
        }
    }

    public static final class InvocationTargetError extends Error {
        private static final long serialVersionUID = -1070936889459514628L;

        public InvocationTargetError(Throwable cause) {
            super(cause);
        }
    }
}
