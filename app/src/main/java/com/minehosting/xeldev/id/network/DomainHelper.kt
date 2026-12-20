package com.minehosting.xeldev.id.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress

object DomainHelper {
    private val label = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$")

    fun isValidHostname(host: String): Boolean {
        val h = host.trim().lowercase().trimEnd('.')
        if (h.length > 253 || !h.contains('.')) return false
        return h.split('.').all { label.matches(it) } && !h.substringAfterLast('.').all { it.isDigit() }
    }

    /** Instruksi DNS berdasarkan endpoint sebenarnya yang diberikan (tunnel atau IP publik). */
    fun instructions(domain: String, endpointHost: String, endpointPort: Int, endpointIsIp: Boolean): String {
        val d = domain.trim().lowercase()
        return buildString {
            if (endpointIsIp) {
                appendLine("A record (IPv4):   $d  →  $endpointHost")
                appendLine("AAAA record (IPv6): gunakan hanya jika Anda punya alamat IPv6 publik yang benar-benar menjangkau perangkat.")
                if (endpointPort != 25565) appendLine("SRV record:        _minecraft._tcp.$d  0 5 $endpointPort $d.")
            } else {
                appendLine("SRV record:        _minecraft._tcp.$d  0 5 $endpointPort $endpointHost.")
                appendLine("(Port tunnel dapat berubah tiap koneksi; perbarui SRV jika port berubah.)")
            }
            appendLine()
            appendLine("Pemain terhubung ke: $d" + if (endpointIsIp && endpointPort != 25565) " (SRV memberi tahu port $endpointPort)" else "")
        }
    }

    /** Verifikasi A/AAAA: apakah [domain] me-resolve ke [expectedIp]. SRV tidak dapat diverifikasi di sini. */
    suspend fun verifyA(domain: String, expectedIp: String): Boolean = withContext(Dispatchers.IO) {
        try { InetAddress.getAllByName(domain.trim()).any { it.hostAddress == expectedIp } } catch (_: Exception) { false }
    }
}
