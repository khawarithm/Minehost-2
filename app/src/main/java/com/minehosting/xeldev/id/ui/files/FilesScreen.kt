package com.minehosting.xeldev.id.ui.files

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.core.common.*
import com.minehosting.xeldev.id.files.FileItem
import com.minehosting.xeldev.id.files.ServerFiles
import com.minehosting.xeldev.id.ui.components.*
import kotlinx.coroutines.launch
import java.io.File
import java.text.DateFormat
import java.util.Date

@Composable
fun FilesScreen() {
    val app = minehost()
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val selected by app.selectedServerId.collectAsState()
    val server = servers.firstOrNull { it.id == (selected ?: servers.firstOrNull()?.id) }

    var path by remember(server?.id) { mutableStateOf("") }
    var listing by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<UiError?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf<Int?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var menuFor by remember { mutableStateOf<FileItem?>(null) }
    var dialog by remember { mutableStateOf<Pair<String, FileItem?>?>(null) } // kind to item
    var editing by remember { mutableStateOf<FileItem?>(null) }
    var pendingImport by remember { mutableStateOf<List<android.net.Uri>?>(null) }
    var exportItem by remember { mutableStateOf<FileItem?>(null) }

    val files = remember(server?.id) { server?.let { ServerFiles(File(it.directory)) } }
    val running = server?.let { app.serverManager.isRunning(it.id) } == true

    fun guard(op: () -> Unit) {
        try { op(); error = null; refresh++ } catch (e: Exception) { error = e.toUiError() }
    }
    fun worldProtected(rel: String) = running && (rel == "world" || rel.startsWith("world"))

    LaunchedEffect(files, path, query, refresh) {
        val f = files ?: return@LaunchedEffect
        try { listing = if (query.isBlank()) f.list(path) else f.search(path, query) } catch (e: Exception) { error = e.toUiError(); listing = emptyList() }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris -> if (uris.isNotEmpty()) pendingImport = uris }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val item = exportItem; val f = files
        if (uri != null && item != null && f != null) scope.launch {
            try { f.exportTo(ctx, item.relPath, uri); info = "Diekspor: ${item.name}" } catch (e: Exception) { error = e.toUiError() }
        }
    }

    Scaffold(floatingActionButton = {
        if (server != null) FloatingActionButton(onClick = { dialog = "mkdir" to null }) { Icon(Icons.Default.Add, "Folder baru") }
    }) { pad ->
        Column(Modifier.padding(pad).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Files", style = MaterialTheme.typography.headlineSmall)
            ServerPicker(servers, server?.id, { app.selectedServerId.value = it })
            ErrorBanner(error) { error = null }
            info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (server == null || files == null) { Text("Buat server terlebih dahulu."); return@Column }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(query, { query = it }, placeholder = { Text("Cari") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedButton(onClick = { refresh++ }) { Text("Refresh") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ServerFiles.SPECIAL_DIRS.forEach { d ->
                    AssistChip(onClick = { File(server.directory, d).mkdirs(); path = d; query = "" }, label = { Text("$d/") })
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("/$path", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                if (path.isNotEmpty()) TextButton(onClick = { path = path.substringBeforeLast('/', ""); query = "" }) { Text("Naik") }
                Button(onClick = { importLauncher.launch(arrayOf("*/*")) }) { Text("Impor") }
            }
            progress?.let { LinearProgressIndicator(progress = { it / 100f }, modifier = Modifier.fillMaxWidth()) }
            LazyColumn(Modifier.weight(1f)) {
                items(listing, key = { it.relPath }) { f ->
                    ListItem(
                        modifier = Modifier.clickable {
                            if (f.isDir) { path = f.relPath; query = "" }
                            else if (f.type in ServerFiles.TEXT_EXT) editing = f
                            else menuFor = f
                        },
                        headlineContent = { Text(if (f.isDir) "📁 ${f.name}" else f.name) },
                        supportingContent = { Text((if (f.isDir) "folder" else "${f.type} • ${formatBytes(f.size)}") + " • " + DateFormat.getDateInstance(DateFormat.SHORT).format(Date(f.modified))) },
                        trailingContent = { TextButton(onClick = { menuFor = f }) { Text("⋮") } }
                    )
                }
            }
        }
    }

    // ----- menu aksi -----
    menuFor?.let { f ->
        AlertDialog(
            onDismissRequest = { menuFor = null }, title = { Text(f.name) },
            text = {
                Column {
                    TextButton(onClick = { dialog = "rename" to f; menuFor = null }) { Text("Ganti nama") }
                    TextButton(onClick = { dialog = "copy" to f; menuFor = null }) { Text("Salin ke…") }
                    TextButton(onClick = { dialog = "move" to f; menuFor = null }) { Text("Pindahkan ke…") }
                    if (!f.isDir) TextButton(onClick = { exportItem = f; menuFor = null; exportLauncher.launch(f.name) }) { Text("Ekspor") }
                    if (f.type == "zip") TextButton(onClick = {
                        menuFor = null
                        scope.launch {
                            try { val n = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { files!!.extractZip(f.relPath) { progress = it } }; info = "Diekstrak $n berkas."; refresh++ }
                            catch (e: Exception) { error = e.toUiError() }
                            progress = null
                        }
                    }) { Text("Ekstrak ZIP (aman)") }
                    if (!f.isDir) TextButton(onClick = { editing = f; menuFor = null }) { Text("Buka di editor") }
                    TextButton(onClick = { dialog = "delete" to f; menuFor = null }) { Text("Hapus") }
                }
            },
            confirmButton = { TextButton(onClick = { menuFor = null }) { Text("Tutup") } }
        )
    }

    dialog?.let { (kind, item) ->
        var text by remember(kind, item?.relPath) { mutableStateOf(if (kind == "rename") item?.name ?: "" else if (kind == "mkdir") "" else path) }
        when (kind) {
            "delete" -> AlertDialog(
                onDismissRequest = { dialog = null }, title = { Text("Hapus ${item!!.name}?") },
                text = { Text(if (worldProtected(item!!.relPath)) "World sedang dipakai server yang berjalan; penghapusan diblokir." else "Tindakan ini permanen.") },
                confirmButton = { TextButton(enabled = !worldProtected(item!!.relPath), onClick = { dialog = null; guard { files!!.delete(item!!.relPath) } }) { Text("Hapus") } },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } }
            )
            else -> AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(when (kind) { "mkdir" -> "Folder baru"; "rename" -> "Ganti nama"; "copy" -> "Salin ke folder (path relatif)"; else -> "Pindahkan ke folder (path relatif)" }) },
                text = { OutlinedTextField(text, { text = it }, singleLine = true) },
                confirmButton = {
                    TextButton(onClick = {
                        dialog = null
                        guard {
                            when (kind) {
                                "mkdir" -> files!!.mkdir(path, text)
                                "rename" -> { if (worldProtected(item!!.relPath)) throw ServerBlocked(); files!!.rename(item!!.relPath, text) }
                                "copy" -> files!!.copy(item!!.relPath, text.trim('/'))
                                "move" -> { if (worldProtected(item!!.relPath)) throw ServerBlocked(); files!!.move(item!!.relPath, text.trim('/')) }
                                else -> {}
                            }
                        }
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text("Batal") } }
            )
        }
    }

    pendingImport?.let { uris ->
        val target = path
        val dangerous = target.startsWith("plugins") || target.startsWith("mods")
        AlertDialog(
            onDismissRequest = { pendingImport = null }, title = { Text("Impor ${uris.size} berkas") },
            text = {
                Text(
                    (if (dangerous) "Plugin dan mod pihak ketiga dapat menjalankan kode apa pun di server Anda. Hanya impor dari sumber tepercaya, dan pastikan cocok dengan software server (plugin Paper ≠ mod Fabric/Forge)."
                    else "Berkas akan disalin ke /$target.")
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        for (u in uris) {
                            try { val n = files!!.importFrom(ctx, u, target) { progress = it }; info = "Diimpor: $n" } catch (e: Exception) { error = e.toUiError() }
                        }
                        progress = null; refresh++
                    }
                }) { Text("Impor") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Batal") } }
        )
    }

    editing?.let { f ->
        var content by remember(f.relPath) { mutableStateOf<String?>(null) }
        var loadErr by remember(f.relPath) { mutableStateOf<String?>(null) }
        LaunchedEffect(f.relPath) { try { content = files!!.readText(f.relPath) } catch (e: Exception) { loadErr = e.message } }
        AlertDialog(
            onDismissRequest = { editing = null }, modifier = Modifier.fillMaxWidth(),
            title = { Text(f.name) },
            text = {
                if (loadErr != null) Text(loadErr!!) else content?.let { c ->
                    OutlinedTextField(c, { content = it }, modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 420.dp), textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                } ?: Text("Memuat…")
            },
            confirmButton = { TextButton(enabled = content != null, onClick = { val c = content!!; editing = null; guard { files!!.writeText(f.relPath, c); info = "Tersimpan: ${f.name}" } }) { Text("Simpan") } },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Tutup") } }
        )
    }
}

private class ServerBlocked : AppException("World sedang dipakai server yang berjalan; operasi diblokir.")
