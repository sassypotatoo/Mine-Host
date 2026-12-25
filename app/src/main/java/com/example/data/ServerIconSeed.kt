package com.example.data

/**
 * Anvil `Y1/e4.h`: the procedural icon seed is `server.iconSeed` when set,
 * otherwise the stable server identifier.
 */
object ServerIconSeed {
    fun resolve(iconSeed: Int?, serverId: String?): Int =
        iconSeed ?: serverId?.hashCode() ?: 0

    /** Normalizes a seed into a non-negative palette index (Anvil avoids negative remainder). */
    fun paletteIndex(seed: Int, paletteSize: Int): Int {
        if (paletteSize <= 0) return 0
        val normalized = if (seed == Int.MIN_VALUE) 0 else seed
        return ((normalized % paletteSize) + paletteSize) % paletteSize
    }
}
