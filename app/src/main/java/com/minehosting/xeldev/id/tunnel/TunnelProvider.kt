package com.minehosting.xeldev.id.tunnel

data class TunnelConfig(val serverId: String, val localPort: Int)
data class TunnelSession(val publicHost: String, val publicPort: Int)

sealed interface TunnelStatus {
    data object Disconnected : TunnelStatus
    data object Connecting : TunnelStatus
    data class Connected(val session: TunnelSession) : TunnelStatus
    data class Failed(val message: String) : TunnelStatus
}

/** Provider harus meneruskan TCP. Status Connected hanya boleh dilaporkan setelah endpoint publik benar-benar diterima. */
interface TunnelProvider {
    val id: String
    val displayName: String
    suspend fun connect(config: TunnelConfig): TunnelSession
    suspend fun disconnect()
    suspend fun getStatus(): TunnelStatus
}
