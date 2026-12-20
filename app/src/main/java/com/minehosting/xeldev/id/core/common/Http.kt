package com.minehosting.xeldev.id.core.common

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class DownloadProgress(val downloaded: Long, val total: Long, val speedBps: Long) {
    val percent: Int get() = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
}

class HttpStatusException(val code: Int, url: String) : IOException("HTTP $code untuk $url")

object Http {
    private const val UA = "Minehost/0.1 (Android; +https://github.com)"

    /** Membuka koneksi, mengikuti redirect (termasuk http->https) secara manual. */
    private fun open(url: String, rangeFrom: Long = 0): HttpURLConnection {
        var current = url
        for (i in 0 until 8) {
            val c = URL(current).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("User-Agent", UA)
            if (rangeFrom > 0) c.setRequestProperty("Range", "bytes=$rangeFrom-")
            val code = c.responseCode
            if (code in 300..399 && code != 304) {
                val loc = c.getHeaderField("Location") ?: throw IOException("Redirect tanpa Location dari $current")
                current = URL(URL(current), loc).toString()
                c.disconnect()
                continue
            }
            return c
        }
        throw IOException("Terlalu banyak redirect: $url")
    }

    fun getString(url: String): String {
        val c = open(url)
        try {
            if (c.responseCode !in 200..299) throw HttpStatusException(c.responseCode, url)
            return c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }

    fun getJson(url: String): JSONObject = JSONObject(getString(url))
    fun getJsonArray(url: String): JSONArray = JSONArray(getString(url))

    /** Unduh dengan resume (.part), verifikasi checksum, lalu rename atomik. */
    suspend fun download(
        url: String,
        dest: File,
        checksum: Checksum?,
        onProgress: (DownloadProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
        if (checksum != null && Hashing.matches(dest, checksum)) {
            onProgress(DownloadProgress(dest.length(), dest.length(), 0))
            return@withContext
        }
        dest.parentFile?.mkdirs()
        val part = File(dest.path + ".part")
        val existing = if (part.exists()) part.length() else 0L
        val c = open(url, existing)
        try {
            val code = c.responseCode
            val append: Boolean
            val total: Long
            when (code) {
                206 -> { append = true; total = if (c.contentLengthLong >= 0) existing + c.contentLengthLong else -1 }
                200 -> { append = false; total = c.contentLengthLong }
                416 -> { part.delete(); throw IOException("Server menolak resume; coba lagi untuk mengunduh ulang.") }
                else -> throw HttpStatusException(code, url)
            }
            var downloaded = if (append) existing else 0L
            var lastTime = System.currentTimeMillis()
            var lastBytes = downloaded
            var speed = 0L
            FileOutputStream(part, append).use { out ->
                c.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        downloaded += n
                        val now = System.currentTimeMillis()
                        if (now - lastTime >= 500) {
                            speed = (downloaded - lastBytes) * 1000 / (now - lastTime)
                            lastTime = now; lastBytes = downloaded
                            onProgress(DownloadProgress(downloaded, total, speed))
                        }
                    }
                }
            }
            if (total > 0 && part.length() != total) throw IOException("Unduhan tidak lengkap (${part.length()} dari $total byte).")
            if (checksum != null && !Hashing.matches(part, checksum)) {
                part.delete()
                throw AppException("Checksum ${checksum.algorithm} tidak cocok; berkas dibuang untuk keamanan.")
            }
            if (dest.exists()) dest.delete()
            if (!part.renameTo(dest)) throw IOException("Gagal memindahkan hasil unduhan.")
            onProgress(DownloadProgress(dest.length(), dest.length(), speed))
        } finally {
            c.disconnect()
        }
    }
}
