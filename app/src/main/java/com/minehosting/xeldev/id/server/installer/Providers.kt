package com.minehosting.xeldev.id.server.installer

import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.model.ServerSoftware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

private fun JSONObject.keysList(): List<String> = keys().asSequence().toList()

private suspend fun fetchOptionalSidecar(url: String): String? = withContext(Dispatchers.IO) {
    try { Regex("[0-9a-fA-F]{32,64}").find(Http.getString(url))?.value } catch (_: Exception) { null }
}

private fun jar(serverDir: File) = File(serverDir, "server.jar")
private val JAR_SPEC = LaunchSpec(listOf("-jar", "server.jar", "nogui"))

/** Paper — Fill API v3 (https://fill.papermc.io), fallback ke API v2. */
class PaperProvider : SoftwareProvider {
    override val software = ServerSoftware.PAPER

    override suspend fun listVersions(): List<String> = withContext(Dispatchers.IO) {
        try {
            val v = Http.getJson("https://fill.papermc.io/v3/projects/paper").getJSONObject("versions")
            v.keysList().flatMap { k -> val a = v.getJSONArray(k); (0 until a.length()).map { a.getString(it) } }
                .filter { !it.contains("-") }.sortedWith(VersionUtil.descending)
        } catch (_: Exception) {
            val a = Http.getJson("https://api.papermc.io/v2/projects/paper").getJSONArray("versions")
            (0 until a.length()).map { a.getString(it) }.filter { !it.contains("-") }.sortedWith(VersionUtil.descending)
        }
    }

    override suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec {
        val (url, sha) = withContext(Dispatchers.IO) {
            try {
                val d = Http.getJson("https://fill.papermc.io/v3/projects/paper/versions/$mcVersion/builds/latest")
                    .getJSONObject("downloads").getJSONObject("server:default")
                d.getString("url") to d.getJSONObject("checksums").getString("sha256")
            } catch (_: Exception) {
                val builds = Http.getJson("https://api.papermc.io/v2/projects/paper/versions/$mcVersion/builds").getJSONArray("builds")
                if (builds.length() == 0) throw AppException("Paper belum punya build untuk Minecraft $mcVersion.")
                var chosen = builds.getJSONObject(builds.length() - 1)
                for (i in builds.length() - 1 downTo 0) {
                    if (builds.getJSONObject(i).optString("channel") == "default") { chosen = builds.getJSONObject(i); break }
                }
                val app = chosen.getJSONObject("downloads").getJSONObject("application")
                val name = app.getString("name")
                "https://api.papermc.io/v2/projects/paper/versions/$mcVersion/builds/${chosen.getInt("build")}/downloads/$name" to app.getString("sha256")
            }
        }
        ctx.log("Mengunduh Paper $mcVersion…")
        Http.download(url, jar(serverDir), Checksum.sha256(sha), ctx.progress)
        return JAR_SPEC
    }
}

/** Purpur — https://api.purpurmc.org/v2/purpur (checksum MD5 dari API). */
class PurpurProvider : SoftwareProvider {
    override val software = ServerSoftware.PURPUR
    override suspend fun listVersions(): List<String> = withContext(Dispatchers.IO) {
        val a = Http.getJson("https://api.purpurmc.org/v2/purpur").getJSONArray("versions")
        (0 until a.length()).map { a.getString(it) }.sortedWith(VersionUtil.descending)
    }

    override suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec {
        val (build, md5) = withContext(Dispatchers.IO) {
            val latest = Http.getJson("https://api.purpurmc.org/v2/purpur/$mcVersion").getJSONObject("builds").getString("latest")
            val info = Http.getJson("https://api.purpurmc.org/v2/purpur/$mcVersion/$latest")
            latest to info.optString("md5")
        }
        ctx.log("Mengunduh Purpur $mcVersion build $build…")
        Http.download(
            "https://api.purpurmc.org/v2/purpur/$mcVersion/$build/download", jar(serverDir),
            if (md5.isNotBlank()) Checksum.md5(md5) else null, ctx.progress
        )
        return JAR_SPEC
    }
}

