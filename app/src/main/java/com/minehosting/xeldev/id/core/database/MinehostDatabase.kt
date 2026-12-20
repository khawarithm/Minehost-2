package com.minehosting.xeldev.id.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ServerEntity::class, RuntimeEntity::class, BackupEntity::class, TunnelEntity::class, AppSettingsEntity::class],
    version = 1,
    exportSchema = true
)
abstract class MinehostDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun runtimeDao(): RuntimeDao
    abstract fun backupDao(): BackupDao
    abstract fun tunnelDao(): TunnelDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        // Tambahkan Migration di sini saat version dinaikkan. Tidak memakai fallbackToDestructiveMigration.
        fun build(context: Context): MinehostDatabase =
            Room.databaseBuilder(context, MinehostDatabase::class.java, "minehost.db").build()
    }
}
