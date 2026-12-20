package com.minehosting.xeldev.id.core.common

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.minehosting.xeldev.id.core.database.AppSettingsDao
import com.minehosting.xeldev.id.core.database.AppSettingsEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("minehost_prefs")

/** Tema & Java default disimpan di Room (AppSettingsEntity); flag UI ringan di DataStore. */
class SettingsStore(private val context: Context, private val dao: AppSettingsDao) {
    private val notifAsked = booleanPreferencesKey("notif_asked")

    val settings: Flow<AppSettingsEntity> = dao.observe().map { it ?: AppSettingsEntity() }
    suspend fun current(): AppSettingsEntity = settings.first()
    suspend fun setTheme(theme: String) = dao.upsert(current().copy(theme = theme))
    suspend fun setDefaultJava(v: Int) = dao.upsert(current().copy(defaultJava = v))

    suspend fun notificationPermissionAsked(): Boolean = context.dataStore.data.first()[notifAsked] ?: false
    suspend fun markNotificationAsked() { context.dataStore.edit { it[notifAsked] = true } }
}
