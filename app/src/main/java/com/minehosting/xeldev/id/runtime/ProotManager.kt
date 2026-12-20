package com.minehosting.xeldev.id.runtime

import android.content.Context
import kotlinx.coroutines.*
import java.io.File

data class ProcResult(val exitCode: Int, val output: String)

/**
 * Pembungkus PRoot. Binary dikemas sebagai libproot.so (dan libproot-loader.so) di jniLibs/arm64-v8a
 * agar dapat dieksekusi dari nativeLibraryDir (menghindari pembatasan exec di direktori data pada Android 10+).
 * Dibangun oleh native/build-proot.sh di CI. Jika berkas tidak ada, isAvailable() = false.
 */
class ProotManager(private val context: Context, private val runtime: RuntimeManager) {
    private val nativeDir get() = File(context.applicationInfo.nativeLibraryDir)
    val prootBinary get() = File(nativeDir, "libproot.so")
    val loaderBinary get() = File(nativeDir, "libproot-loader.so")
    private val tmpDir get() = File(context.filesDir, "runtime/proot-tmp")

    fun isAvailable(): Boolean = prootBinary.exists() && loaderBinary.exists()

    fun newProcess(
        command: List<String>,
        binds: List<Pair<File, String>> = emptyList(),
        workDir: String = "/root",
        env: Map<String, String> = emptyMap()
    ): ProcessBuilder {
        tmpDir.mkdirs()
        val args = mutableListOf(
            prootBinary.absolutePath, "--kill-on-exit", "--link2symlink", "-0",
            "-r", runtime.rootfsDir.absolutePath,
            "-b", "/dev", "-b", "/proc"
        )
        for ((host, guest) in binds) { args += "-b"; args += "${host.absolutePath}:$guest" }
        args += listOf("-w", workDir, "/usr/bin/env", "-i")
        val guestEnv = linkedMapOf(
            "HOME" to "/root", "LANG" to "C.UTF-8", "TMPDIR" to "/tmp",
            "PATH" to "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
        )
        guestEnv.putAll(env)
        for ((k, v) in guestEnv) args += "$k=$v"
        args += command
        val pb = ProcessBuilder(args)
        pb.environment()["PROOT_TMP_DIR"] = tmpDir.absolutePath
        pb.environment()["PROOT_LOADER"] = loaderBinary.absolutePath
        pb.environment()["LD_LIBRARY_PATH"] = nativeDir.absolutePath // libtalloc.so
        pb.environment()["PROOT_NO_SECCOMP"] = "1" // lebih kompatibel di berbagai perangkat Android
        return pb
    }

    suspend fun run(
        command: List<String>,
        binds: List<Pair<File, String>> = emptyList(),
        workDir: String = "/root",
        env: Map<String, String> = emptyMap(),
        timeoutSec: Long = 120,
        onLine: (String) -> Unit = {}
    ): ProcResult = withContext(Dispatchers.IO) {
        if (!isAvailable()) throw com.minehosting.xeldev.id.core.common.AppException(
            "Binary PRoot tidak ditemukan di APK. Build PRoot di CI (native/build-proot.sh) belum berhasil."
        )
        val p = newProcess(command, binds, workDir, env).redirectErrorStream(true).start()
        val job = currentCoroutineContext()[Job]
        job?.invokeOnCompletion { if (it != null) p.destroyForcibly() }
        val watchdog = launch { delay(timeoutSec * 1000); p.destroyForcibly() }
        val sb = StringBuilder()
        try {
            p.inputStream.bufferedReader().forEachLine { sb.appendLine(it); onLine(it) }
            ProcResult(p.waitFor(), sb.toString())
        } finally {
            watchdog.cancel()
            if (p.isAlive) p.destroyForcibly()
        }
    }
}
