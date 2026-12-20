package com.minehosting.xeldev.id.core.common

/**
 * Menentukan Java minimum untuk versi Minecraft.
 * - 1.17 – 1.20.4  -> 17
 * - 1.20.5 – 1.21.x -> 21
 * - skema versi baru (>= 26.x) -> 25. PERLU DIVERIFIKASI terhadap dokumentasi resmi Mojang
 *   sebelum rilis; hasil ini hanya heuristik.
 * - <= 1.16 -> null (Java 8/16 tidak ada di daftar runtime yang didukung Minehost).
 */
object JavaVersionSelector {
    val SUPPORTED = listOf(17, 21, 25)

    fun requiredJava(mcVersion: String): Int? {
        val parts = mcVersion.trim().split('.')
        val first = parts.getOrNull(0)?.toIntOrNull() ?: return null
        if (first >= 26) return 25
        if (first != 1) return null
        val minor = parts.getOrNull(1)?.toIntOrNull() ?: return null
        val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return when {
            minor < 17 -> null
            minor < 20 -> 17
            minor == 20 -> if (patch >= 5) 21 else 17
            else -> 21
        }
    }
}
