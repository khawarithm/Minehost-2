package com.minehosting.xeldev.id.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.core.common.UiError
import com.minehosting.xeldev.id.core.common.toUiError
import com.minehosting.xeldev.id.core.database.BackupEntity
import com.minehosting.xeldev.id.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@Composable
fun BackupScreen() {
    val app = minehost()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val selected by app.selectedServerId.collectAsState()
    val serverId = selected ?: servers.firstOrNull()?.id
    val backups by remember(serverId) { if (serverId == null) emptyFlow<List<BackupEntity>>() else app.backupManager.observe(serverId) }.collectAsState(initial = emptyList())
    var error by remember { mutableStateOf<UiError?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var busyMsg by remember { mutableStateOf<String?>(null) }
    var toRestore by remember { mutableStateOf<BackupEntity?>(null) }
    var toDelete by remember { mutableStateOf<BackupEntity?>(null) }
    var exporting by remember { mutableStateOf<BackupEntity?>(null) }
    val df = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)

    fun work(msg: String, block: suspend () -> Unit) {
        scope.launch {
            busyMsg = msg; progress = 0
            try { block(); error = null } catch (e: Exception) { if (e !is CancellationException) error = e.toUiError() }
            busyMsg = null; progress = null
        }
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val b = exporting
        if (uri != null && b != null) work("Mengekspor…") { app.backupManager.export(ctx, b, uri) }
    }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Backups", style = MaterialTheme.typography.headlineSmall)
        ServerPicker(servers, serverId, { app.selectedServerId.value = it })
        ErrorBanner(error) { error = null }
        if (serverId == null) { Text("Buat server terlebih dahulu."); return@Column }
        val running = app.serverManager.isRunning(serverId)
        if (running) Text("Server berjalan: backup memakai save-off + save-all flush agar world konsisten, lalu save-on.", style = MaterialTheme.typography.bodySmall)
        Button(enabled = busyMsg == null, onClick = { work("Membuat backup…") { app.backupManager.create(serverId) { progress = it } } }) { Text("Buat backup") }
        busyMsg?.let { Text(it); LinearProgressIndicator(progress = { (progress ?: 0) / 100f }, modifier = Modifier.fillMaxWidth()) }
        if (backups.isEmpty()) Text("Belum ada backup.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(backups, key = { it.id }) { b ->
                Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(12.dp)) {
                    Text(df.format(Date(b.createdAt)), style = MaterialTheme.typography.titleSmall)
                    Text(formatBytes(b.sizeBytes), style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(enabled = !running && busyMsg == null, onClick = { toRestore = b }) { Text("Restore") }
                        TextButton(onClick = { exporting = b; exportLauncher.launch("minehost-backup-${b.createdAt}.zip") }) { Text("Ekspor") }
                        TextButton(onClick = { toDelete = b }) { Text("Hapus") }
                    }
                } }
            }
        }
    }
    toRestore?.let { b ->
        AlertDialog(
            onDismissRequest = { toRestore = null }, title = { Text("Restore backup?") },
            text = { Text("Isi server saat ini akan DIGANTI dengan backup ${df.format(Date(b.createdAt))}. Data yang lebih baru akan hilang.") },
            confirmButton = { TextButton(onClick = { toRestore = null; work("Restore…") { app.backupManager.restore(b) { progress = it } } }) { Text("Restore") } },
            dismissButton = { TextButton(onClick = { toRestore = null }) { Text("Batal") } }
        )
    }
    toDelete?.let { b ->
        AlertDialog(
            onDismissRequest = { toDelete = null }, title = { Text("Hapus backup?") }, text = { Text("Berkas backup dihapus permanen.") },
            confirmButton = { TextButton(onClick = { toDelete = null; work("Menghapus…") { app.backupManager.delete(b) } }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Batal") } }
        )
    }
}
