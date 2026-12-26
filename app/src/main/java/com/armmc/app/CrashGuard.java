package com.armmc.app;

import android.util.Log;
import androidx.annotation.Keep;

/**
 * MineHost port of Anvil's CrashGuard (F06, A-012/B-008).
 *
 * Installs the native POSIX signal handlers shipped in `libcrashguard.so`. The native
 * library exports JNI symbols under `Java_com_armmc_app_CrashGuard_*`, so this wrapper
 * intentionally keeps Anvil's `com.armmc.app.CrashGuard` class identity and static
 * native method signatures.
 */
@Keep
public final class CrashGuard {
    private static final String TAG = "CrashGuard";
    private static volatile boolean installed = false;

    private CrashGuard() {}

    private static native void nativeInstallSignalHandlers();

    private static native void nativeReinstallSignalHandlers();

    public static synchronized void install() {
        if (installed) {
            Log.d(TAG, "Signal handlers already installed");
            return;
        }
        try {
            System.loadLibrary("crashguard");
            nativeInstallSignalHandlers();
            installed = true;
            Log.i(TAG, "Native signal handlers installed successfully");
        } catch (UnsatisfiedLinkError e) {
            // Robolectric/JVM unit tests and non-arm64 hosts have no native library.
            Log.e(TAG, "Failed to load crashguard library", e);
        } catch (Exception e) {
            Log.e(TAG, "Failed to install signal handlers", e);
        }
    }

    public static void reinstall() {
        if (!installed) {
            return;
        }
        try {
            nativeReinstallSignalHandlers();
            Log.i(TAG, "Signal handlers re-installed");
        } catch (Exception e) {
            Log.e(TAG, "Failed to re-install signal handlers", e);
        }
    }

    public static boolean isInstalled() {
        return installed;
    }
}
