package com.minehosting.xeldev.id.ui.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.core.model.ServerStatus
import com.minehosting.xeldev.id.monitoring.BatteryInfo
import com.minehosting.xeldev.id.monitoring.DeviceStats
import com.minehosting.xeldev.id.runtime.RuntimeState
import com.minehosting.xeldev.id.ui.components.StatCard
import com.minehosting.xeldev.id.ui.components.minehost
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(onCreateServer: () -> Unit, onOpenSetup: () -> Unit) {
    val app = minehost()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val runtimeState by app.runtimeManager.state.collectAsState()
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(5000); tick++ } }
    val ram = remember(tick) { DeviceStats.ram(ctx) }
    val storage = remember(tick) { DeviceStats.storage(ctx) }
    val battery: BatteryInfo = remember(tick) { DeviceStats.battery(ctx) }
    val health = remember(tick, runtimeState) { app.runtimeManager.health(app.prootManager, app.javaManager) }

    val running = servers.count { it.status == ServerStatus.RUNNING.name || it.status == ServerStatus.STARTING.name }
    val stopped = servers.count { it.status == ServerStatus.STOPPED.name }
    val cards = listOf(
        "Total server" to servers.size.toString(),
        "Berjalan" to running.toString(),
        "Berhenti" to stopped.toString(),
        "RAM dialokasikan" to "${servers.sumOf { it.ramMb }} MB",
        "RAM perangkat" to "${DeviceStats.formatBytes(ram.totalBytes - ram.availableBytes)} / ${DeviceStats.formatBytes(ram.totalBytes)}",
        "CPU perangkat" to "N/A",
        "Storage" to "${DeviceStats.formatBytes(storage.totalBytes - storage.availableBytes)} / ${DeviceStats.formatBytes(storage.totalBytes)}",
        "Baterai" to (battery.percent?.let { "$it%" + if (battery.charging == true) " ⚡" else "" } ?: "N/A"),
        "Runtime" to if (health.healthy) "Sehat" else if (runtimeState == RuntimeState.Installed) "Perlu perhatian" else "Belum dipasang"
    )
    val recent = servers.filter { it.lastStartAt != null || it.lastStopAt != null }
        .sortedByDescending { maxOf(it.lastStartAt ?: 0, it.lastStopAt ?: 0) }.take(5)
    val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)

    LazyVerticalGrid(
        columns = GridCells.Adaptive(170.dp), contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) { Text("Dashboard", style = MaterialTheme.typography.headlineSmall) }
        items(cards) { (t, v) -> StatCard(t, v) }
        if (!health.healthy) item(span = { GridItemSpan(maxLineSpan) }) {
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp)) {
                Text("Masalah runtime", style = MaterialTheme.typography.titleSmall)
                health.problems.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = onOpenSetup) { Text("Buka Setup Runtime") }
            } }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { Text("Aktivitas terbaru", style = MaterialTheme.typography.titleMedium) }
        if (recent.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text("Belum ada aktivitas server.") }
        items(recent, span = { GridItemSpan(maxLineSpan) }) { s ->
            val started = s.lastStartAt; val stoppedAt = s.lastStopAt
            val text = if (started != null && (stoppedAt == null || started >= stoppedAt)) "dimulai ${df.format(Date(started))}" else "berhenti ${df.format(Date(stoppedAt ?: 0))}"
            ListItem(headlineContent = { Text(s.name) }, supportingContent = { Text(text) })
        }
        if (servers.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Button(onClick = onCreateServer, modifier = Modifier.fillMaxWidth()) { Text("Create Your First Server") }
        }
    }
}
