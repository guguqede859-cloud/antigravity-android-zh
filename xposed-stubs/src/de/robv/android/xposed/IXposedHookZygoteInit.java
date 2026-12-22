package de.robv.android.xposed;

/**
 * Compile-only Xposed API 82 stub for IXposedHookZygoteInit.
 */
public interface IXposedHookZygoteInit extends IXposedMod {

    void initZygote(StartupParam startupParam) throws Throwable;

    final class StartupParam {
        /* package */ StartupParam() {
        }

        public String modulePath;
        public boolean startsSystemServer;
    }
}
