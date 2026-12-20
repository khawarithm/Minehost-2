package com.minehosting.xeldev.id.ui.setup

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.runtime.RuntimeState
import com.minehosting.xeldev.id.runtime.SetupStep
import com.minehosting.xeldev.id.ui.components.ErrorBanner
import com.minehosting.xeldev.id.ui.components.minehost
import com.minehosting.xeldev.id.ui.components.formatBytes
import kotlinx.coroutines.launch

@Composable
fun SetupScreen(onFinished: () -> Unit, onSkip: () -> Unit) {
    val app = minehost()
    val scope = rememberCoroutineScope()
    val ui by app.runtimeManager.setup.collectAsState()
    val state by app.runtimeManager.state.collectAsState()
    val settings by app.settings.settings.collectAsState(initial = com.minehosting.xeldev.id.core.database.AppSettingsEntity())
    val compat = remember { app.runtimeManager.checkDevice() }

    LaunchedEffect(state) { if (state == RuntimeState.Installed && ui.step == SetupStep.DONE) onFinished() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Setup Runtime", style = MaterialTheme.typography.headlineSmall)
        Text("Minehost menjalankan Debian ARM64 melalui PRoot di dalam aplikasi — tanpa Termux dan tanpa root.")

        Card { Column(Modifier.padding(16.dp)) {
            Text("Kompatibilitas perangkat", style = MaterialTheme.typography.titleSmall)
            Text("ABI: ${compat.abis.joinToString()}  ${if (compat.supportsArm64) "✔ arm64-v8a" else "✘ butuh arm64-v8a"}")
            Text("Storage kosong: ${formatBytes(compat.freeBytes)}  ${if (compat.enoughStorage) "✔" else "✘ butuh ≥ 2 GB"}")
            Text("PRoot di APK: ${if (app.prootManager.isAvailable()) "✔ ada" else "✘ tidak ada (build PRoot di CI gagal)"}")
        } }

        val steps = SetupStep.entries
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            steps.forEach { s ->
                val mark = when { s.ordinal < ui.step.ordinal -> "✔"; s == ui.step && ui.running -> "…"; s == ui.step -> "•"; else -> "○" }
                Text("$mark ${s.label}", color = if (s == ui.step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            }
        } }

        if (ui.running || ui.percent > 0) {
            Text(ui.message)
            LinearProgressIndicator(progress = { ui.percent / 100f }, modifier = Modifier.fillMaxWidth())
            Text("${ui.percent}%" + (ui.speedBps?.takeIf { it > 0 }?.let { " • ${formatBytes(it)}/s" } ?: ""))
        }
        ErrorBanner(ui.error) { app.runtimeManager.resetSetupUi() }

        if (state == RuntimeState.Installed) {
            Text("Runtime sudah terpasang.", color = MaterialTheme.colorScheme.primary)
            Button(onClick = onFinished, modifier = Modifier.fillMaxWidth()) { Text("Lanjut ke Dashboard") }
        } else {
            Button(
                enabled = !ui.running && compat.compatible,
                onClick = { scope.launch { app.runtimeManager.runSetup(app.javaManager, app.prootManager, settings.defaultJava) } },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (ui.error != null) "Coba lagi (lanjutkan)" else "Mulai setup") }
            Text("Unduhan dapat dilanjutkan setelah gagal tanpa mengunduh ulang berkas yang valid.", style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = onSkip) { Text("Lewati untuk sekarang") }
        }
    }
}
