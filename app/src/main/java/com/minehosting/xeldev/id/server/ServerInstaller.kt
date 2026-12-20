package com.minehosting.xeldev.id.server

import com.minehosting.xeldev.id.core.common.JavaVersionSelector
import com.minehosting.xeldev.id.core.database.ServerEntity
import com.minehosting.xeldev.id.core.model.ServerSoftware
import com.minehosting.xeldev.id.runtime.JavaManager
import com.minehosting.xeldev.id.runtime.ProotManager
import com.minehosting.xeldev.id.server.installer.*
import java.io.File

class ServerInstaller(private val java: JavaManager, private val proot: ProotManager) {

    fun provider(software: ServerSoftware): SoftwareProvider = when (software) {
        ServerSoftware.PAPER -> PaperProvider()
        ServerSoftware.PURPUR -> PurpurProvider()
        ServerSoftware.VANILLA -> VanillaProvider()
        ServerSoftware.FABRIC -> FabricProvider()
        ServerSoftware.FORGE -> ForgeProvider()
        ServerSoftware.NEOFORGE -> NeoForgeProvider()
    }

    suspend fun listVersions(software: ServerSoftware): List<String> = provider(software).listVersions()

    /** Menginstal software server. EULA harus sudah disetujui pengguna (ditulis oleh pemanggil). */
    suspend fun install(server: ServerEntity, onStatus: (String) -> Unit) {
        val dir = File(server.directory)
        val software = ServerSoftware.valueOf(server.software)
        val needJava = JavaVersionSelector.requiredJava(server.mcVersion)
            ?: throw ServerException("Versi Minecraft ${server.mcVersion} tidak valid.")
        if (server.javaVersion < needJava) throw ServerException("Versi ini membutuhkan minimal Java $needJava.")

        if (!java.isInstalled(server.javaVersion)) {
            onStatus("Memasang Java ${server.javaVersion}…")
            java.install(server.javaVersion) { pct, _, msg -> onStatus("$msg $pct%") }
        }
        val ctx = InstallContext(
            log = onStatus,
            progress = { p -> onStatus("Mengunduh… ${p.percent}%") },
            runJava = { args ->
                proot.run(
                    listOf("/opt/java/bin/java") + args,
                    binds = listOf(dir to "/srv/server", java.dir(server.javaVersion) to "/opt/java"),
                    workDir = "/srv/server", timeoutSec = 1800
                ) { line -> onStatus(line.take(120)) }.exitCode
            }
        )
        val spec = provider(software).install(server.mcVersion, dir, ctx)
        LaunchSpecStore.save(dir, spec)
        onStatus("Instalasi selesai.")
    }
}
