package com.example.updates

import com.example.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppUpdatePresentationTest {

    @Test
    fun requiredFlagSelectsMode() {
        val base = AppUpdateInfo(required = true, latestVersionName = null, downloadUrl = null, notes = null)
        assertEquals(AppUpdatePresentation.Mode.REQUIRED, AppUpdatePresentation.mode(base))
        assertEquals(
            AppUpdatePresentation.Mode.OPTIONAL,
            AppUpdatePresentation.mode(base.copy(required = false)),
        )
    }

    @Test
    fun versionChangeFormatsRecoveredArrowAndHandlesMissingVersion() {
        assertEquals("v1.2.3 → v1.3.0", AppUpdatePresentation.versionChange("1.2.3", "1.3.0"))
        assertNull(AppUpdatePresentation.versionChange("1.2.3", null))
        assertNull(AppUpdatePresentation.versionChange("1.2.3", "   "))
    }

    @Test
    fun progressIsClampedAndButtonLabelFollowsErrorState() {
        assertEquals(0, AppUpdatePresentation.clampProgress(-5))
        assertEquals(100, AppUpdatePresentation.clampProgress(140))
        assertEquals(0.5f, AppUpdatePresentation.progressFraction(50), 0.0001f)
        assertEquals(R.string.app_update_try_again, AppUpdatePresentation.primaryButtonLabelRes(true))
        assertEquals(R.string.app_update_now, AppUpdatePresentation.primaryButtonLabelRes(false))
    }
}
