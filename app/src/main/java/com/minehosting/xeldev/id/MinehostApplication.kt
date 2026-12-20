package com.minehosting.xeldev.id

import android.app.Application
import com.minehosting.xeldev.id.backup.BackupManager
import com.minehosting.xeldev.id.console.ConsoleHub
import com.minehosting.xeldev.id.core.common.SettingsStore
import com.minehosting.xeldev.id.core.database.MinehostDatabase
import com.minehosting.xeldev.id.runtime.JavaManager
import com.minehosting.xeldev.id.runtime.ProotManager
import com.minehosting.xeldev.id.runtime.RuntimeManager
import com.minehosting.xeldev.id.server.ServerInstaller
import com.minehosting.xeldev.id.server.ServerManager
import com.minehosting.xeldev.id.server.ServerRepository
import com.minehosting.xeldev.id.tunnel.TunnelManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File

class MinehostApplication : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val database by lazy { MinehostDatabase.build(this) }
    val settings by lazy { SettingsStore(this, database.appSettingsDao()) }
    val runtimeManager by lazy { RuntimeManager(this) }
    val prootManager by lazy { ProotManager(this, runtimeManager) }
    val javaManager by lazy { JavaManager(this) }
    val consoleHub by lazy { ConsoleHub(File(filesDir, "consolelogs")) }
    val serverRepository by lazy { ServerRepository(database.serverDao(), File(filesDir, "servers")) }
    val serverInstaller by lazy { ServerInstaller(javaManager, prootManager) }
    val serverManager by lazy { ServerManager(this) }
    val backupManager by lazy { BackupManager(this) }
    val tunnelManager by lazy { TunnelManager(this) }

    /** Server yang dipilih (dipakai bersama oleh layar Console, Files, Network, Backups, Monitoring). */
    val selectedServerId = MutableStateFlow<String?>(null)

    override fun onCreate() {
        super.onCreate()
        appScope.launch { serverManager.reconcile() }
    }
}