/** Vanilla — manifest resmi Mojang (SHA-1). */
class VanillaProvider : SoftwareProvider {
    override val software = ServerSoftware.VANILLA
    private val manifestUrl = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

    override suspend fun listVersions(): List<String> = withContext(Dispatchers.IO) {
        val a = Http.getJson(manifestUrl).getJSONArray("versions")
        (0 until a.length()).map { a.getJSONObject(it) }.filter { it.getString("type") == "release" }.map { it.getString("id") }
    }

    override suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec {
        val (url, sha1) = withContext(Dispatchers.IO) {
            val a = Http.getJson(manifestUrl).getJSONArray("versions")
            val entry = (0 until a.length()).map { a.getJSONObject(it) }.firstOrNull { it.getString("id") == mcVersion }
                ?: throw AppException("Minecraft $mcVersion tidak ditemukan di manifest Mojang.")
            val server = Http.getJson(entry.getString("url")).getJSONObject("downloads").optJSONObject("server")
                ?: throw AppException("Minecraft $mcVersion tidak menyediakan server jar.")
            server.getString("url") to server.getString("sha1")
        }
        ctx.log("Mengunduh Minecraft Server $mcVersion…")
        Http.download(url, jar(serverDir), Checksum.sha1(sha1), ctx.progress)
        return JAR_SPEC
    }
}

/** Fabric — https://meta.fabricmc.net (tanpa checksum dari API). */
class FabricProvider : SoftwareProvider {
    override val software = ServerSoftware.FABRIC
    private val meta = "https://meta.fabricmc.net/v2/versions"

    override suspend fun listVersions(): List<String> = withContext(Dispatchers.IO) {
        val a = Http.getJsonArray("$meta/game")
        (0 until a.length()).map { a.getJSONObject(it) }.filter { it.optBoolean("stable") }.map { it.getString("version") }
    }

    override suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec {
        val url = withContext(Dispatchers.IO) {
            fun firstStable(path: String): String {
                val a = Http.getJsonArray("$meta/$path")
                for (i in 0 until a.length()) { val o = a.getJSONObject(i); if (o.optBoolean("stable")) return o.getString("version") }
                throw AppException("Tidak ada versi stabil untuk $path.")
            }
            "$meta/loader/$mcVersion/${firstStable("loader")}/${firstStable("installer")}/server/jar"
        }
        ctx.log("Mengunduh Fabric server launcher untuk $mcVersion…")
        Http.download(url, jar(serverDir), null, ctx.progress)
        return JAR_SPEC
    }
}

/** Forge — promotions_slim.json + installer dari maven.minecraftforge.net (SHA-1 sidecar). */
class ForgeProvider : SoftwareProvider {
    override val software = ServerSoftware.FORGE
    private val promos = "https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json"

    private fun promoMap(): Map<String, String> {
        val p = Http.getJson(promos).getJSONObject("promos")
        return p.keysList().associateWith { p.getString(it) }
    }

    override suspend fun listVersions(): List<String> = withContext(Dispatchers.IO) {
        promoMap().keys.map { it.substringBefore("-") }.distinct().sortedWith(VersionUtil.descending)
    }

