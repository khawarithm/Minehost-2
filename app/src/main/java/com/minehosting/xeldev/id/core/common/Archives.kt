package com.minehosting.xeldev.id.core.common

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.gzip.GzipCompressorInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.ZipInputStream

private class CountingInputStream(input: InputStream, val onCount: (Long) -> Unit) : FilterInputStream(input) {
    private var count = 0L
    override fun read(): Int { val b = super.read(); if (b >= 0) bump(1); return b }
    override fun read(b: ByteArray, off: Int, len: Int): Int { val n = super.read(b, off, len); if (n > 0) bump(n.toLong()); return n }
    private fun bump(n: Long) { count += n; onCount(count) }
}

object ArchiveSafety {
    /** Nama relatif aman: tidak absolut, tidak mengandung '..' dan NUL. Mengembalikan null jika tidak aman. */
    fun safeRelative(name: String, strip: Int = 0): String? {
        if (name.contains('\u0000')) return null
        val parts = name.replace('\\', '/').split('/').filter { it.isNotEmpty() && it != "." }
        if (parts.any { it == ".." }) return null
        if (parts.size <= strip) return ""
        return parts.drop(strip).joinToString("/")
    }

    /** True jika ada komponen induk (di bawah root) yang berupa symlink. */
    fun hasSymlinkAncestor(root: File, target: File): Boolean {
        var p = target.parentFile
        while (p != null && p.path != root.path && p.path.startsWith(root.path)) {
            if (Files.isSymbolicLink(p.toPath())) return true
            p = p.parentFile
        }
        return false
    }
}

object ArchiveExtractor {
    /** Ekstrak tar.xz / tar.gz dengan perlindungan path traversal. [onPercent] berbasis byte terkompresi. */
    fun extractTar(archive: File, dest: File, strip: Int = 0, onPercent: (Int) -> Unit = {}) {
        dest.mkdirs()
        val total = archive.length().coerceAtLeast(1)
        var lastPct = -1
        val counted = CountingInputStream(archive.inputStream().buffered()) { read ->
            val pct = ((read * 100) / total).toInt().coerceIn(0, 100)
            if (pct != lastPct) { lastPct = pct; onPercent(pct) }
        }
        val name = archive.name.lowercase()
        val decompressed: InputStream = when {
            name.endsWith(".tar.xz") || name.endsWith(".txz") -> XZCompressorInputStream(counted)
            name.endsWith(".tar.gz") || name.endsWith(".tgz") -> GzipCompressorInputStream(counted)
            else -> throw AppException("Format arsip tidak didukung: ${archive.name}")
        }
        val rootCanon = dest.canonicalFile
        TarArchiveInputStream(decompressed).use { tar ->
            var entry: TarArchiveEntry? = tar.nextTarEntry
            while (entry != null) {
                val rel = ArchiveSafety.safeRelative(entry.name, strip)
                    ?: throw AppException("Arsip berisi path berbahaya: ${entry.name}")
                if (rel.isNotEmpty()) extractEntry(tar, entry, rootCanon, rel)
                entry = tar.nextTarEntry
            }
        }
    }

    private fun extractEntry(tar: TarArchiveInputStream, e: TarArchiveEntry, root: File, rel: String) {
        val target = File(root, rel)
        // Pemeriksaan leksikal (bukan canonical) agar symlink absolut rootfs tetap valid.
        if (!target.toPath().normalize().startsWith(root.toPath())) throw AppException("Path keluar dari tujuan: $rel")
        if (ArchiveSafety.hasSymlinkAncestor(root, target)) return
        when {
            e.isDirectory -> { target.mkdirs(); applyMode(target, e.mode, true) }
            e.isSymbolicLink -> {
                target.parentFile?.mkdirs()
                if (Files.exists(target.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)) target.delete()
                Files.createSymbolicLink(target.toPath(), java.nio.file.Paths.get(e.linkName))
            }
            e.isLink -> {
                val src = ArchiveSafety.safeRelative(e.linkName)?.let { File(root, it) }
                if (src != null && src.isFile && src.toPath().normalize().startsWith(root.toPath())) {
                    target.parentFile?.mkdirs()
                    src.copyTo(target, overwrite = true)
                    applyMode(target, e.mode, false)
                }
            }
            e.isFile -> {
                target.parentFile?.mkdirs()
                if (Files.isSymbolicLink(target.toPath())) target.delete()
                target.outputStream().use { out -> tar.copyTo(out) }
                applyMode(target, e.mode, false)
            }
            else -> Unit // device node, fifo: dilewati
        }
    }

    private fun applyMode(f: File, mode: Int, dir: Boolean) {
        f.setReadable(true, false)
        f.setWritable(true, true)
        if (dir || (mode and 0b001_001_001) != 0) f.setExecutable(true, false)
    }
}

object ZipExtractor {
    /** Ekstrak ZIP dengan perlindungan zip-slip. Mengembalikan jumlah file. */
    @Throws(IOException::class)
    fun extract(zip: File, dest: File, onProgress: (Int) -> Unit = {}): Int {
        dest.mkdirs()
        val root = dest.canonicalFile
        var count = 0
        val total = zip.length().coerceAtLeast(1)
        var read = 0L
        ZipInputStream(zip.inputStream().buffered()).use { zin ->
            var e = zin.nextEntry
            while (e != null) {
                val out = PathValidator.resolveInside(root, e.name.replace('\\', '/'))
                if (e.isDirectory) out.mkdirs() else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        while (true) { val n = zin.read(buf); if (n < 0) break; o.write(buf, 0, n); read += n }
                    }
                    count++
                    onProgress(((read * 100) / (total * 3)).toInt().coerceIn(0, 99))
                }
                zin.closeEntry()
                e = zin.nextEntry
            }
        }
        onProgress(100)
        return count
    }
}
