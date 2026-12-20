package com.minehosting.xeldev.id.ui.console

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minehosting.xeldev.id.console.LogLine
import com.minehosting.xeldev.id.console.Severity
import com.minehosting.xeldev.id.core.common.UiError
import com.minehosting.xeldev.id.core.common.toUiError
import com.minehosting.xeldev.id.ui.components.ErrorBanner
import com.minehosting.xeldev.id.ui.components.ServerPicker
import com.minehosting.xeldev.id.ui.components.minehost
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ConsoleScreen() {
    val app = minehost()
    val ctx = LocalContext.current
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val selected by app.selectedServerId.collectAsState()
    val serverId = selected ?: servers.firstOrNull()?.id
    var lines by remember(serverId) { mutableStateOf<List<LogLine>>(emptyList()) }
    var autoScroll by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<UiError?>(null) }
    val history = remember(serverId) { mutableStateListOf<String>() }
    var histIdx by remember(serverId) { mutableIntStateOf(-1) }
    val listState = rememberLazyListState()
    val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    // Kumpulkan baris baru; di-flush tiap 150 ms agar UI tidak kewalahan saat log deras.
    LaunchedEffect(serverId) {
        if (serverId == null) return@LaunchedEffect
        val buf = app.consoleHub.get(serverId)
        lines = buf.snapshot()
        val pending = ArrayList<LogLine>()
        kotlinx.coroutines.coroutineScope {
            launch { buf.flow.collect { synchronized(pending) { pending.add(it) } } }
            launch {
                while (true) {
                    delay(150)
                    val batch = synchronized(pending) { val c = ArrayList(pending); pending.clear(); c }
                    if (batch.isNotEmpty()) lines = (lines + batch).takeLast(5000)
                }
            }
        }
    }
    val shown = if (query.isBlank()) lines else lines.filter { it.text.contains(query, ignoreCase = true) }
    LaunchedEffect(shown.size, autoScroll) { if (autoScroll && shown.isNotEmpty()) listState.scrollToItem(shown.size - 1) }

    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Console", style = MaterialTheme.typography.headlineSmall)
        ServerPicker(servers, serverId, { app.selectedServerId.value = it })
        ErrorBanner(error) { error = null }
        if (serverId == null) { Text("Buat server terlebih dahulu."); return@Column }
        val running = app.serverManager.isRunning(serverId)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, placeholder = { Text("Cari log") }, singleLine = true, modifier = Modifier.weight(1f))
            FilterChip(selected = autoScroll, onClick = { autoScroll = !autoScroll }, label = { Text(if (autoScroll) "Auto-scroll" else "Dijeda") })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedButton(onClick = { app.consoleHub.get(serverId).clearDisplay(); lines = emptyList() }) { Text("Clear") }
            OutlinedButton(onClick = {
                val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("log", shown.joinToString("\n") { it.text }))
            }) { Text("Salin log") }
        }
        LazyColumn(state = listState, modifier = Modifier.weight(1f).fillMaxWidth().background(Color(0xFF0B0F0D))) {
            items(shown.size) { i ->
                val l = shown[i]
                val color = when (l.severity) {
                    Severity.ERROR -> Color(0xFFFF6B6B); Severity.WARN -> Color(0xFFFFC857); Severity.SYSTEM -> Color(0xFF4DD0E1)
                    Severity.INPUT -> Color(0xFF3DDC84); else -> Color(0xFFD0D7D3)
                }
                Text("${fmt.format(Date(l.time))} ${l.text}", color = color, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 6.dp))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                input, { input = it }, singleLine = true, modifier = Modifier.weight(1f),
                placeholder = { Text(if (running) "Command (mis. list, say Halo)" else "Server tidak berjalan") }, enabled = running
            )
            TextButton(enabled = history.isNotEmpty(), onClick = {
                histIdx = if (histIdx < 0) history.size - 1 else maxOf(0, histIdx - 1); input = history[histIdx]
            }) { Text("↑") }
            Button(enabled = running && input.isNotBlank(), onClick = {
                try { app.serverManager.sendCommand(serverId, input); history.add(input); histIdx = -1; input = "" }
                catch (e: Exception) { error = e.toUiError() }
            }) { Text("Kirim") }
        }
    }
}
