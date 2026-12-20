package com.minehosting.xeldev.id.runtime

import android.content.Context
import com.minehosting.xeldev.id.core.common.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Java dari Eclipse Temurin (API resmi Adoptium), disimpan di luar rootfs dan di-bind ke /opt/java. */
class JavaManager(private val context: Context) {
    private val root get() = File(context.filesDir, "runtime/java")
    private val downloads get() = File(context.filesDir, "runtime/downloads")

    fun dir(version: Int) = File(root, "jdk-$version")
    fun isInstalled(version: Int) = File(dir(version), "bin/java").exists()
    fun installedVersions(): List<Int> = JavaVersionSelector.SUPPORTED.filter { isInstalled(it) }

    suspend fun install(version: Int, onProgress: (percent: Int, speed: Long?, message: String) -> Unit = { _, _, _ -> }) {
        if (version !in JavaVersionSelector.SUPPORTED) throw AppException("Java $version tidak didukung.")
        if (isInstalled(version)) return
        onProgress(0, null, "Mencari Java $version…")
        val pkg = withContext(Dispatchers.IO) {
            val url = "https://api.adoptium.net/v3/assets/latest/$version/hotspot" +
                "?architecture=aarch64&image_type=jre&os=linux&vendor=eclipse"
            val arr = Http.getJsonArray(url)
            if (arr.length() == 0) throw AppException("Java $version (aarch64) tidak tersedia dari Adoptium.")
            arr.getJSONObject(0).getJSONObject("binary").getJSONObject("package")
        }
        val link = pkg.getString("link")
        val sha = pkg.optString("checksum").takeIf { it.isNotBlank() }
            ?: throw AppException("Adoptium tidak menyertakan checksum untuk Java $version.")
        val archive = File(downloads, pkg.optString("name", "temurin-$version.tar.gz"))
        Http.download(link, archive, Checksum.sha256(sha)) { p ->
            onProgress(p.percent, p.speedBps, "Mengunduh Java $version…")
        }
        onProgress(0, null, "Mengekstrak Java $version…")
        withContext(Dispatchers.IO) {
            val tmp = File(root, "jdk-$version.tmp")
            tmp.deleteRecursively()
            ArchiveExtractor.extractTar(archive, tmp, strip = 1) { onProgress(it, null, "Mengekstrak Java $version…") }
            val target = dir(version)
            target.deleteRecursively()
            root.mkdirs()
            if (!tmp.renameTo(target)) throw AppException("Gagal memasang Java $version.")
            File(target, "bin/java").setExecutable(true, false)
            archive.delete()
        }
    }

    fun remove(version: Int, inUseBy: List<String>) {
        if (inUseBy.isNotEmpty()) throw AppException("Java $version dipakai server: ${inUseBy.joinToString()}.")
        dir(version).deleteRecursively()
    }
}
