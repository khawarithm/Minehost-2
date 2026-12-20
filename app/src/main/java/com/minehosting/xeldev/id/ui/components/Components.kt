package com.minehosting.xeldev.id.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import com.minehosting.xeldev.id.MinehostApplication
import com.minehosting.xeldev.id.core.common.UiError
import com.minehosting.xeldev.id.core.database.ServerEntity

@Composable
fun StatCard(title: String, value: String, modifier: Modifier = Modifier, subtitle: String? = null) {
    Card(modifier) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun ErrorBanner(error: UiError?, onDismiss: () -> Unit) {
    if (error == null) return
    var expanded by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text(error.message, color = MaterialTheme.colorScheme.onErrorContainer)
            if (expanded && error.details != null) {
                Text(error.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onErrorContainer)
            }
            Row {
                if (error.details != null) TextButton(onClick = { expanded = !expanded }) { Text(if (expanded) "Sembunyikan detail" else "Detail teknis") }
                TextButton(onClick = onDismiss) { Text("Tutup") }
            }
        }
    }
}

@Composable
fun NotImplementedScreen(title: String, phase: String, description: String) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text("Belum diimplementasikan ($phase)", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(8.dp))
        Text(description, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Dropdown pemilih server; menyimpan pilihan di MinehostApplication.selectedServerId. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerPicker(servers: List<ServerEntity>, selectedId: String?, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    var expanded by remember { mutableStateOf(false) }
    val current = servers.firstOrNull { it.id == selectedId }
    ExposedDropdownMenuBox(expanded, { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = current?.name ?: "Pilih server", onValueChange = {}, readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(), singleLine = true
        )
        ExposedDropdownMenu(expanded, { expanded = false }) {
            servers.forEach { s -> DropdownMenuItem(text = { Text(s.name) }, onClick = { onSelect(s.id); expanded = false }) }
        }
    }
}

@Composable
fun minehost(): MinehostApplication = LocalContext.current.applicationContext as MinehostApplication

fun formatBytes(b: Long): String {
    val kb = b / 1024.0; val mb = kb / 1024.0; val gb = mb / 1024.0
    return when { gb >= 1 -> "%.2f GB".format(gb); mb >= 1 -> "%.1f MB".format(mb); kb >= 1 -> "%.0f KB".format(kb); else -> "$b B" }
}
