package com.minehosting.xeldev.id.core.common

import java.io.File
import java.security.MessageDigest

data class Checksum(val algorithm: String, val hex: String) {
    companion object {
        fun sha256(hex: String) = Checksum("SHA-256", hex.trim().lowercase())
        fun sha1(hex: String) = Checksum("SHA-1", hex.trim().lowercase())
        fun md5(hex: String) = Checksum("MD5", hex.trim().lowercase())
    }
}

object Hashing {
    fun fileHex(file: File, algorithm: String): String {
        val md = MessageDigest.getInstance(algorithm)
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun matches(file: File, checksum: Checksum): Boolean =
        file.exists() && fileHex(file, checksum.algorithm).equals(checksum.hex, ignoreCase = true)
}
