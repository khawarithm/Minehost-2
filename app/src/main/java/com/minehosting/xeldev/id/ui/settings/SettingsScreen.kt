package com.minehosting.xeldev.id.ui.settings

import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.database.AppSettingsEntity
import com.minehosting.xeldev.id.runtime.SetupStep
import com.minehosting.xeldev.id.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onOpenSetup: () -> Unit) {
    val app = minehost()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by app.settings.settings.collectAsState(initial = AppSettingsEntity())
    val setup by app.runtimeManager.setup.collectAsState()
    var error by remember { mutableStateOf<UiError?>(null) }
    var javaTick by remember { mutableIntStateOf(0) }
    var javaMsg by remember { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var removeJava by remember { mutableStateOf<Int?>(null) }
    val installed = remember(javaTick) { app.javaManager.installedVersions() }
    val health = remember(javaTick, setup.running) { app.runtimeManager.health(app.prootManager, app.javaManager) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Settings", style = MaterialTheme.typography.headlineSmall)
        ErrorBanner(error) { error = null }

        Text("Tema", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("SYSTEM" to "Sistem", "LIGHT" to "Terang", "DARK" to "Gelap").forEach { (k, l) ->
                FilterChip(selected = settings.theme == k, onClick = { scope.launch { app.settings.setTheme(k) } }, label = { Text(l) })
            }
        }

        Text("Runtime", style = MaterialTheme.typography.titleMedium)
        Text(if (health.healthy) "Sehat" else health.problems.joinToString("\n") { "• $it" })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onOpenSetup) { Text("Setup") }
            OutlinedButton(onClick = { confirm = "repair" }) { Text("Perbaiki") }
            OutlinedButton(onClick = { confirm = "reset" }) { Text("Reset") }
        }

        Text("Java", style = MaterialTheme.typography.titleMedium)
        javaMsg?.let { Text(it) }
        JavaVersionSelector.SUPPORTED.forEach { v ->
            val has = v in installed
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Text("Java $v ${if (has) "(terpasang)" else ""}${if (settings.defaultJava == v) " • default" else ""}", Modifier.weight(1f))
                if (!has) TextButton(enabled = app.runtimeManager.state.value is com.minehosting.xeldev.id.runtime.RuntimeState.Installed || true, onClick = {
                    scope.launch {
                        try { app.javaManager.install(v) { p, _, m -> javaMsg = "$m $p%" }; javaMsg = "Java $v terpasang."; javaTick++ }
                        catch (e: Exception) { if (e !is CancellationException) { error = e.toUiError(); javaMsg = null } }
                    }
                }) { Text("Pasang") } else {
                    TextButton(onClick = { scope.launch { app.settings.setDefaultJava(v) } }) { Text("Jadikan default") }
                    TextButton(onClick = { removeJava = v }) { Text("Hapus") }
                }
            }
        }

        Text("Baterai & latar belakang", style = MaterialTheme.typography.titleMedium)
        Text("Android atau pabrikan perangkat dapat menghentikan aplikasi di latar belakang, sehingga uptime 24/7 tidak dijamin. Anda dapat (opsional) mengecualikan Minehost dari optimasi baterai.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Buka pengaturan optimasi baterai") }

        Text("Tentang", style = MaterialTheme.typography.titleMedium)
        Text("Minehost 0.1.0 — Your Minecraft Server. Your Phone. Your World.")
        Text("ABI: ${Build.SUPPORTED_ABIS.joinToString()} • Android API ${Build.VERSION.SDK_INT}")
        Text("PRoot: proot-me/termux; lisensi GPL-2.0-or-later. Lihat NOTICE.md.", style = MaterialTheme.typography.bodySmall)
    }

    confirm?.let { kind ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (kind == "reset") "Reset runtime?" else "Perbaiki runtime?") },
            text = { Text(if (kind == "reset") "Rootfs Debian, Java, dan unduhan akan dihapus. Server dan world TIDAK dihapus. Semua server harus dihentikan." else "Rootfs Debian dihapus lalu perlu diunduh/diekstrak ulang. Server dan Java tidak dihapus.") },
            confirmButton = { TextButton(onClick = {
                confirm = null
                if (app.serverManager.activeCount.value > 0) { error = UiError("Hentikan semua server terlebih dahulu.", null) }
                else { if (kind == "reset") app.runtimeManager.reset() else app.runtimeManager.repairWipeRootfs(); javaTick++; onOpenSetup() }
            }) { Text("Lanjut") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Batal") } }
        )
    }
    removeJava?.let { v ->
        AlertDialog(
            onDismissRequest = { removeJava = null }, title = { Text("Hapus Java $v?") }, text = { Text("Runtime Java ini akan dihapus dari perangkat.") },
            confirmButton = { TextButton(onClick = {
                removeJava = null
                scope.launch {
                    try {
                        val users = app.serverRepository.observeAll().first().filter { it.javaVersion == v }.map { it.name }
                        app.javaManager.remove(v, users); javaTick++
                    } catch (e: Exception) { error = e.toUiError() }
                }
            }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { removeJava = null }) { Text("Batal") } }
        )
    }
}
