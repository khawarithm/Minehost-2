package com.minehosting.xeldev.id.server

import com.minehosting.xeldev.id.MinehostApplication
import com.minehosting.xeldev.id.console.Severity
import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.database.ServerEntity
import com.minehosting.xeldev.id.core.model.ServerStatus
import com.minehosting.xeldev.id.runtime.RuntimeState
import com.minehosting.xeldev.id.server.installer.LaunchSpecStore
import com.minehosting.xeldev.id.service.ServiceStarter
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.ConcurrentHashMap

class ServerManager(private val app: MinehostApplication) {
    private val repo get() = app.serverRepository
    private val processes = ConcurrentHashMap<String, ServerProcess>()
    private val stopping = ConcurrentHashMap.newKeySet<String>()
    private val locks = ConcurrentHashMap<String, Mutex>()

    private val _live = MutableStateFlow<Map<String, ServerLiveInfo>>(emptyMap())
    val live: StateFlow<Map<String, ServerLiveInfo>> = _live.asStateFlow()
    private val _busy = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Pesan operasi yang sedang berjalan (instalasi, dll) per server. */
    val busy: StateFlow<Map<String, String>> = _busy.asStateFlow()
    private val _active = MutableStateFlow(0)
    val activeCount: StateFlow<Int> = _active.asStateFlow()

    private fun lock(id: String) = locks.getOrPut(id) { Mutex() }
    private fun setBusy(id: String, msg: String?) = _busy.update { if (msg == null) it - id else it + (id to msg) }
    private fun updateActive() { _active.value = processes.size }

    fun isRunning(id: String) = processes[id]?.isAlive == true
    fun process(id: String): ServerProcess? = processes[id]
    fun isInstalled(server: ServerEntity) = LaunchSpecStore.exists(File(server.directory))

    /** Rekonsiliasi status DB dengan proses sebenarnya (dipanggil saat aplikasi start). */
    suspend fun reconcile() {
        val all = repo.observeAll().first()
        for (s in all) {
            val st = ServerStatus.valueOf(s.status)
            if (st.isActive && !isRunning(s.id)) {
                repo.setStatus(s.id, ServerStatus.CRASHED, null, stopped = System.currentTimeMillis())
            }
        }
    }

    suspend fun install(id: String, eulaAccepted: Boolean) {
        if (!eulaAccepted) throw ServerException("EULA Minecraft harus disetujui untuk menginstal server.")
        lock(id).withLock {
            val s = repo.get(id) ?: throw ServerException("Server tidak ditemukan.")
            if (isRunning(id)) throw ServerException("Hentikan server sebelum menginstal ulang.")
            requireRuntime()
            try {
                setBusy(id, "Memulai instalasi…")
                File(s.directory, "eula.txt").writeText("# Disetujui pengguna melalui Minehost\neula=true\n")
                app.serverInstaller.install(s) { msg -> setBusy(id, msg); app.consoleHub.get(id).append("[Install] $msg", Severity.SYSTEM) }
            } finally { setBusy(id, null) }
        }
    }

    private fun requireRuntime() {
        if (app.runtimeManager.state.value != RuntimeState.Installed)
            throw ServerException("Runtime belum terpasang. Selesaikan Setup Runtime terlebih dahulu.")
        if (!app.prootManager.isAvailable()) throw ServerException("Binary PRoot tidak ada di APK ini.")
    }

    private fun portFree(port: Int): Boolean = try {
        ServerSocket().use { it.reuseAddress = true; it.bind(InetSocketAddress(port)); true }
    } catch (_: Exception) { false }

    suspend fun start(id: String) {
        lock(id).withLock {
            val s = repo.get(id) ?: throw ServerException("Server tidak ditemukan.")
            if (isRunning(id)) throw ServerException("Server sudah berjalan.")
            requireRuntime()
            val dir = File(s.directory)
            val spec = LaunchSpecStore.load(dir) ?: throw ServerException("Server belum diinstal. Tekan Install terlebih dahulu.")
            if (!File(dir, "eula.txt").readTextOrEmpty().contains("eula=true"))
                throw ServerException("EULA belum disetujui. Jalankan Install untuk menyetujui EULA.")
            val others = repo.observeAll().first().filter { it.id != id && isRunning(it.id) }
            if (others.any { it.port == s.port }) throw ServerException("Port ${s.port} dipakai server lain yang sedang berjalan.")
            if (!withContext(Dispatchers.IO) { portFree(s.port) }) throw ServerException("Port ${s.port} sedang dipakai aplikasi lain.")

            if (!app.javaManager.isInstalled(s.javaVersion)) {
                try {
                    setBusy(id, "Memasang Java ${s.javaVersion}…")
                    app.javaManager.install(s.javaVersion) { p, _, m -> setBusy(id, "$m $p%") }
                } finally { setBusy(id, null) }
            }
            withContext(Dispatchers.IO) { PropertiesFile.set(File(dir, "server.properties"), "server-port", s.port.toString()) }

            val xms = minOf(s.ramMb, 512)
            val cmd = listOf(
                "/opt/java/bin/java", "-Xms${xms}M", "-Xmx${s.ramMb}M", "-XX:+UseSerialGC",
                "-Dfile.encoding=UTF-8", "-Djava.io.tmpdir=/tmp"
            ) + spec.args
            val pb = app.prootManager.newProcess(
                cmd,
                binds = listOf(dir to "/srv/server", app.javaManager.dir(s.javaVersion) to "/opt/java"),
                workDir = "/srv/server",
                env = mapOf("JAVA_HOME" to "/opt/java")
            )
            val console = app.consoleHub.get(id)
            console.append("[Minehost] Memulai ${s.name} (Java ${s.javaVersion}, ${s.ramMb} MB, port ${s.port})", Severity.SYSTEM)
            _live.update { it + (id to ServerLiveInfo(maxPlayers = readMaxPlayers(dir))) }
            repo.setStatus(id, ServerStatus.STARTING, null, started = System.currentTimeMillis())

            val proc = try {
                pb.start()
            } catch (e: Exception) {
                repo.setStatus(id, ServerStatus.CRASHED, null, stopped = System.currentTimeMillis())
                throw ServerException("Gagal menjalankan proses server.", e.stackTraceToString())
            }
            val sp = ServerProcess(id, proc, console, onLine = { line -> onServerLine(id, line) }, onExit = { code -> handleExit(id, code) })
            processes[id] = sp
            updateActive()
            repo.setStatus(id, ServerStatus.STARTING, sp.pid?.toInt())
            ServiceStarter.start(app)
        }
    }

