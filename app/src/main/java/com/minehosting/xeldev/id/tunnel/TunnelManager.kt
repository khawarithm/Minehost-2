package com.minehosting.xeldev.id.tunnel

import com.minehosting.xeldev.id.MinehostApplication
import com.minehosting.xeldev.id.core.common.AppException
import com.minehosting.xeldev.id.core.database.TunnelEntity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update

/** Mengelola tunnel per server. Provider dapat ditambah lewat [providerFactory]. */
class TunnelManager(private val app: MinehostApplication) {
    private val providers = HashMap<String, TunnelProvider>()
    private val _status = MutableStateFlow<Map<String, TunnelStatus>>(emptyMap())
    val status: StateFlow<Map<String, TunnelStatus>> = _status.asStateFlow()

    private fun providerFactory(): TunnelProvider = BoreTunnelProvider(app)

    suspend fun connect(serverId: String) {
        val s = app.serverRepository.get(serverId) ?: throw AppException("Server tidak ditemukan.")
        if (!app.serverManager.isRunning(serverId)) throw AppException("Jalankan server terlebih dahulu agar tunnel punya tujuan.")
        val provider = providers.getOrPut(serverId) { providerFactory() }
        _status.update { it + (serverId to TunnelStatus.Connecting) }
        try {
            val session = provider.connect(TunnelConfig(serverId, s.port))
            _status.update { it + (serverId to TunnelStatus.Connected(session)) }
        } catch (e: Exception) {
            _status.update { it + (serverId to TunnelStatus.Failed(e.message ?: "Gagal")) }
            throw e
        }
    }

    suspend fun disconnect(serverId: String) {
        providers[serverId]?.disconnect()
        providers.remove(serverId)
        _status.update { it + (serverId to TunnelStatus.Disconnected) }
    }

    /** Sinkronkan status dengan proses nyata (dipanggil berkala dari UI). */
    suspend fun refresh(serverId: String) {
        val p = providers[serverId] ?: return
        _status.update { it + (serverId to p.getStatus()) }
    }

    suspend fun savedDomain(serverId: String): String? =
        app.database.tunnelDao().observeForServer(serverId).first().firstOrNull()?.customDomain

    suspend fun saveDomain(serverId: String, domain: String?) {
        app.database.tunnelDao().upsert(TunnelEntity("tunnel-$serverId", serverId, "bore", domain, true))
    }
}
