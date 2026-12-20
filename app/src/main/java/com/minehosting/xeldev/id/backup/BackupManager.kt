package com.minehosting.xeldev.id.backup

import android.content.Context
import android.net.Uri
import com.minehosting.xeldev.id.MinehostApplication
import com.minehosting.xeldev.id.console.Severity
import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.database.BackupEntity
import com.minehosting.xeldev.id.server.ServerException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupManager(private val app: MinehostApplication) {
    private val dao get() = app.database.backupDao()
    private fun backupDir(serverId: String) = File(app.filesDir, "backups/$serverId")

    fun observe(serverId: String): Flow<List<BackupEntity>> = dao.observeForServer(serverId)

    /** Backup konsisten: jika server berjalan, save-off + save-all flush dulu, lalu save-on setelah selesai. */
    suspend fun create(serverId: String, onProgress: (Int) -> Unit = {}): BackupEntity = withContext(Dispatchers.IO) {
        val s = app.serverRepository.get(serverId) ?: throw ServerException("Server tidak ditemukan.")
        val dir = File(s.directory)
        val manager = app.serverManager
        val running = manager.isRunning(serverId)
        val console = app.consoleHub.get(serverId)
        if (running) {
            console.append("[Minehost] Backup: save-off & save-all flush…", Severity.SYSTEM)
            val saved = async(start = CoroutineStart.UNDISPATCHED) {
                withTimeoutOrNull(60_000) { console.flow.first { it.text.contains("Saved the game") } }
            }
            manager.sendCommand(serverId, "save-off")
            manager.sendCommand(serverId, "save-all flush")
            if (saved.await() == null) {
                try { manager.sendCommand(serverId, "save-on") } catch (_: Exception) { }
                throw ServerException("Server tidak mengonfirmasi penyimpanan world dalam 60 detik; backup dibatalkan agar data konsisten.")
            }
        }
        val id = UUID.randomUUID().toString()
        val out = File(backupDir(serverId), "${System.currentTimeMillis()}-$id.zip")
        out.parentFile?.mkdirs()
        try {
            val files = dir.walkTopDown().filter { it.isFile }.toList()
            val totalBytes = files.sumOf { it.length() }.coerceAtLeast(1)
            var done = 0L
            ZipOutputStream(out.outputStream().buffered()).use { zip ->
                for (f in files) {
                    ensureActive()
                    val rel = f.relativeTo(dir).path.replace(File.separatorChar, '/')
                    zip.putNextEntry(ZipEntry(rel))
                    f.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    done += f.length()
                    onProgress(((done * 100) / totalBytes).toInt().coerceIn(0, 100))
                }
                // Pastikan direktori kosong tetap tercatat
                dir.walkTopDown().filter { it.isDirectory && it.list().isNullOrEmpty() && it != dir }.forEach {
                    zip.putNextEntry(ZipEntry(it.relativeTo(dir).path.replace(File.separatorChar, '/') + "/")); zip.closeEntry()
                }
            }
        } catch (e: Exception) {
            out.delete(); throw e
        } finally {
            if (running) try { manager.sendCommand(serverId, "save-on") } catch (_: Exception) { }
        }
        val entity = BackupEntity(id, serverId, out.absolutePath, out.length(), System.currentTimeMillis())
        dao.insert(entity)
        entity
    }

    suspend fun restore(b: BackupEntity, onProgress: (Int) -> Unit = {}) = withContext(Dispatchers.IO) {
        val s = app.serverRepository.get(b.serverId) ?: throw ServerException("Server asal backup sudah dihapus.")
        if (app.serverManager.isRunning(s.id)) throw ServerException("Hentikan server sebelum restore.")
        val dir = File(s.directory)
        val tmp = File(dir.parentFile, "${dir.name}.restore-tmp")
        val old = File(dir.parentFile, "${dir.name}.old")
        tmp.deleteRecursively(); old.deleteRecursively()
        try {
            ZipExtractor.extract(File(b.filePath), tmp, onProgress)
            if (!dir.renameTo(old)) throw ServerException("Gagal menyiapkan restore (direktori lama tidak dapat dipindah).")
            if (!tmp.renameTo(dir)) {
                old.renameTo(dir) // rollback
                throw ServerException("Gagal menerapkan restore; data lama dikembalikan.")
            }
            old.deleteRecursively()
        } catch (e: Exception) {
            tmp.deleteRecursively(); throw e
        }
    }

    suspend fun delete(backup: BackupEntity) = withContext(Dispatchers.IO) {
        File(backup.filePath).delete(); dao.delete(backup.id)
    }

    suspend fun deleteAllFor(serverId: String) = withContext(Dispatchers.IO) {
        dao.observeForServer(serverId).first().forEach { dao.delete(it.id) }
        backupDir(serverId).deleteRecursively()
    }

    suspend fun export(context: Context, backup: BackupEntity, uri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(uri)?.use { out -> File(backup.filePath).inputStream().use { it.copyTo(out) } }
            ?: throw java.io.IOException("Tidak dapat menulis ke tujuan.")
    }
}
