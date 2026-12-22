package de.robv.android.xposed;

import java.lang.reflect.Member;

import de.robv.android.xposed.callbacks.IXUnhook;
import de.robv.android.xposed.callbacks.XCallback;

/**
 * Compile-only Xposed API 82 stub for XC_MethodHook.
 */
public abstract class XC_MethodHook extends XCallback {

    @SuppressWarnings("deprecation")
    public XC_MethodHook() {
        super();
    }

    public XC_MethodHook(int priority) {
        super(priority);
    }

    protected void beforeHookedMethod(MethodHookParam param) throws Throwable {
    }

    protected void afterHookedMethod(MethodHookParam param) throws Throwable {
    }

    public static final class MethodHookParam extends XCallback.Param {
        @SuppressWarnings("deprecation")
        public MethodHookParam() {
            super();
        }

        public Member method;
        public Object thisObject;
        public Object[] args;

        public Object getResult() {
            throw new UnsupportedOperationException("Stub!");
        }

        public void setResult(Object result) {
            throw new UnsupportedOperationException("Stub!");
        }

        public Throwable getThrowable() {
            throw new UnsupportedOperationException("Stub!");
        }

        public boolean hasThrowable() {
            throw new UnsupportedOperationException("Stub!");
        }

        public void setThrowable(Throwable throwable) {
            throw new UnsupportedOperationException("Stub!");
        }

        public Object getResultOrThrowable() throws Throwable {
            throw new UnsupportedOperationException("Stub!");
        }
    }

    public class Unhook implements IXUnhook<XC_MethodHook> {
        /* package */ Unhook(Member hookMethod) {
            throw new UnsupportedOperationException("Stub!");
        }

        public Member getHookedMethod() {
            throw new UnsupportedOperationException("Stub!");
        }

        @Override
        public XC_MethodHook getCallback() {
            throw new UnsupportedOperationException("Stub!");
        }

        @Override
        public void unhook() {
            throw new UnsupportedOperationException("Stub!");
        }
    }
}
