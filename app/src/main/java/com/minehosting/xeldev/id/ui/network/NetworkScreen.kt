package com.minehosting.xeldev.id.ui.network

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.minehosting.xeldev.id.core.common.UiError
import com.minehosting.xeldev.id.core.common.toUiError
import com.minehosting.xeldev.id.network.DomainHelper
import com.minehosting.xeldev.id.network.NetworkInfoProvider
import com.minehosting.xeldev.id.tunnel.TunnelStatus
import com.minehosting.xeldev.id.ui.components.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun NetworkScreen() {
    val app = minehost()
    val scope = rememberCoroutineScope()
    val servers by app.serverRepository.observeAll().collectAsState(initial = emptyList())
    val selected by app.selectedServerId.collectAsState()
    val server = servers.firstOrNull { it.id == (selected ?: servers.firstOrNull()?.id) }
    val tunnels by app.tunnelManager.status.collectAsState()
    var error by remember { mutableStateOf<UiError?>(null) }
    var tcpResult by remember { mutableStateOf<String?>(null) }
    var publicIp by remember { mutableStateOf<String?>(null) }
    var domain by remember(server?.id) { mutableStateOf("") }
    var domainMsg by remember { mutableStateOf<String?>(null) }
    val ips = remember { NetworkInfoProvider.localIps() }

    LaunchedEffect(server?.id) { server?.let { domain = app.tunnelManager.savedDomain(it.id) ?: "" } }
    LaunchedEffect(server?.id) { while (true) { server?.let { app.tunnelManager.refresh(it.id) }; delay(3000) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Network", style = MaterialTheme.typography.headlineSmall)
        ServerPicker(servers, server?.id, { app.selectedServerId.value = it })
        ErrorBanner(error) { error = null }
        if (server == null) { Text("Buat server terlebih dahulu."); return@Column }
        val running = app.serverManager.isRunning(server.id)

        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Mode langsung (Direct)", style = MaterialTheme.typography.titleSmall)
            Text("Port server: ${server.port} (TCP)")
            if (ips.isEmpty()) Text("IP lokal: tidak terdeteksi") else ips.forEach { (n, ip) -> Text("IP lokal ($n): $ip:${server.port}") }
            Text("Pemain di jaringan Wi-Fi yang sama dapat memakai IP lokal. Koneksi dari internet membutuhkan IP publik, port forwarding di router, dan jaringan yang mengizinkan koneksi masuk (seluler umumnya memakai CGNAT dan tidak bisa).", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = running && ips.isNotEmpty(), onClick = {
                    scope.launch { tcpResult = "Memeriksa…"; val ok = NetworkInfoProvider.tcpReachable(ips.first().second, server.port); tcpResult = if (ok) "Port ${server.port} menerima koneksi TCP dari perangkat ini." else "Tidak ada listener di port ${server.port}." }
                }) { Text("Cek TCP lokal") }
                OutlinedButton(onClick = { scope.launch { publicIp = "Memeriksa…"; publicIp = NetworkInfoProvider.publicIp() ?: "Tidak tersedia" } }) { Text("IP publik") }
            }
            tcpResult?.let { Text(it) }
            publicIp?.let { Text("IP publik terdeteksi: $it (belum berarti server dapat dijangkau dari internet)", style = MaterialTheme.typography.bodySmall) }
        } }

        val st = tunnels[server.id] ?: TunnelStatus.Disconnected
        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Mode tunnel (bore → bore.pub)", style = MaterialTheme.typography.titleSmall)
            Text("Relay publik pihak ketiga tanpa jaminan layanan. Port publik berubah tiap koneksi.", style = MaterialTheme.typography.bodySmall)
            Text(when (st) {
                TunnelStatus.Disconnected -> "Status: terputus"
                TunnelStatus.Connecting -> "Status: menyambung…"
                is TunnelStatus.Connected -> "Status: tersambung — ${st.session.publicHost}:${st.session.publicPort}"
                is TunnelStatus.Failed -> "Status: gagal — ${st.message}"
            })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = running && st !is TunnelStatus.Connected && st != TunnelStatus.Connecting, onClick = {
                    scope.launch { try { app.tunnelManager.connect(server.id); error = null } catch (e: Exception) { if (e !is CancellationException) error = e.toUiError() } }
                }) { Text("Hubungkan") }
                OutlinedButton(enabled = st is TunnelStatus.Connected || st == TunnelStatus.Connecting, onClick = { scope.launch { app.tunnelManager.disconnect(server.id) } }) { Text("Putuskan") }
            }
            if (!running) Text("Jalankan server terlebih dahulu.", style = MaterialTheme.typography.bodySmall)
        } }

        Card { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Custom domain", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(domain, { domain = it }, label = { Text("Hostname (mis. mc.contoh.com)") }, singleLine = true)
            val valid = DomainHelper.isValidHostname(domain)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(enabled = valid, onClick = { scope.launch { app.tunnelManager.saveDomain(server.id, domain.trim().lowercase()); domainMsg = "Domain disimpan." } }) { Text("Simpan") }
                OutlinedButton(enabled = valid && publicIp != null && publicIp!!.contains('.'), onClick = {
                    scope.launch { val ok = DomainHelper.verifyA(domain, publicIp!!); domainMsg = if (ok) "A record mengarah ke IP publik Anda." else "A record belum mengarah ke $publicIp." }
                }) { Text("Verifikasi A") }
            }
            if (domain.isNotBlank() && !valid) Text("Hostname tidak valid.", color = MaterialTheme.colorScheme.error)
            domainMsg?.let { Text(it) }
            if (valid) {
                val text = when {
                    st is TunnelStatus.Connected -> DomainHelper.instructions(domain, st.session.publicHost, st.session.publicPort, false)
                    publicIp != null && publicIp!!.contains('.') -> DomainHelper.instructions(domain, publicIp!!, server.port, true)
                    else -> "Hubungkan tunnel atau cek IP publik terlebih dahulu; instruksi DNS dibuat dari endpoint nyata."
                }
                Text(text, style = MaterialTheme.typography.bodySmall)
                Text("Catatan: aplikasi tidak dapat memverifikasi SRV, dan domain belum dianggap terhubung hanya karena nama diketik.", style = MaterialTheme.typography.bodySmall)
            }
        } }
    }
}
