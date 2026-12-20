package com.minehosting.xeldev.id.server

import com.minehosting.xeldev.id.console.ConsoleBuffer
import com.minehosting.xeldev.id.console.Severity
import java.io.BufferedWriter
import java.util.concurrent.TimeUnit

/** Pembungkus satu proses server: stdout/stderr -> console, stdin untuk command. */
class ServerProcess(
    val serverId: String,
    private val process: Process,
    private val console: ConsoleBuffer,
    private val onLine: (String) -> Unit,
    onExit: (Int) -> Unit
) {
    val startedAt: Long = System.currentTimeMillis()
    private val stdin: BufferedWriter = process.outputStream.bufferedWriter()

    /** PID proses PRoot (bukan Java). Null bila tidak dapat diperoleh. */
    val pid: Long? = readPid(process)

    init {
        fun pump(stream: java.io.InputStream, sev: Severity?) = Thread {
            try {
                stream.bufferedReader().forEachLine { l -> console.append(l, if (sev == Severity.ERROR && l.isNotBlank()) null else sev); onLine(l) }
            } catch (_: Exception) { }
        }.apply { isDaemon = true; start() }
        val t1 = pump(process.inputStream, null)
        val t2 = pump(process.errorStream, null)
        Thread {
            val code = process.waitFor()
            t1.join(2000); t2.join(2000)
            onExit(code)
        }.apply { isDaemon = true; start() }
    }

    val isAlive: Boolean get() = process.isAlive

    @Synchronized fun sendCommand(line: String) {
        if (!process.isAlive) throw ServerException("Server tidak sedang berjalan.")
        console.append("> $line", Severity.INPUT)
        stdin.write(line); stdin.newLine(); stdin.flush()
    }

    fun waitFor(seconds: Long): Boolean = process.waitFor(seconds, TimeUnit.SECONDS)
    fun destroy() = process.destroy()
    fun destroyForcibly() { process.destroyForcibly() }
}

/** PID lewat refleksi (Process.pid() tidak tersedia di android.jar); null bila tidak terbaca. */
private fun readPid(process: Process): Long? {
    try {
        val m = process.javaClass.getMethod("pid")
        (m.invoke(process) as? Number)?.let { return it.toLong() }
    } catch (_: Throwable) { }
    try {
        val f = process.javaClass.getDeclaredField("pid")
        f.isAccessible = true
        (f.get(process) as? Number)?.let { return it.toLong() }
    } catch (_: Throwable) { }
    return null
}
