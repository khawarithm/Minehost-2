package com.minehosting.xeldev.id.server

data class ServerLiveInfo(
    val ready: Boolean = false,
    val players: Set<String> = emptySet(),
    val maxPlayers: Int? = null,
    val onlineFromList: Int? = null,
    val tps: Double? = null
) {
    val playerCount: Int? get() = if (ready) (onlineFromList ?: players.size) else null
}

/** Mengurai output console Minecraft untuk status; nilai yang tak terdeteksi tetap null (ditampilkan N/A). */
object LiveInfoParser {
    private val done = Regex("Done \\([0-9.,]+s\\)! For help")
    private val joined = Regex("\\]: (\\S+) joined the game")
    private val left = Regex("\\]: (\\S+) left the game")
    private val list = Regex("There are (\\d+) of a max of (\\d+) players online")
    private val tpsRe = Regex("TPS from last[^:]*:\\s*[*]?([0-9]+(?:\\.[0-9]+)?)")

    fun apply(info: ServerLiveInfo, line: String): ServerLiveInfo {
        if (done.containsMatchIn(line)) return info.copy(ready = true)
        joined.find(line)?.let { return info.copy(players = info.players + it.groupValues[1], onlineFromList = null) }
        left.find(line)?.let { return info.copy(players = info.players - it.groupValues[1], onlineFromList = null) }
        list.find(line)?.let {
            return info.copy(onlineFromList = it.groupValues[1].toInt(), maxPlayers = it.groupValues[2].toInt())
        }
        tpsRe.find(line)?.let { return info.copy(tps = it.groupValues[1].toDoubleOrNull()) }
        return info
    }
}
