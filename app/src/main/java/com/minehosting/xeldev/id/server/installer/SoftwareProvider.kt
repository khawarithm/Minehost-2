package com.minehosting.xeldev.id.server.installer

import com.minehosting.xeldev.id.core.common.DownloadProgress
import com.minehosting.xeldev.id.core.model.ServerSoftware
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Argumen Java setelah flag memori, mis. ["-jar","server.jar","nogui"]. */
data class LaunchSpec(val args: List<String>)

object LaunchSpecStore {
    private fun file(dir: File) = File(dir, ".minehost/launch.json")
    fun exists(dir: File) = file(dir).exists()
    fun save(dir: File, spec: LaunchSpec) {
        file(dir).parentFile?.mkdirs()
        file(dir).writeText(JSONObject().put("args", JSONArray(spec.args)).toString())
    }
    fun load(dir: File): LaunchSpec? {
        val f = file(dir)
        if (!f.exists()) return null
        val arr = JSONObject(f.readText()).getJSONArray("args")
        return LaunchSpec((0 until arr.length()).map { arr.getString(it) })
    }
}

class InstallContext(
    val log: (String) -> Unit,
    val progress: (DownloadProgress) -> Unit,
    /** Jalankan Java di dalam runtime (untuk installer Forge/NeoForge). Mengembalikan exit code. */
    val runJava: suspend (args: List<String>) -> Int
)

interface SoftwareProvider {
    val software: ServerSoftware
    suspend fun listVersions(): List<String>
    suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec
}
