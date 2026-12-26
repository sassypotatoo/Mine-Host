package com.armmc.app;

import android.util.Log;
import androidx.annotation.Keep;
import java.io.File;

/**
 * MineHost port of Anvil's PumpkinServer JNI wrapper (F08, A-020).
 *
 * The native library exports `Java_com_armmc_app_PumpkinServer_startServer`,
 * `..._executeCommand` and `..._stopServer`, so the class package and method
 * signatures must match Anvil's. The native library itself (`libpumpkin.so`, 105 MB
 * arm64, GPLv3) is NOT bundled: it exceeds GitHub's 100 MB per-file limit and is a
 * separate licensing decision. These wrappers let a locally supplied library be used
 * without changing the JNI contract.
 */
@Keep
public final class PumpkinServer {
    private static final String TAG = "PumpkinServer";

    private static volatile boolean libraryLoaded = false;
    private static String loadedLibraryPath;
    private static String loadedModuleName;

    public PumpkinServer() {}

    public native void startServer(
            String a,
            String b,
            int c,
            int d,
            int e,
            int f,
            String g,
            String h,
            String i,
            String j,
            boolean k,
            boolean l,
            boolean m,
            boolean n,
            String o);

    public native boolean executeCommand(String command);

    public native void stopServer();

    public static final class LoadResult {
        public final boolean loaded;
        public final String message;

        LoadResult(boolean loaded, String message) {
            this.loaded = loaded;
            this.message = message;
        }
    }

    public static synchronized LoadResult loadFromPath(String absolutePath) {
        if (libraryLoaded) {
            if (absolutePath != null && absolutePath.equals(loadedLibraryPath)) {
                return new LoadResult(true, "Pumpkin library already loaded from this path");
            }
            return new LoadResult(false, "A different Pumpkin library is already loaded: " + loadedLibraryPath);
        }
        if (absolutePath == null || absolutePath.isEmpty() || !new File(absolutePath).isFile()) {
            return new LoadResult(false, "Pumpkin library not found: " + absolutePath);
        }
        try {
            System.load(absolutePath);
            libraryLoaded = true;
            loadedLibraryPath = absolutePath;
            Log.i(TAG, "Loaded Pumpkin library from " + absolutePath);
            return new LoadResult(true, "Loaded Pumpkin library");
        } catch (UnsatisfiedLinkError | SecurityException error) {
            Log.e(TAG, "Failed to load Pumpkin library from " + absolutePath, error);
            return new LoadResult(false, "Failed to load Pumpkin library: " + error.getMessage());
        }
    }

    public static synchronized LoadResult loadFromModule(String moduleName) {
        if (libraryLoaded) {
            if (moduleName != null && moduleName.equals(loadedModuleName)) {
                return new LoadResult(true, "Pumpkin module already loaded");
            }
            return new LoadResult(false, "A different Pumpkin library is already loaded: " + loadedLibraryPath);
        }
        if (moduleName == null || moduleName.isEmpty()) {
            return new LoadResult(false, "Pumpkin module name is empty");
        }
        try {
            System.loadLibrary(moduleName);
            libraryLoaded = true;
            loadedModuleName = moduleName;
            Log.i(TAG, "Loaded Pumpkin module " + moduleName);
            return new LoadResult(true, "Loaded Pumpkin module");
        } catch (UnsatisfiedLinkError | SecurityException error) {
            Log.e(TAG, "Failed to load Pumpkin module " + moduleName, error);
            return new LoadResult(false, "Failed to load Pumpkin module: " + error.getMessage());
        }
    }

    public static synchronized void markUnloaded() {
        libraryLoaded = false;
        loadedLibraryPath = null;
        loadedModuleName = null;
    }

    public static boolean isLibraryLoaded() {
        return libraryLoaded;
    }

    public static String getLoadedLibraryPath() {
        return loadedLibraryPath;
    }

    public static String getLoadedModuleName() {
        return loadedModuleName;
    }
}
