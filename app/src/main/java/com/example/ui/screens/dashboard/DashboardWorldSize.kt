package com.example.ui.screens.dashboard

import java.io.File
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap

/** Real world-data size for the recovered offline stats card (asynchronous, cached per last-online). */
object DashboardWorldSize {
    private data class CacheEntry(val lastOnlineAtMillis: Long, val sizeBytes: Long)
    private val cache = ConcurrentHashMap<String, CacheEntry>()

    fun directorySizeBytes(directory: File): Long {
        if (!directory.isDirectory) return 0L
        return runCatching {
            var total = 0L
            directory.walkTopDown()
                .onEnter { dir -> !Files.isSymbolicLink(dir.toPath()) }
                .forEach { file ->
                    if (Files.isSymbolicLink(file.toPath())) return@forEach
                    if (file.isFile) total += file.length()
                }
            total.coerceAtLeast(0L)
        }.getOrDefault(0L)
    }

    fun cachedBytes(serverId: String, lastOnlineAtMillis: Long): Long? {
        val entry = cache[serverId] ?: return null
        return if (entry.lastOnlineAtMillis == lastOnlineAtMillis) entry.sizeBytes else null
    }

    fun storeBytes(serverId: String, lastOnlineAtMillis: Long, sizeBytes: Long) {
        cache[serverId] = CacheEntry(lastOnlineAtMillis, sizeBytes)
    }
}
