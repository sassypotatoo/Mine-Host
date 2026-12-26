package com.armmc.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrashGuardPumpkinTest {

    @Test
    fun crashGuardInstallIsSafeWithoutNativeLibrary() {
        CrashGuard.install()
        // On the JVM there is no libcrashguard.so; install must not throw.
        assertFalse(CrashGuard.isInstalled())
        CrashGuard.reinstall()
        assertFalse(CrashGuard.isInstalled())
    }

    @Test
    fun pumpkinLoaderRejectsMissingFilesAndModules() {
        PumpkinServer.markUnloaded()
        val missing = PumpkinServer.loadFromPath("/nonexistent/libpumpkin.so")
        assertFalse(missing.loaded)
        assertTrue(missing.message.contains("not found"))
        val empty = PumpkinServer.loadFromModule("")
        assertFalse(empty.loaded)
        val missingModule = PumpkinServer.loadFromModule("definitely_not_a_real_pumpkin_module")
        assertFalse(missingModule.loaded)
        assertFalse(PumpkinServer.isLibraryLoaded())
    }
}
