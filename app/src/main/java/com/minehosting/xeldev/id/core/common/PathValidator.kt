package com.minehosting.xeldev.id.core.common

import java.io.File
import java.io.IOException

/** Validasi path untuk mencegah path traversal dan zip-slip. */
object PathValidator {

    /** Mengembalikan file hasil resolve jika benar-benar berada di dalam [root]; selain itu melempar. */
    @Throws(IOException::class)
    fun resolveInside(root: File, relative: String): File {
        if (relative.contains('\u0000')) throw IOException("Path tidak valid.")
        val rootCanonical = root.canonicalFile
        val target = File(rootCanonical, relative).canonicalFile
        val rootPath = rootCanonical.path
        if (target.path != rootPath && !target.path.startsWith(rootPath + File.separator)) {
            throw IOException("Path keluar dari direktori server: $relative")
        }
        return target
    }

    fun isSafe(root: File, relative: String): Boolean =
        try { resolveInside(root, relative); true } catch (_: IOException) { false }
}