    override suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec {
        val forgeVer = withContext(Dispatchers.IO) {
            val m = promoMap()
            m["$mcVersion-recommended"] ?: m["$mcVersion-latest"] ?: throw AppException("Forge belum tersedia untuk Minecraft $mcVersion.")
        }
        val full = "$mcVersion-$forgeVer"
        val url = "https://maven.minecraftforge.net/net/minecraftforge/forge/$full/forge-$full-installer.jar"
        val installer = File(serverDir, "forge-installer.jar")
        val sha1 = fetchOptionalSidecar("$url.sha1")
        ctx.log("Mengunduh installer Forge $full…" + if (sha1 == null) " (checksum tidak tersedia)" else "")
        Http.download(url, installer, sha1?.let { Checksum.sha1(it) }, ctx.progress)
        ctx.log("Menjalankan installer Forge (butuh internet, beberapa menit)…")
        val code = ctx.runJava(listOf("-jar", "forge-installer.jar", "--installServer"))
        if (code != 0) throw AppException("Installer Forge gagal (exit $code). Lihat log instalasi.")
        installer.delete()
        val argsFile = File(serverDir, "libraries/net/minecraftforge/forge/$full/unix_args.txt")
        if (argsFile.exists()) {
            return LaunchSpec(listOf("@user_jvm_args.txt", "@libraries/net/minecraftforge/forge/$full/unix_args.txt", "nogui"))
        }
        val legacy = serverDir.listFiles { f -> f.name.startsWith("forge-") && f.name.endsWith(".jar") && !f.name.contains("installer") }
            ?.firstOrNull() ?: throw AppException("Instalasi Forge selesai tetapi berkas peluncur tidak ditemukan.")
        return LaunchSpec(listOf("-jar", legacy.name, "nogui"))
    }
}

/** NeoForge — maven.neoforged.net. Versi NeoForge "21.4.x" ↔ Minecraft 1.21.4. */
class NeoForgeProvider : SoftwareProvider {
    override val software = ServerSoftware.NEOFORGE
    private val versionsUrl = "https://maven.neoforged.net/api/maven/versions/releases/net/neoforged/neoforge"

    companion object {
        /** "21.4.136" -> "1.21.4"; "21.0.5" -> "1.21". Null jika bukan format yang dikenal. */
        fun mcVersionOf(neo: String): String? {
            if (neo.contains("-")) return null
            val p = neo.split(".")
            val major = p.getOrNull(0)?.toIntOrNull() ?: return null
            val minor = p.getOrNull(1)?.toIntOrNull() ?: return null
            return if (minor == 0) "1.$major" else "1.$major.$minor"
        }
    }

    private fun allVersions(): List<String> {
        val a = Http.getJson(versionsUrl).getJSONArray("versions")
        return (0 until a.length()).map { a.getString(it) }
    }

    override suspend fun listVersions(): List<String> = withContext(Dispatchers.IO) {
        allVersions().mapNotNull { mcVersionOf(it) }.distinct().sortedWith(VersionUtil.descending)
    }

    override suspend fun install(mcVersion: String, serverDir: File, ctx: InstallContext): LaunchSpec {
        val neo = withContext(Dispatchers.IO) {
            allVersions().filter { mcVersionOf(it) == mcVersion }.maxWithOrNull { a, b -> VersionUtil.compare(a, b) }
                ?: throw AppException("NeoForge belum tersedia untuk Minecraft $mcVersion.")
        }
        val url = "https://maven.neoforged.net/releases/net/neoforged/neoforge/$neo/neoforge-$neo-installer.jar"
        val installer = File(serverDir, "neoforge-installer.jar")
        val sha1 = fetchOptionalSidecar("$url.sha1")
        ctx.log("Mengunduh installer NeoForge $neo…" + if (sha1 == null) " (checksum tidak tersedia)" else "")
        Http.download(url, installer, sha1?.let { Checksum.sha1(it) }, ctx.progress)
        ctx.log("Menjalankan installer NeoForge (butuh internet, beberapa menit)…")
        val code = ctx.runJava(listOf("-jar", "neoforge-installer.jar", "--installServer"))
        if (code != 0) throw AppException("Installer NeoForge gagal (exit $code). Lihat log instalasi.")
        installer.delete()
        val rel = "libraries/net/neoforged/neoforge/$neo/unix_args.txt"
        if (!File(serverDir, rel).exists()) throw AppException("Instalasi NeoForge selesai tetapi unix_args.txt tidak ditemukan.")
        return LaunchSpec(listOf("@user_jvm_args.txt", "@$rel", "nogui"))
    }
}
