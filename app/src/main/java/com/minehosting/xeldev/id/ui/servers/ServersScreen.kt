package com.minehosting.xeldev.id.ui.servers

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.core.database.ServerEntity
import com.minehosting.xeldev.id.core.model.ServerSoftware
import com.minehosting.xeldev.id.core.model.ServerStatus
import com.minehosting.xeldev.id.server.ServerConfig
import com.minehosting.xeldev.id.ui.components.ErrorBanner
import com.minehosting.xeldev.id.ui.components.minehost
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ServersScreen() {
    val app = minehost()
    val scope = rememberCoroutineScope()
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val live by app.serverManager.live.collectAsState()
    val busy by app.serverManager.busy.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<UiError?>(null) }
    var toDelete by remember { mutableStateOf<ServerEntity?>(null) }
    var toRename by remember { mutableStateOf<ServerEntity?>(null) }
    var toEdit by remember { mutableStateOf<ServerEntity?>(null) }
    var toInstall by remember { mutableStateOf<ServerEntity?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(1000); now = System.currentTimeMillis() } }

    fun launchOp(block: suspend () -> Unit) { scope.launch { try { block() } catch (e: Exception) { if (e !is kotlinx.coroutines.CancellationException) error = e.toUiError() } } }

    Scaffold(floatingActionButton = {
        FloatingActionButton(onClick = { showCreate = true }) { Icon(Icons.Default.Add, "Buat server") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Servers", style = MaterialTheme.typography.headlineSmall)
            ErrorBanner(error) { error = null }
            if (servers.isEmpty()) {
                Text("Belum ada server. Tekan + untuk membuat server pertama.")
            } else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(servers, key = { it.id }) { s ->
                    val st = ServerStatus.valueOf(s.status)
                    val running = app.serverManager.isRunning(s.id)
                    val installed = app.serverManager.isInstalled(s)
                    val info = live[s.id]
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(s.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${ServerSoftware.valueOf(s.software).label} ${s.mcVersion} • Java ${s.javaVersion}")
                                }
                                AssistChip(onClick = {}, label = { Text(st.name) })
                                var menu by remember { mutableStateOf(false) }
                                Box {
                                    IconButton(onClick = { menu = true }) { Icon(Icons.Default.Menu, "Menu") }
                                    DropdownMenu(menu, { menu = false }) {
                                        DropdownMenuItem(text = { Text("Ganti nama") }, onClick = { menu = false; toRename = s })
                                        DropdownMenuItem(text = { Text("Pengaturan (RAM/port/Java)") }, onClick = { menu = false; toEdit = s })
                                        DropdownMenuItem(text = { Text("Duplikat") }, onClick = { menu = false; launchOp { app.serverManager.duplicate(s.id) } })
                                        DropdownMenuItem(text = { Text("Hapus") }, onClick = { menu = false; toDelete = s })
                                    }
                                }
                            }
                            val up = if (running && s.lastStartAt != null) formatUptime(now - s.lastStartAt) else "—"
                            val players = info?.playerCount?.let { "$it${info.maxPlayers?.let { m -> "/$m" } ?: ""}" } ?: "N/A"
                            Text("RAM ${s.ramMb} MB • port ${s.port} • uptime $up • pemain $players", style = MaterialTheme.typography.bodySmall)
                            busy[s.id]?.let {
                                LinearProgressIndicator(Modifier.fillMaxWidth())
                                Text(it, style = MaterialTheme.typography.bodySmall)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val isBusy = busy.containsKey(s.id)
                                when {
                                    !installed -> Button(enabled = !isBusy, onClick = { toInstall = s }) { Text("Install") }
                                    !running && st != ServerStatus.STARTING -> Button(enabled = !isBusy, onClick = { launchOp { app.serverManager.start(s.id) } }) { Text("Start") }
                                    else -> {
                                        Button(enabled = st != ServerStatus.STOPPING, onClick = { launchOp { app.serverManager.stop(s.id) } }) { Text("Stop") }
                                        OutlinedButton(enabled = st != ServerStatus.STOPPING, onClick = { launchOp { app.serverManager.restart(s.id) } }) { Text("Restart") }
                                        if (st == ServerStatus.STOPPING) OutlinedButton(onClick = { launchOp { app.serverManager.forceStop(s.id) } }) { Text("Force Stop") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreate) CreateServerDialog(onDismiss = { showCreate = false }) { cfg ->
        app.serverRepository.create(cfg)
        showCreate = false
    }

    toInstall?.let { s ->
        val uri = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { toInstall = null },
            title = { Text("Instal ${s.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Dengan melanjutkan, Anda menyetujui Minecraft EULA (https://aka.ms/MinecraftEULA).")
                    Text("Plugin/mod pihak ketiga dapat menjalankan kode di server Anda. Hanya pasang dari sumber tepercaya.", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { uri.openUri("https://aka.ms/MinecraftEULA") }) { Text("Baca EULA") }
                }
            },
            confirmButton = { TextButton(onClick = { toInstall = null; launchOp { app.serverManager.install(s.id, true) } }) { Text("Setuju & Instal") } },
            dismissButton = { TextButton(onClick = { toInstall = null }) { Text("Batal") } }
        )
    }
    toDelete?.let { s ->
        AlertDialog(
            onDismissRequest = { toDelete = null }, title = { Text("Hapus ${s.name}?") },
            text = { Text("Seluruh file server (termasuk world), log console, dan backup server ini akan dihapus permanen.") },
            confirmButton = { TextButton(onClick = { toDelete = null; launchOp { app.serverManager.delete(s.id) } }) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Batal") } }
        )
    }
    toRename?.let { s ->
        var name by remember(s.id) { mutableStateOf(s.name) }
        AlertDialog(
            onDismissRequest = { toRename = null }, title = { Text("Ganti nama") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { toRename = null; launchOp { app.serverManager.rename(s.id, name) } }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { toRename = null }) { Text("Batal") } }
        )
    }
    toEdit?.let { s ->
        var ram by remember(s.id) { mutableStateOf(s.ramMb.toString()) }
        var port by remember(s.id) { mutableStateOf(s.port.toString()) }
        var java by remember(s.id) { mutableStateOf(s.javaVersion) }
        val minJava = JavaVersionSelector.requiredJava(s.mcVersion) ?: 17
        AlertDialog(
            onDismissRequest = { toEdit = null }, title = { Text("Pengaturan ${s.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(ram, { ram = it.filter(Char::isDigit) }, label = { Text("RAM (MB)") }, singleLine = true)
                    OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        JavaVersionSelector.SUPPORTED.filter { it >= minJava }.forEach { v ->
                            FilterChip(selected = java == v, onClick = { java = v }, label = { Text("Java $v") })
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { toEdit = null; launchOp { app.serverManager.updateSettings(s.id, ram.toIntOrNull() ?: 0, port.toIntOrNull() ?: -1, java) } }) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = { toEdit = null }) { Text("Batal") } }
        )
    }
}

private fun formatUptime(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return "%02d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateServerDialog(onDismiss: () -> Unit, onCreate: suspend (ServerConfig) -> Unit) {
    val app = minehost()
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var version by remember { mutableStateOf("1.21.4") }
    var ram by remember { mutableStateOf("2048") }
    var port by remember { mutableStateOf("25565") }
    var software by remember { mutableStateOf(ServerSoftware.PAPER) }
    var javaOverride by remember { mutableStateOf<Int?>(null) }
    var expanded by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var versions by remember { mutableStateOf<List<String>>(emptyList()) }
    var loadingVersions by remember { mutableStateOf(false) }
    var versionMenu by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { port = app.serverRepository.nextFreePort().toString() }
    val autoJava = JavaVersionSelector.requiredJava(version.trim())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Buat server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nama") }, singleLine = true)
                ExposedDropdownMenuBox(expanded, { expanded = it }) {
                    OutlinedTextField(software.label, {}, readOnly = true, label = { Text("Software") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor())
                    ExposedDropdownMenu(expanded, { expanded = false }) {
                        ServerSoftware.entries.forEach { sw ->
                            DropdownMenuItem(text = { Text("${sw.label} (${sw.kind.name.lowercase()})") }, onClick = { software = sw; expanded = false; versions = emptyList() })
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(version, { version = it }, label = { Text("Versi Minecraft") }, singleLine = true, modifier = Modifier.weight(1f))
                    Box {
                        OutlinedButton(enabled = !loadingVersions, onClick = {
                            loadingVersions = true; error = null
                            scope.launch {
                                try { versions = app.serverInstaller.listVersions(software); versionMenu = true }
                                catch (e: Exception) { error = "Gagal memuat daftar versi: ${e.message}" }
                                loadingVersions = false
                            }
                        }) { Text(if (loadingVersions) "…" else "Daftar") }
                        DropdownMenu(versionMenu, { versionMenu = false }, modifier = Modifier.heightIn(max = 300.dp)) {
                            versions.take(60).forEach { v -> DropdownMenuItem(text = { Text(v) }, onClick = { version = v; versionMenu = false }) }
                        }
                    }
                }
                Text("Java: ${javaOverride ?: autoJava ?: "?"}" + if (javaOverride == null) " (otomatis)" else "", style = MaterialTheme.typography.bodySmall)
                if (autoJava != null) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    JavaVersionSelector.SUPPORTED.filter { it >= autoJava }.forEach { v ->
                        FilterChip(selected = javaOverride == v, onClick = { javaOverride = if (javaOverride == v) null else v }, label = { Text("$v") })
                    }
                }
                OutlinedTextField(ram, { ram = it.filter(Char::isDigit) }, label = { Text("RAM (MB)") }, singleLine = true)
                OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    try { onCreate(ServerConfig(name, software, version.trim(), ram.toIntOrNull() ?: 0, port.toIntOrNull() ?: -1, javaOverride)) }
                    catch (e: Exception) { error = e.message }
                }
            }) { Text("Buat") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } }
    )
}
