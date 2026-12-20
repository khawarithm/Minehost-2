package com.minehosting.xeldev.id.tunnel

import com.minehosting.xeldev.id.MinehostApplication
import com.minehosting.xeldev.id.console.SeverityDetector
import com.minehosting.xeldev.id.core.common.*
import kotlinx.coroutines.*
import java.io.File

object BoreOutput {
    private val re = Regex("listening at ([A-Za-z0-9.\\-]+):(\\d+)")
    fun parseEndpoint(line: String): TunnelSession? =
        re.find(SeverityDetector.strip(line))?.let { TunnelSession(it.groupValues[1], it.groupValues[2].toInt()) }
}

/**
 * Tunnel TCP memakai bore (https://github.com/ekzhang/bore) ke relay publik bore.pub.
 * Binary diunduh dari rilis GitHub resmi (aset aarch64-unknown-linux-musl) dan dijalankan di dalam runtime PRoot.
 * Relay bore.pub dikelola pihak ketiga tanpa jaminan layanan; endpoint/port berubah tiap koneksi.
 */
class BoreTunnelProvider(private val app: MinehostApplication, private val relay: String = "bore.pub") : TunnelProvider {
    override val id = "bore"
    override val displayName = "bore ($relay)"
    private var process: Process? = null
    @Volatile private var status: TunnelStatus = TunnelStatus.Disconnected
    private val toolsDir get() = File(app.filesDir, "runtime/tools/bore")

    private suspend fun ensureBinary() {
        val bin = File(toolsDir, "bore")
        if (bin.exists()) return
        val asset = withContext(Dispatchers.IO) {
            val rel = Http.getJson("https://api.github.com/repos/ekzhang/bore/releases/latest")
            val assets = rel.getJSONArray("assets")
            (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.getString("name").contains("aarch64-unknown-linux-musl") && it.getString("name").endsWith(".tar.gz") }
                ?: throw AppException("Rilis bore untuk aarch64 tidak ditemukan.")
        }
        val digest = asset.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }
        val archive = File(app.filesDir, "runtime/downloads/${asset.getString("name")}")
        Http.download(asset.getString("browser_download_url"), archive, digest?.let { Checksum.sha256(it) }) { }
        withContext(Dispatchers.IO) {
            ArchiveExtractor.extractTar(archive, toolsDir)
            val found = toolsDir.walkTopDown().firstOrNull { it.isFile && it.name == "bore" }
                ?: throw AppException("Berkas bore tidak ada di arsip.")
            if (found != bin) { found.copyTo(bin, overwrite = true) }
            bin.setExecutable(true, false)
            archive.delete()
        }
    }

    override suspend fun connect(config: TunnelConfig): TunnelSession {
        if (process?.isAlive == true) throw AppException("Tunnel sudah aktif.")
        status = TunnelStatus.Connecting
        try {
            if (app.runtimeManager.state.value != com.minehosting.xeldev.id.runtime.RuntimeState.Installed)
                throw AppException("Runtime belum terpasang; tunnel dijalankan di dalam runtime.")
            ensureBinary()
            val pb = app.prootManager.newProcess(
                listOf("/opt/tools/bore/bore", "local", config.localPort.toString(), "--to", relay),
                binds = listOf(toolsDir to "/opt/tools/bore")
            ).redirectErrorStream(true)
            val p = withContext(Dispatchers.IO) { pb.start() }
            process = p
            val result = CompletableDeferred<TunnelSession?>()
            val reader = Thread {
                try {
                    p.inputStream.bufferedReader().forEachLine { l ->
                        BoreOutput.parseEndpoint(l)?.let { s ->
                            if (!result.isCompleted) result.complete(s)
                            status = TunnelStatus.Connected(s)
                        }
                    }
                } catch (_: Exception) { }
                if (!result.isCompleted) result.complete(null)
                if (status is TunnelStatus.Connected) status = TunnelStatus.Failed("Tunnel terputus (proses berakhir).")
            }.apply { isDaemon = true; start() }
            val session = withTimeoutOrNull(25_000) { result.await() }
            if (session == null) {
                p.destroyForcibly(); process = null
                throw AppException("Tunnel gagal tersambung ke $relay (tidak ada endpoint diterima dalam 25 detik).")
            }
            reader.name = "bore-reader"
            return session
        } catch (e: Exception) {
            if (e !is CancellationException) status = TunnelStatus.Failed(e.message ?: "Gagal")
            throw e
        }
    }

    override suspend fun disconnect() {
        process?.destroy()
        withContext(Dispatchers.IO) { process?.waitFor(3, java.util.concurrent.TimeUnit.SECONDS) }
        process?.destroyForcibly()
        process = null
        status = TunnelStatus.Disconnected
    }

    override suspend fun getStatus(): TunnelStatus {
        if (status is TunnelStatus.Connected && process?.isAlive != true) status = TunnelStatus.Failed("Tunnel terputus.")
        return status
    }
}
