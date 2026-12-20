package com.minehosting.xeldev.id.runtime

import android.content.Context
import android.os.Build
import android.os.StatFs
import com.minehosting.xeldev.id.core.common.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File

class RuntimeManager(private val context: Context) {
    val runtimeDir: File get() = File(context.filesDir, "runtime")
    val rootfsDir: File get() = File(runtimeDir, "rootfs")
    private val downloadsDir: File get() = File(runtimeDir, "downloads")

    private val _setup = MutableStateFlow(SetupUiState())
    val setup: StateFlow<SetupUiState> = _setup.asStateFlow()
    private val _state = MutableStateFlow<RuntimeState>(computeState())
    val state: StateFlow<RuntimeState> = _state.asStateFlow()

    private fun computeState(): RuntimeState =
        if (isRootfsValid()) RuntimeState.Installed else RuntimeState.NotInstalled

    fun refreshState() { _state.value = computeState() }

    fun isRootfsValid(): Boolean =
        File(rootfsDir, RuntimeManifest.ROOTFS_MARKER).exists() && File(rootfsDir, "usr/bin/env").exists()

    fun checkDevice(): DeviceCompatibility {
        val abis = Build.SUPPORTED_ABIS.toList()
        runtimeDir.mkdirs()
        val free = StatFs(context.filesDir.absolutePath).availableBytes
        return DeviceCompatibility("arm64-v8a" in abis, abis, free, free >= MIN_FREE_BYTES)
    }

    fun resetSetupUi() { _setup.value = SetupUiState() }

    private fun step(s: SetupStep, msg: String, pct: Int = 0, speed: Long? = null) {
        _setup.update { it.copy(step = s, message = msg, percent = pct, speedBps = speed) }
    }

    suspend fun runSetup(java: JavaManager, proot: ProotManager, javaVersion: Int) {
        if (_setup.value.running) return
        _setup.update { it.copy(running = true, error = null) }
        try {
            step(SetupStep.COMPAT, "Memeriksa perangkat…")
            val c = checkDevice()
            if (!c.supportsArm64) throw AppException("Perangkat tidak kompatibel: dibutuhkan arm64-v8a (ABI perangkat: ${c.abis.joinToString()}).")
            if (!proot.isAvailable()) throw AppException(
                "Binary PRoot tidak ada di APK ini. Langkah build PRoot di GitHub Actions belum berhasil; lihat native/README.md."
            )
            step(SetupStep.STORAGE, "Memeriksa ruang penyimpanan…")
            if (!c.enoughStorage) throw AppException(
                "Ruang kosong tidak cukup. Tersedia ${c.freeBytes / 1024 / 1024} MB, dibutuhkan minimal ${MIN_FREE_BYTES / 1024 / 1024} MB."
            )

            if (!isRootfsValid()) {
                val archive = File(downloadsDir, "debian-rootfs.tar.xz")
                val checksum = resolveChecksum()
                step(SetupStep.DOWNLOAD, "Mengunduh ${RuntimeManifest.DEBIAN_LABEL}…")
                Http.download(RuntimeManifest.ROOTFS_URL, archive, checksum) { p ->
                    step(SetupStep.DOWNLOAD, "Mengunduh ${RuntimeManifest.DEBIAN_LABEL}…", p.percent, p.speedBps)
                }
                step(SetupStep.EXTRACT, "Mengekstrak Debian…")
                withContext(Dispatchers.IO) {
                    val tmp = File(runtimeDir, "rootfs.tmp")
                    tmp.deleteRecursively()
                    ArchiveExtractor.extractTar(archive, tmp) { pct -> step(SetupStep.EXTRACT, "Mengekstrak Debian…", pct) }
                    File(tmp, RuntimeManifest.ROOTFS_MARKER).writeText("ok")
                    rootfsDir.deleteRecursively()
                    if (!tmp.renameTo(rootfsDir)) throw AppException("Gagal memindahkan rootfs ke lokasi akhir.")
                    prepareRootfs()
                }
            }

            if (!java.isInstalled(javaVersion)) {
                step(SetupStep.JAVA, "Menyiapkan Java $javaVersion…")
                java.install(javaVersion) { pct, speed, msg -> step(SetupStep.JAVA, msg, pct, speed) }
            }

            step(SetupStep.VERIFY, "Memverifikasi runtime…", 50)
            val res = proot.run(
                listOf("/opt/java/bin/java", "-version"),
                binds = listOf(java.dir(javaVersion) to "/opt/java"), timeoutSec = 90
            )
            if (res.exitCode != 0) throw AppException(
                "Verifikasi gagal: Java tidak dapat dijalankan di dalam Debian (exit ${res.exitCode}).",
                details = res.output
            )
            File(downloadsDir, "debian-rootfs.tar.xz").delete()
            refreshState()
            step(SetupStep.DONE, "Setup selesai.", 100)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _setup.update { it.copy(error = e.toUiError()) }
        } finally {
            _setup.update { it.copy(running = false) }
            refreshState()
        }
    }

    private suspend fun resolveChecksum(): Checksum {
        RuntimeManifest.PINNED_SHA256?.let { return Checksum.sha256(it) }
        val text = withContext(Dispatchers.IO) { Http.getString(RuntimeManifest.ROOTFS_SHA256_URL) }
        val hex = Regex("[0-9a-fA-F]{64}").find(text)?.value
            ?: throw AppException("Berkas checksum rootfs tidak berisi SHA-256 yang valid.")
        return Checksum.sha256(hex)
    }

    private fun prepareRootfs() {
        for (d in listOf("tmp", "srv/server", "opt/java", "opt/tools", "root", "etc")) File(rootfsDir, d).mkdirs()
        File(rootfsDir, "tmp").apply { setReadable(true, false); setWritable(true, false); setExecutable(true, false) }
        File(rootfsDir, "etc/resolv.conf").apply { delete(); writeText("nameserver 8.8.8.8\nnameserver 1.1.1.1\n") }
        File(rootfsDir, "etc/hosts").writeText("127.0.0.1 localhost\n::1 localhost\n")
    }

    fun health(proot: ProotManager, java: JavaManager): RuntimeHealth {
        val problems = mutableListOf<String>()
        val rootOk = isRootfsValid()
        if (!rootOk) problems += "Rootfs Debian belum terpasang atau rusak."
        if (!proot.isAvailable()) problems += "Binary PRoot tidak ada di APK."
        val jv = java.installedVersions()
        if (jv.isEmpty()) problems += "Belum ada Java terpasang."
        return RuntimeHealth(rootOk, proot.isAvailable(), jv, problems)
    }

    /** Hapus rootfs (server dan Java tetap) lalu setup ulang. */
    fun repairWipeRootfs() { rootfsDir.deleteRecursively(); File(runtimeDir, "rootfs.tmp").deleteRecursively(); refreshState() }

    /** Hapus seluruh runtime (rootfs, Java, unduhan). Direktori server TIDAK disentuh. */
    fun reset() { runtimeDir.deleteRecursively(); refreshState(); resetSetupUi() }

    companion object { const val MIN_FREE_BYTES = 2L * 1024 * 1024 * 1024 }
}
