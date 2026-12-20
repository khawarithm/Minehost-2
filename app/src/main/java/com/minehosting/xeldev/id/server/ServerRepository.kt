package com.minehosting.xeldev.id.server

import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.database.ServerDao
import com.minehosting.xeldev.id.core.database.ServerEntity
import com.minehosting.xeldev.id.core.model.ServerStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class ServerException(message: String, details: String? = null) : AppException(message, details)

class ServerRepository(private val dao: ServerDao, private val serversRoot: File) {

    fun observeAll(): Flow<List<ServerEntity>> = dao.observeAll()
    suspend fun get(id: String): ServerEntity? = dao.get(id)
    suspend fun update(entity: ServerEntity) = dao.update(entity)

    suspend fun nextFreePort(start: Int = 25565): Int {
        val used = dao.usedPorts().toSet()
        var p = start
        while (p in used) p++
        return p
    }

    private fun validateCommon(name: String, ramMb: Int) {
        if (name.isEmpty() || name.length > 40) throw ServerException("Nama server harus 1–40 karakter.")
        if (ramMb < 512) throw ServerException("RAM minimal 512 MB.")
    }

    private fun resolveJava(mcVersion: String, requested: Int?): Int {
        val required = JavaVersionSelector.requiredJava(mcVersion)
            ?: throw ServerException("Versi Minecraft '$mcVersion' tidak valid atau membutuhkan Java yang belum didukung (minimal 1.17).")
        if (requested == null) return required
        if (requested !in JavaVersionSelector.SUPPORTED || requested < required)
            throw ServerException("Versi $mcVersion membutuhkan minimal Java $required.")
        return requested
    }

    suspend fun create(config: ServerConfig): ServerEntity = withContext(Dispatchers.IO) {
        val name = config.name.trim()
        validateCommon(name, config.ramMb)
        val java = resolveJava(config.mcVersion.trim(), config.javaVersion)
        val check = PortValidator.validate(config.port, dao.usedPorts().toSet())
        if (check is PortCheck.Invalid) throw ServerException(check.reason)

        val id = UUID.randomUUID().toString()
        val dir = File(serversRoot, id)
        if (!dir.mkdirs()) throw ServerException("Gagal membuat direktori server.")
        val entity = ServerEntity(
            id = id, name = name, software = config.software.name, mcVersion = config.mcVersion.trim(),
            javaVersion = java, ramMb = config.ramMb, port = config.port, directory = dir.absolutePath,
            status = ServerStatus.STOPPED.name, pid = null,
            createdAt = System.currentTimeMillis(), lastStartAt = null, lastStopAt = null
        )
        try { dao.insert(entity) } catch (e: Exception) { dir.deleteRecursively(); throw e }
        entity
    }

    /** Ubah RAM/port/Java. Hanya untuk server yang berhenti (dijaga oleh ServerManager). */
    suspend fun updateSettings(id: String, ramMb: Int, port: Int, javaVersion: Int) = withContext(Dispatchers.IO) {
        val s = dao.get(id) ?: throw ServerException("Server tidak ditemukan.")
        if (ramMb < 512) throw ServerException("RAM minimal 512 MB.")
        val used = dao.usedPorts().toMutableList().also { it.remove(s.port) }.toSet()
        val check = PortValidator.validate(port, used)
        if (check is PortCheck.Invalid) throw ServerException(check.reason)
        resolveJava(s.mcVersion, javaVersion)
        dao.update(s.copy(ramMb = ramMb, port = port, javaVersion = javaVersion))
    }

    suspend fun rename(id: String, newName: String) {
        val n = newName.trim()
        validateCommon(n, 512)
        val s = dao.get(id) ?: throw ServerException("Server tidak ditemukan.")
        dao.update(s.copy(name = n))
    }

    suspend fun duplicate(id: String): ServerEntity = withContext(Dispatchers.IO) {
        val s = dao.get(id) ?: throw ServerException("Server tidak ditemukan.")
        val newId = UUID.randomUUID().toString()
        val newDir = File(serversRoot, newId)
        File(s.directory).copyRecursively(newDir, overwrite = false)
        val copy = s.copy(
            id = newId, name = (s.name + " (salinan)").take(40), port = nextFreePort(s.port + 1),
            directory = newDir.absolutePath, status = ServerStatus.STOPPED.name, pid = null,
            createdAt = System.currentTimeMillis(), lastStartAt = null, lastStopAt = null
        )
        try { dao.insert(copy) } catch (e: Exception) { newDir.deleteRecursively(); throw e }
        copy
    }

    suspend fun setStatus(id: String, status: ServerStatus, pid: Int? = null, started: Long? = null, stopped: Long? = null) {
        val s = dao.get(id) ?: return
        dao.update(
            s.copy(
                status = status.name, pid = pid,
                lastStartAt = started ?: s.lastStartAt, lastStopAt = stopped ?: s.lastStopAt
            )
        )
    }

    /** Menolak jika server aktif; pemanggil (ServerManager) juga memeriksa proses sebenarnya. */
    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val s = dao.get(id) ?: return@withContext
        if (ServerStatus.valueOf(s.status).isActive) throw ServerException("Hentikan server sebelum menghapus.")
        File(s.directory).deleteRecursively()
        dao.delete(id)
    }
}
