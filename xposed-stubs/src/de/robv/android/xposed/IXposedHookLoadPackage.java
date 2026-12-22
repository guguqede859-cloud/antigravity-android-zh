package de.robv.android.xposed;

import de.robv.android.xposed.callbacks.XC_LoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

/**
 * Compile-only Xposed API 82 stub for IXposedHookLoadPackage.
 */
public interface IXposedHookLoadPackage extends IXposedMod {

    void handleLoadPackage(LoadPackageParam lpparam) throws Throwable;

    final class Wrapper extends XC_LoadPackage {
        public Wrapper(IXposedHookLoadPackage instance) {
            throw new UnsupportedOperationException("Stub!");
        }

        @Override
        public void handleLoadPackage(LoadPackageParam lpparam) throws Throwable {
            throw new UnsupportedOperationException("Stub!");
        }
    }
}
