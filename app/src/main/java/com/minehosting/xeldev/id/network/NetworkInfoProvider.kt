package com.minehosting.xeldev.id.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

object NetworkInfoProvider {
    /** Alamat IPv4 lokal (bukan loopback) beserta nama interface. */
    fun localIps(): List<Pair<String, String>> = try {
        NetworkInterface.getNetworkInterfaces().toList().filter { it.isUp && !it.isLoopback }.flatMap { ni ->
            ni.inetAddresses.toList().filterIsInstance<Inet4Address>().filter { !it.isLoopbackAddress }.map { ni.name to (it.hostAddress ?: "") }
        }
    } catch (_: Exception) { emptyList() }

    /** Cek koneksi TCP. Hasil sukses hanya membuktikan ada listener pada host:port dari titik pandang perangkat ini. */
    suspend fun tcpReachable(host: String, port: Int, timeoutMs: Int = 3000): Boolean = withContext(Dispatchers.IO) {
        try { Socket().use { it.connect(InetSocketAddress(host, port), timeoutMs); true } } catch (_: Exception) { false }
    }

    /** IP publik dari api.ipify.org. BUKAN bukti server dapat dijangkau dari internet (CGNAT/firewall). */
    suspend fun publicIp(): String? = withContext(Dispatchers.IO) {
        try { com.minehosting.xeldev.id.core.common.Http.getString("https://api.ipify.org").trim() } catch (_: Exception) { null }
    }
}
