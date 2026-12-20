package com.minehosting.xeldev.id.ui.monitoring

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.monitoring.DeviceStats
import com.minehosting.xeldev.id.monitoring.MonitorSample
import com.minehosting.xeldev.id.monitoring.MonitoringSampler
import com.minehosting.xeldev.id.ui.components.*

@Composable
fun LineChart(values: List<Float>, title: String, unit: String, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    Card(modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
        Text("$title: " + (values.lastOrNull()?.let { "%.1f %s".format(it, unit) } ?: "N/A"), style = MaterialTheme.typography.labelLarge)
        Canvas(Modifier.fillMaxWidth().height(80.dp)) {
            drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height))
            if (values.size >= 2) {
                val max = maxOf(values.max(), 1f)
                val step = size.width / (values.size - 1)
                for (i in 1 until values.size) {
                    drawLine(color, Offset((i - 1) * step, size.height - values[i - 1] / max * size.height),
                        Offset(i * step, size.height - values[i] / max * size.height), strokeWidth = 4f)
                }
            }
        }
    } }
}

@Composable
fun MonitoringScreen() {
    val app = minehost()
    val ctx = LocalContext.current
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val selected by app.selectedServerId.collectAsState()
    val server = servers.firstOrNull { it.id == (selected ?: servers.firstOrNull()?.id) }
    val live by app.serverManager.live.collectAsState()
    val history = remember { mutableStateListOf<MonitorSample>() }
    val serverPid = rememberUpdatedState(server?.id?.let { app.serverManager.process(it)?.pid?.toInt() })

    // Sampling hanya aktif saat layar ini tampil.
    LaunchedEffect(Unit) {
        MonitoringSampler.samples(ctx) { serverPid.value }.collect { s ->
            history.add(s); while (history.size > 60) history.removeAt(0)
        }
    }
    val battery = remember(history.size) { DeviceStats.battery(ctx) }
    val storage = remember(history.size) { DeviceStats.storage(ctx) }
    val ram = remember(history.size) { DeviceStats.ram(ctx) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Monitoring", style = MaterialTheme.typography.headlineSmall)
        Text("Perangkat", style = MaterialTheme.typography.titleMedium)
        StatCard("RAM", "${formatBytes(ram.totalBytes - ram.availableBytes)} dipakai • ${formatBytes(ram.availableBytes)} tersedia / ${formatBytes(ram.totalBytes)}", Modifier.fillMaxWidth())
        StatCard("Storage", "${formatBytes(storage.availableBytes)} tersedia / ${formatBytes(storage.totalBytes)}", Modifier.fillMaxWidth())
        StatCard("Baterai", (battery.percent?.let { "$it%" } ?: "N/A") + (battery.charging?.let { if (it) " • mengisi" else " • tidak mengisi" } ?: "") + (battery.temperatureC?.let { " • %.1f°C".format(it) } ?: " • suhu N/A"), Modifier.fillMaxWidth())
        StatCard("CPU perangkat", "N/A (Android tidak mengizinkan aplikasi membaca /proc/stat)", Modifier.fillMaxWidth())
        StatCard("Arsitektur", android.os.Build.SUPPORTED_ABIS.joinToString(), Modifier.fillMaxWidth())
        LineChart(history.map { it.ramUsedPercent }, "RAM perangkat", "%")
        LineChart(history.map { it.appMemMb }, "Memori aplikasi (PSS)", "MB")
        LineChart(history.mapNotNull { it.appCpuPercent }, "CPU aplikasi (1 core = 100%)", "%")
        LineChart(history.mapNotNull { it.rxBps?.div(1024f) }, "Download", "KB/s")
        LineChart(history.mapNotNull { it.txBps?.div(1024f) }, "Upload", "KB/s")

        Text("Server Minecraft", style = MaterialTheme.typography.titleMedium)
        ServerPicker(servers, server?.id, { app.selectedServerId.value = it })
        if (server != null) {
            val running = app.serverManager.isRunning(server.id)
            val info = live[server.id]
            val last = history.lastOrNull()
            StatCard("Status", if (running) server.status else "STOPPED", Modifier.fillMaxWidth())
            StatCard("Pemain", info?.playerCount?.let { "$it / ${info.maxPlayers ?: "?"}" } ?: "N/A", Modifier.fillMaxWidth())
            StatCard("TPS", info?.tps?.let { "%.1f".format(it) } ?: "N/A (jalankan command tps pada Paper/Purpur)", Modifier.fillMaxWidth())
            StatCard("MSPT", "N/A", Modifier.fillMaxWidth())
            StatCard("Memori proses server (PRoot+Java)", if (running) last?.serverRssMb?.let { "%.0f MB".format(it) } ?: "N/A" else "N/A", Modifier.fillMaxWidth())
            StatCard("CPU server (1 core = 100%)", if (running) last?.serverCpuPercent?.let { "%.0f%%".format(it) } ?: "N/A" else "N/A", Modifier.fillMaxWidth())
            LineChart(history.mapNotNull { it.serverRssMb }, "Memori server", "MB")
            LineChart(history.mapNotNull { it.serverCpuPercent }, "CPU server", "%")
        }
    }
}
