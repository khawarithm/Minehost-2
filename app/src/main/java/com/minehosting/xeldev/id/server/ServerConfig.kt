package com.minehosting.xeldev.id.server

import com.minehosting.xeldev.id.core.model.ServerSoftware

data class ServerConfig(
    val name: String,
    val software: ServerSoftware,
    val mcVersion: String,
    val ramMb: Int,
    val port: Int,
    val javaVersion: Int? = null // null = otomatis sesuai versi Minecraft
)
