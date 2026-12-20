package com.minehosting.xeldev.id.console

import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import java.io.File
import java.io.FileWriter

enum class Severity { INFO, WARN, ERROR, SYSTEM, INPUT, UNKNOWN }

data class LogLine(val time: Long, val text: String, val severity: Severity)

object SeverityDetector {
    private val ansi = Regex("\u001B\\[[0-9;]*[A-Za-z]")
    fun strip(s: String) = ansi.replace(s, "")
    fun detect(text: String): Severity = when {
        text.contains("/ERROR]") || text.contains(" ERROR]") || text.contains("Exception") || text.contains("FATAL") -> Severity.ERROR
        text.contains("/WARN]") || text.contains(" WARN]") -> Severity.WARN
        text.contains("/INFO]") || text.contains(" INFO]") -> Severity.INFO
        else -> Severity.UNKNOWN
    }
}

/** Buffer console per server: ring buffer di memori + berkas log dengan rotasi (tidak masuk database). */
class ConsoleBuffer(private val logDir: File) {
    private val ring = ArrayDeque<LogLine>()
    private val maxLines = 5000
    private val maxFileBytes = 2L * 1024 * 1024
    private val keepFiles = 3
    private var writer: FileWriter? = null
    private val _flow = MutableSharedFlow<LogLine>(extraBufferCapacity = 4096, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    val flow: SharedFlow<LogLine> = _flow

    init { logDir.mkdirs() }

    @Synchronized fun snapshot(): List<LogLine> = ring.toList()

    @Synchronized fun append(raw: String, severity: Severity? = null) {
        val text = SeverityDetector.strip(raw)
        val line = LogLine(System.currentTimeMillis(), text, severity ?: SeverityDetector.detect(text))
        ring.addLast(line)
        while (ring.size > maxLines) ring.removeFirst()
        writeToFile(line)
        _flow.tryEmit(line)
    }

    @Synchronized fun clearDisplay() { ring.clear() }

    private fun writeToFile(line: LogLine) {
        try {
            val f = File(logDir, "console.log")
            if (f.length() > maxFileBytes) rotate()
            if (writer == null) writer = FileWriter(f, true)
            writer!!.write("${line.time} ${line.text}\n")
            writer!!.flush()
        } catch (_: Exception) { /* logging ke berkas tidak boleh menghentikan server */ }
    }

    private fun rotate() {
        writer?.close(); writer = null
        File(logDir, "console.log.$keepFiles").delete()
        for (i in keepFiles - 1 downTo 1) File(logDir, "console.log.$i").renameTo(File(logDir, "console.log.${i + 1}"))
        File(logDir, "console.log").renameTo(File(logDir, "console.log.1"))
    }

    @Synchronized fun fullText(): String = ring.joinToString("\n") { it.text }
}

class ConsoleHub(private val root: File) {
    private val buffers = HashMap<String, ConsoleBuffer>()
    @Synchronized fun get(serverId: String): ConsoleBuffer =
        buffers.getOrPut(serverId) { ConsoleBuffer(File(root, serverId)) }
    @Synchronized fun remove(serverId: String) { buffers.remove(serverId); File(root, serverId).deleteRecursively() }
}
