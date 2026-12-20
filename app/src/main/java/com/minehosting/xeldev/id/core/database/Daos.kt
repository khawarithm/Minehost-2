package com.minehosting.xeldev.id.core.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun get(id: String): ServerEntity?

    @Query("SELECT port FROM servers")
    suspend fun usedPorts(): List<Int>

    @Insert suspend fun insert(server: ServerEntity)
    @Update suspend fun update(server: ServerEntity)
    @Query("DELETE FROM servers WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface RuntimeDao {
    @Query("SELECT * FROM runtime WHERE id = 1") fun observe(): Flow<RuntimeEntity?>
    @Upsert suspend fun upsert(entity: RuntimeEntity)
}

@Dao
interface BackupDao {
    @Query("SELECT * FROM backups WHERE serverId = :serverId ORDER BY createdAt DESC")
    fun observeForServer(serverId: String): Flow<List<BackupEntity>>
    @Insert suspend fun insert(backup: BackupEntity)
    @Query("DELETE FROM backups WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface TunnelDao {
    @Query("SELECT * FROM tunnels WHERE serverId = :serverId") fun observeForServer(serverId: String): Flow<List<TunnelEntity>>
    @Upsert suspend fun upsert(tunnel: TunnelEntity)
    @Query("DELETE FROM tunnels WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface AppSettingsDao {
    @Query("SELECT * FROM app_settings WHERE id = 1") fun observe(): Flow<AppSettingsEntity?>
    @Upsert suspend fun upsert(settings: AppSettingsEntity)
}
