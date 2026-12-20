package com.minehosting.xeldev.id.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.minehosting.xeldev.id.core.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

data class FileItem(val name: String, val relPath: String, val isDir: Boolean, val size: Long, val modified: Long, val type: String)

class FileOpException(msg: String) : AppException(msg)

/** Operasi berkas terbatas pada satu direktori server. Semua path divalidasi (anti path traversal). */
class ServerFiles(private val root: File) {
    companion object {
        val TEXT_EXT = setOf("json", "yml", "yaml", "properties", "txt", "log", "toml", "cfg", "conf", "json5", "mcmeta")
        val SPECIAL_DIRS = listOf("plugins", "mods", "config", "world", "logs")
        fun typeOf(f: File): String = if (f.isDirectory) "folder" else f.extension.lowercase().ifEmpty { "file" }
    }

    private fun resolve(rel: String) = PathValidator.resolveInside(root, rel)
    private fun relOf(f: File): String = f.canonicalFile.relativeTo(root.canonicalFile).path.replace(File.separatorChar, '/')

    fun list(rel: String): List<FileItem> {
        val dir = resolve(rel)
        if (!dir.isDirectory) throw FileOpException("Bukan direktori: $rel")
        return (dir.listFiles() ?: emptyArray())
            .map { FileItem(it.name, relOf(it), it.isDirectory, if (it.isDirectory) 0 else it.length(), it.lastModified(), typeOf(it)) }
            .sortedWith(compareByDescending<FileItem> { it.isDir }.thenBy { it.name.lowercase() })
    }

    fun mkdir(parentRel: String, name: String) {
        validateName(name)
        val d = File(resolve(parentRel), name)
        resolve(relOf(d.parentFile!!) + "/" + name)
        if (d.exists()) throw FileOpException("Sudah ada: $name")
        if (!d.mkdirs()) throw FileOpException("Gagal membuat folder.")
    }

    fun delete(rel: String) {
        val f = resolve(rel)
        if (f == root.canonicalFile) throw FileOpException("Tidak boleh menghapus direktori utama server.")
        if (!f.deleteRecursively()) throw FileOpException("Gagal menghapus $rel.")
    }

    fun rename(rel: String, newName: String) {
        validateName(newName)
        val f = resolve(rel)
        if (f == root.canonicalFile) throw FileOpException("Tidak boleh mengganti nama direktori utama.")
        val target = resolve(relOf(f.parentFile!!).let { if (it.isEmpty()) newName else "$it/$newName" })
        if (target.exists()) throw FileOpException("Sudah ada: $newName")
        if (!f.renameTo(target)) throw FileOpException("Gagal mengganti nama.")
    }

    fun copy(rel: String, destDirRel: String) {
        val src = resolve(rel); val dd = resolve(destDirRel)
        if (!dd.isDirectory) throw FileOpException("Tujuan bukan direktori.")
        val target = File(dd, src.name)
        if (target.canonicalPath.startsWith(src.canonicalPath + File.separator) || target.canonicalPath == src.canonicalPath)
            throw FileOpException("Tujuan tidak valid (di dalam sumber atau sama).")
        if (target.exists()) throw FileOpException("Sudah ada: ${src.name} di tujuan.")
        if (!src.copyRecursively(target, overwrite = false)) throw FileOpException("Gagal menyalin.")
    }

    fun move(rel: String, destDirRel: String) {
        val src = resolve(rel); val dd = resolve(destDirRel)
        if (src == root.canonicalFile) throw FileOpException("Tidak boleh memindahkan direktori utama.")
        if (!dd.isDirectory) throw FileOpException("Tujuan bukan direktori.")
        val target = File(dd, src.name)
        if (dd.canonicalPath.startsWith(src.canonicalPath)) throw FileOpException("Tidak bisa memindahkan folder ke dalam dirinya sendiri.")
        if (target.exists()) throw FileOpException("Sudah ada: ${src.name} di tujuan.")
        if (!src.renameTo(target)) {
            if (!src.copyRecursively(target)) throw FileOpException("Gagal memindahkan.")
            src.deleteRecursively()
        }
    }

    fun search(startRel: String, query: String, limit: Int = 200): List<FileItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return resolve(startRel).walkTopDown().filter { it.name.lowercase().contains(q) && it.canonicalPath != root.canonicalPath }
            .take(limit).map { FileItem(it.name, relOf(it), it.isDirectory, if (it.isDirectory) 0 else it.length(), it.lastModified(), typeOf(it)) }.toList()
    }

    fun readText(rel: String, maxBytes: Long = 1_000_000): String {
        val f = resolve(rel)
        if (!f.isFile) throw FileOpException("Bukan berkas.")
        if (f.length() > maxBytes) throw FileOpException("Berkas terlalu besar untuk editor (maks ${maxBytes / 1000} KB).")
        return f.readText()
    }

    fun writeText(rel: String, content: String) { resolve(rel).writeText(content) }

    fun extractZip(rel: String, onProgress: (Int) -> Unit = {}): Int {
        val z = resolve(rel)
        val dest = File(z.parentFile, z.nameWithoutExtension)
        return ZipExtractor.extract(z, dest, onProgress)
    }

    suspend fun importFrom(context: Context, uri: Uri, destDirRel: String, onProgress: (Int) -> Unit): String = withContext(Dispatchers.IO) {
        val dir = resolve(destDirRel)
        if (!dir.isDirectory) throw FileOpException("Tujuan impor bukan direktori.")
        var name = "import.bin"; var size = -1L
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (ni >= 0) name = c.getString(ni) ?: name
                if (si >= 0 && !c.isNull(si)) size = c.getLong(si)
            }
        }
        name = name.substringAfterLast('/')
        validateName(name)
        val target = File(dir, name)
        resolve((if (destDirRel.isEmpty()) "" else "$destDirRel/") + name)
        val tmp = File(dir, "$name.importing")
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024); var done = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf); if (n < 0) break
                        out.write(buf, 0, n); done += n
                        if (size > 0) onProgress(((done * 100) / size).toInt().coerceIn(0, 100))
                    }
                }
            } ?: throw IOException("Tidak dapat membuka berkas sumber.")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) throw IOException("Gagal menyelesaikan impor.")
            onProgress(100)
        } finally { if (tmp.exists()) tmp.delete() }
        name
    }

    suspend fun exportTo(context: Context, rel: String, uri: Uri) = withContext(Dispatchers.IO) {
        val f = resolve(rel)
        if (!f.isFile) throw FileOpException("Hanya berkas yang dapat diekspor.")
        context.contentResolver.openOutputStream(uri)?.use { out -> f.inputStream().use { it.copyTo(out) } }
            ?: throw IOException("Tidak dapat menulis ke tujuan.")
    }

    private fun validateName(name: String) {
        if (name.isBlank() || name == "." || name == ".." || name.contains('/') || name.contains('\\') || name.contains('\u0000'))
            throw FileOpException("Nama tidak valid.")
    }
}
