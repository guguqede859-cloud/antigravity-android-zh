package com.antigravity.zh.common;

/**
 * Runtime status probe hooked by AntigravityZhEntry when LSPosed activates
 * this module inside its own manager process.
 */
public final class ModuleStatus {
    private ModuleStatus() {
    }

    // Hooked by AntigravityZhEntry when LSPosed loads this module into itself
    public static boolean isLSPosedActive() {
        return false;
    }

    public static int getXposedApiVersion() {
        return 0;
    }
}
