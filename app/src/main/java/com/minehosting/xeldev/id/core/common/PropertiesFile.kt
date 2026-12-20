package com.minehosting.xeldev.id.core.common

import java.io.File

/** Pengubah sederhana server.properties yang mempertahankan komentar dan urutan baris. */
object PropertiesFile {
    fun get(file: File, key: String): String? {
        if (!file.exists()) return null
        return file.readLines().firstOrNull { it.startsWith("$key=") }?.substringAfter('=')?.trim()
    }

    fun set(file: File, key: String, value: String) {
        val lines = if (file.exists()) file.readLines().toMutableList() else mutableListOf()
        val idx = lines.indexOfFirst { it.startsWith("$key=") }
        if (idx >= 0) lines[idx] = "$key=$value" else lines.add("$key=$value")
        file.parentFile?.mkdirs()
        file.writeText(lines.joinToString("\n") + "\n")
    }
}
