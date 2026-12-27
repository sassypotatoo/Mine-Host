package com.example.server.setup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupPermissionsLogicTest {
    @Test
    fun startingSkipsSheetWhenCompletedAndAllPermissionsGood() {
        assertEquals(
            SetupPermissionsDecision.Start,
            SetupPermissionsLogic.plan(
                completed = true,
                notificationsGranted = true,
                ignoringBatteryOptimizations = true,
                vpnActive = false,
            ),
        )
    }

    @Test
    fun firstRunShowsIntroWithLiveFlags() {
        val decision = SetupPermissionsLogic.plan(
            completed = false,
            notificationsGranted = false,
            ignoringBatteryOptimizations = false,
            vpnActive = true,
        )
        assertEquals(
            SetupPermissionsDecision.ShowSheet(
                startStep = SetupPermissionStep.INTRO,
                flags = SetupPermissionFlags(
                    notificationsMissing = true,
                    batteryMissing = true,
                    vpnActive = true,
                ),
            ),
            decision,
        )
    }

    @Test
    fun firstRunWithOnlyBatteryMissingStillShowsIntro() {
        val decision = SetupPermissionsLogic.plan(
            completed = false,
            notificationsGranted = true,
            ignoringBatteryOptimizations = false,
            vpnActive = false,
        )
        assertEquals(
            SetupPermissionsDecision.ShowSheet(
                startStep = SetupPermissionStep.INTRO,
                flags = SetupPermissionFlags(
                    notificationsMissing = false,
                    batteryMissing = true,
                    vpnActive = false,
                ),
            ),
            decision,
        )
    }

    @Test
    fun firstRunAllGoodFallsThroughToVpnOrStartWithoutMarkingCompleted() {
        assertEquals(
            SetupPermissionsDecision.ShowSheet(
                startStep = SetupPermissionStep.VPN,
                flags = SetupPermissionFlags(
                    notificationsMissing = false,
                    batteryMissing = false,
                    vpnActive = true,
                ),
            ),
            SetupPermissionsLogic.plan(
                completed = false,
                notificationsGranted = true,
                ignoringBatteryOptimizations = true,
                vpnActive = true,
            ),
        )
        assertEquals(
            SetupPermissionsDecision.Start,
            SetupPermissionsLogic.plan(
                completed = false,
                notificationsGranted = true,
                ignoringBatteryOptimizations = true,
                vpnActive = false,
            ),
        )
    }

    @Test
    fun completedWithBatteryMissingShowsBatteryStepAndKeepsVpnFlag() {
        val decision = SetupPermissionsLogic.plan(
            completed = true,
            notificationsGranted = false,
            ignoringBatteryOptimizations = false,
            vpnActive = true,
        )
        assertEquals(
            SetupPermissionsDecision.ShowSheet(
                startStep = SetupPermissionStep.BATTERY,
                flags = SetupPermissionFlags(
                    notificationsMissing = false,
                    batteryMissing = true,
                    vpnActive = true,
                ),
            ),
            decision,
        )
    }

    @Test
    fun completedWithBatteryIgnoredAndVpnActiveShowsVpnStep() {
        val decision = SetupPermissionsLogic.plan(
            completed = true,
            notificationsGranted = false,
            ignoringBatteryOptimizations = true,
            vpnActive = true,
        )
        assertEquals(
            SetupPermissionsDecision.ShowSheet(
                startStep = SetupPermissionStep.VPN,
                flags = SetupPermissionFlags(
                    notificationsMissing = false,
                    batteryMissing = false,
                    vpnActive = true,
                ),
            ),
            decision,
        )
    }

    @Test
    fun introTransitionsFollowRecoveredOrder() {
        assertEquals(
            SetupPermissionStep.NOTIFICATIONS,
            SetupPermissionsLogic.nextAfterIntro(
                SetupPermissionFlags(notificationsMissing = true, batteryMissing = true, vpnActive = true),
            ),
        )
        assertEquals(
            SetupPermissionStep.BATTERY,
            SetupPermissionsLogic.nextAfterIntro(
                SetupPermissionFlags(notificationsMissing = false, batteryMissing = true, vpnActive = true),
            ),
        )
        assertEquals(
            SetupPermissionStep.VPN,
            SetupPermissionsLogic.nextAfterIntro(
                SetupPermissionFlags(notificationsMissing = false, batteryMissing = false, vpnActive = true),
            ),
        )
        assertNull(
            SetupPermissionsLogic.nextAfterIntro(
                SetupPermissionFlags(notificationsMissing = false, batteryMissing = false, vpnActive = false),
            ),
        )
    }

    @Test
    fun notificationCallbackChecksLiveBatteryThenCapturedVpnFlag() {
        assertEquals(
            SetupPermissionStep.BATTERY,
            SetupPermissionsLogic.nextAfterNotifications(
                ignoringBatteryOptimizations = false,
                vpnActive = true,
            ),
        )
        assertEquals(
            SetupPermissionStep.VPN,
            SetupPermissionsLogic.nextAfterNotifications(
                ignoringBatteryOptimizations = true,
                vpnActive = true,
            ),
        )
        assertNull(
            SetupPermissionsLogic.nextAfterNotifications(
                ignoringBatteryOptimizations = true,
                vpnActive = false,
            ),
        )
    }

    @Test
    fun batteryCallbackUsesCapturedVpnFlagOnly() {
        assertEquals(
            SetupPermissionStep.VPN,
            SetupPermissionsLogic.nextAfterBattery(vpnActive = true),
        )
        assertNull(SetupPermissionsLogic.nextAfterBattery(vpnActive = false))
        assertTrue(SetupPermissionStep.VPN.pageIndex == 3)
    }

    @Test
    fun pageOrderMatchesRecoveredFlipperIndices() {
        assertEquals(0, SetupPermissionStep.INTRO.pageIndex)
        assertEquals(1, SetupPermissionStep.NOTIFICATIONS.pageIndex)
        assertEquals(2, SetupPermissionStep.BATTERY.pageIndex)
        assertEquals(3, SetupPermissionStep.VPN.pageIndex)
    }
}
