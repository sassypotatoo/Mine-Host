package com.example.transfer

import com.example.auth.BackendFeatureUnavailableException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PcTransferProviderTest {

    @Test
    fun unavailableProviderReportsHonestEmptyState() {
        val provider = UnavailablePcTransferProvider
        assertFalse(provider.isConfigured)
        assertNotNull(provider.unavailableReason)
        val snapshot = provider.snapshot.value
        assertFalse(snapshot.configured)
        assertNull(snapshot.activeSession)
        assertNull(snapshot.dashboardAddress)
        assertTrue(snapshot.trustedComputers.isEmpty())
        assertFalse(snapshot.allowDashboardRequests)
        assertFalse(snapshot.allowRemoteStart)
        assertEquals(provider.unavailableReason, snapshot.unavailableReason)
    }

    @Test
    fun everyMutatingPcActionFailsHonestly() = runBlocking {
        val provider = UnavailablePcTransferProvider
        val failures = listOf(
            provider.stopActiveSession(),
            provider.removeTrustedComputer("pc-1"),
            provider.setAllowDashboardRequests(true),
            provider.setAllowRemoteStart(true),
        )
        failures.forEach { result ->
            assertTrue(result.isFailure)
            val error = result.exceptionOrNull()
            assertTrue(error is BackendFeatureUnavailableException)
            assertEquals(provider.unavailableReason, error?.message)
        }
    }
}
