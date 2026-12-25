package com.example.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppForegroundStateTest {

    @Test
    fun matchesOnlyOwnPackageAtForegroundImportance() {
        val processes = listOf(
            AppForegroundState.ProcessSnapshot("com.example.other", 100),
            AppForegroundState.ProcessSnapshot("com.example.minehost", 200),
        )
        assertFalse(AppForegroundState.isForegroundProcess(processes, "com.example.minehost"))

        val foreground = processes + AppForegroundState.ProcessSnapshot("com.example.minehost", 100)
        assertTrue(AppForegroundState.isForegroundProcess(foreground, "com.example.minehost"))
    }

    @Test
    fun emptyProcessListIsNotForeground() {
        assertFalse(AppForegroundState.isForegroundProcess(emptyList(), "com.example.minehost"))
    }
}
