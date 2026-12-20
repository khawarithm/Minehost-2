package com.minehosting.xeldev.id.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val software: String,
    val mcVersion: String,
    val javaVersion: Int,
    val ramMb: Int,
    val port: Int,
    val directory: String,
    val status: String,
    val pid: Int?,
    val createdAt: Long,
    val lastStartAt: Long?,
    val lastStopAt: Long?
)

@Entity(tableName = "runtime")
data class RuntimeEntity(
    @PrimaryKey val id: Int = 1,
    val state: String,
    val debianVersion: String?,
    val installedAt: Long?,
    val lastHealthCheckAt: Long?
)

@Entity(tableName = "backups")
data class BackupEntity(
    @PrimaryKey val id: String,
    val serverId: String,
    val filePath: String,
    val sizeBytes: Long,
    val createdAt: Long
)

@Entity(tableName = "tunnels")
data class TunnelEntity(
    @PrimaryKey val id: String,
    val serverId: String,
    val provider: String,
    val customDomain: String?,
    val enabled: Boolean
    // Token/kredensial TIDAK disimpan di sini; akan memakai Keystore-backed storage.
)

@Entity(tableName = "app_settings")
data class AppSettingsEntity(
    @PrimaryKey val id: Int = 1,
    val theme: String = "SYSTEM",
    val defaultJava: Int = 21
)
