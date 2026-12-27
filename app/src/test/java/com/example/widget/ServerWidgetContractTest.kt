package com.example.widget

import com.example.server.ServerStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ServerWidgetContractTest {

    @Test
    fun statusStylesMatchRuntimeState() {
        assertEquals(WidgetStatusStyle.ONLINE, ServerStatus.ONLINE.widgetStyle())
        assertEquals(WidgetStatusStyle.ONLINE, ServerStatus.WORLD_VERIFIED.widgetStyle())
        assertEquals(WidgetStatusStyle.STOPPING, ServerStatus.STOPPING.widgetStyle())
        assertEquals(WidgetStatusStyle.SLEEPING, ServerStatus.SLEEPING.widgetStyle())
        assertEquals(WidgetStatusStyle.STOPPED, ServerStatus.STOPPED.widgetStyle())
        listOf(
            ServerStatus.CRASHED,
            ServerStatus.FAILED,
            ServerStatus.WORLD_LOAD_FAILED,
            ServerStatus.PORT_MISMATCH,
            ServerStatus.PROTOCOL_MISMATCH,
        ).forEach { status ->
            assertEquals(WidgetStatusStyle.ERROR, status.widgetStyle())
        }
        listOf(
            ServerStatus.PREPARING,
            ServerStatus.DOWNLOADING,
            ServerStatus.STARTING,
            ServerStatus.PROCESS_STARTED,
            ServerStatus.NETWORK_READY,
            ServerStatus.ENGINE_READY,
            ServerStatus.WORLD_PROVISIONALLY_LOADED,
        ).forEach { status ->
            assertEquals(WidgetStatusStyle.STARTING, status.widgetStyle())
        }
    }

    @Test
    fun toggleIsDisabledWhileRuntimeIsTransitioning() {
        listOf(
            ServerStatus.STARTING,
            ServerStatus.STOPPING,
            ServerStatus.PREPARING,
            ServerStatus.DOWNLOADING,
            ServerStatus.PROCESS_STARTED,
            ServerStatus.NETWORK_READY,
            ServerStatus.ENGINE_READY,
            ServerStatus.WORLD_PROVISIONALLY_LOADED,
            ServerStatus.WORLD_VERIFIED,
        ).forEach { status ->
            assertFalse("${status.name} must not be toggleable", status.widgetToggleEnabled())
            assertFalse("${status.name} must not request start", status.widgetToggleWantsStart())
        }
    }

    @Test
    fun onlineRuntimeOffersStopNotStart() {
        assertTrue(ServerStatus.ONLINE.widgetToggleEnabled())
        assertFalse(ServerStatus.ONLINE.widgetToggleWantsStart())
    }

    @Test
    fun toggleIsEnabledAndRequestsStartForStartableStates() {
        listOf(
            ServerStatus.STOPPED,
            ServerStatus.FAILED,
            ServerStatus.CRASHED,
            ServerStatus.WORLD_LOAD_FAILED,
            ServerStatus.PORT_MISMATCH,
            ServerStatus.PROTOCOL_MISMATCH,
            ServerStatus.SLEEPING,
        ).forEach { status ->
            assertTrue("${status.name} must be toggleable", status.widgetToggleEnabled())
            assertTrue("${status.name} must request start", status.widgetToggleWantsStart())
        }
    }

    @Test
    fun widgetActionKindHandlesPlayersAndTransitions() {
        assertEquals(WidgetActionKind.STOP, ServerStatus.ONLINE.widgetActionKind(playerCount = 0))
        assertEquals(WidgetActionKind.STOP_CONFIRM, ServerStatus.ONLINE.widgetActionKind(playerCount = 3))
        listOf(
            ServerStatus.STOPPED,
            ServerStatus.FAILED,
            ServerStatus.CRASHED,
            ServerStatus.WORLD_LOAD_FAILED,
            ServerStatus.PORT_MISMATCH,
            ServerStatus.PROTOCOL_MISMATCH,
            ServerStatus.SLEEPING,
        ).forEach { status ->
            assertEquals(WidgetActionKind.START, status.widgetActionKind(playerCount = 0))
        }
        listOf(
            ServerStatus.STARTING,
            ServerStatus.STOPPING,
            ServerStatus.PREPARING,
            ServerStatus.DOWNLOADING,
            ServerStatus.PROCESS_STARTED,
            ServerStatus.NETWORK_READY,
            ServerStatus.ENGINE_READY,
            ServerStatus.WORLD_PROVISIONALLY_LOADED,
            ServerStatus.WORLD_VERIFIED,
        ).forEach { status ->
            assertEquals(WidgetActionKind.OPEN_APP, status.widgetActionKind(playerCount = 0))
        }
    }

    @Test
    fun automaticSelectionFallsBackInDocumentedOrder() {
        val ids = listOf("a", "b", "c", "d")
        assertNull(chooseWidgetServerId(null, emptyList(), "a", "b", "c"))
        assertEquals(
            "b",
            chooseWidgetServerId("b", ids, "c", "d", "a"),
        )
        // Missing explicit selection falls to the running server.
        assertEquals("c", chooseWidgetServerId("missing", ids, "c", "d", "a"))
        // No running server falls to the currently selected server.
        assertEquals("d", chooseWidgetServerId(null, ids, null, "d", "a"))
        // No running/selected falls to the most recently started profile.
        assertEquals("a", chooseWidgetServerId(null, ids, "missing", "missing", "a"))
        // Nothing available falls back to the first profile.
        assertEquals("a", chooseWidgetServerId(null, ids, null, null, null))
    }

    @Test
    fun widgetPreferenceStorageIsScopedPerWidgetId() {
        assertEquals("server_widget_prefs", ServerWidgetContract.PREFS_NAME)
        assertEquals("server_id_", ServerWidgetContract.KEY_SERVER_ID_PREFIX)
        assertEquals("com.example.widget.action.REFRESH", ServerWidgetContract.ACTION_REFRESH)
        assertEquals("com.example.widget.action.TOGGLE_SERVER", ServerWidgetContract.ACTION_TOGGLE)
        assertEquals("com.example.widget.action.COPY_ADDRESS", ServerWidgetContract.ACTION_COPY_ADDRESS)
        assertEquals("com.example.widget.action.OPEN_SERVER", ServerWidgetContract.ACTION_OPEN_SERVER)
    }
}
