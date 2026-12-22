package de.robv.android.xposed;

/**
 * Compile-only Xposed API 82 stub for XC_MethodReplacement.
 */
public abstract class XC_MethodReplacement extends XC_MethodHook {

    public XC_MethodReplacement() {
        super();
    }

    public XC_MethodReplacement(int priority) {
        super(priority);
    }

    @Override
    protected final void beforeHookedMethod(MethodHookParam param) throws Throwable {
        throw new UnsupportedOperationException("Stub!");
    }

    @Override
    protected final void afterHookedMethod(MethodHookParam param) throws Throwable {
        throw new UnsupportedOperationException("Stub!");
    }

    protected abstract Object replaceHookedMethod(MethodHookParam param) throws Throwable;

    public static final XC_MethodReplacement DO_NOTHING = null;

    public static XC_MethodReplacement returnConstant(final Object result) {
        throw new UnsupportedOperationException("Stub!");
    }

    public static XC_MethodReplacement returnConstant(int priority, final Object result) {
        throw new UnsupportedOperationException("Stub!");
    }
}