    private fun File.readTextOrEmpty() = if (exists()) readText() else ""

    private fun readMaxPlayers(dir: File): Int? = PropertiesFile.get(File(dir, "server.properties"), "max-players")?.toIntOrNull()

    private fun onServerLine(id: String, line: String) {
        val before = _live.value[id] ?: ServerLiveInfo()
        val after = LiveInfoParser.apply(before, line)
        if (after != before) _live.update { it + (id to after) }
        if (!before.ready && after.ready) {
            app.appScope.launch { repo.setStatus(id, ServerStatus.RUNNING, processes[id]?.pid?.toInt()) }
        }
    }

    private fun handleExit(id: String, code: Int) {
        val wasRequested = stopping.remove(id)
        processes.remove(id)
        updateActive()
        _live.update { it - id }
        val st = if (wasRequested || code == 0) ServerStatus.STOPPED else ServerStatus.CRASHED
        app.consoleHub.get(id).append(
            "[Minehost] Proses berakhir dengan kode $code (${if (st == ServerStatus.CRASHED) "crash/tidak terduga" else "berhenti normal"})",
            if (st == ServerStatus.CRASHED) Severity.ERROR else Severity.SYSTEM
        )
        app.appScope.launch { repo.setStatus(id, st, null, stopped = System.currentTimeMillis()) }
    }

    fun sendCommand(id: String, command: String) {
        val sp = processes[id] ?: throw ServerException("Server tidak sedang berjalan.")
        val c = command.trim()
        if (c.isEmpty()) return
        sp.sendCommand(c) // dikirim ke stdin proses Java, bukan ke shell Android
    }

    /** Graceful: kirim "stop", tunggu 45 dtk, baru terminate; force kill sebagai opsi terakhir. */
    suspend fun stop(id: String) {
        val sp = processes[id] ?: return
        stopping.add(id)
        repo.setStatus(id, ServerStatus.STOPPING, sp.pid?.toInt())
        try { sp.sendCommand("stop") } catch (_: Exception) { }
        val exited = withContext(Dispatchers.IO) { sp.waitFor(45) }
        if (!exited) {
            app.consoleHub.get(id).append("[Minehost] Graceful shutdown timeout; menghentikan paksa…", Severity.WARN)
            sp.destroy()
            if (!withContext(Dispatchers.IO) { sp.waitFor(10) }) sp.destroyForcibly()
        }
    }

    suspend fun forceStop(id: String) {
        val sp = processes[id] ?: return
        stopping.add(id)
        app.consoleHub.get(id).append("[Minehost] Force stop diminta pengguna.", Severity.WARN)
        sp.destroyForcibly()
    }

    suspend fun restart(id: String) {
        stop(id)
        var waited = 0
        while (processes.containsKey(id) && waited < 100) { delay(200); waited++ }
        start(id)
    }

    suspend fun stopAll() = coroutineScope { processes.keys.toList().map { async { stop(it) } }.awaitAll() }

    suspend fun delete(id: String) {
        if (isRunning(id)) throw ServerException("Hentikan server sebelum menghapus.")
        lock(id).withLock {
            repo.delete(id)
            app.consoleHub.remove(id)
            app.backupManager.deleteAllFor(id)
            _live.update { it - id }
        }
    }

    suspend fun rename(id: String, name: String) = repo.rename(id, name)

    suspend fun duplicate(id: String) {
        if (isRunning(id)) throw ServerException("Hentikan server sebelum menduplikasi.")
        repo.duplicate(id)
    }

    suspend fun updateSettings(id: String, ramMb: Int, port: Int, java: Int) {
        if (isRunning(id)) throw ServerException("Hentikan server sebelum mengubah pengaturan.")
        repo.updateSettings(id, ramMb, port, java)
    }
}
