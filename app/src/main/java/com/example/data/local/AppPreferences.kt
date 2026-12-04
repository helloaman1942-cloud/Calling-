package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vivaDataStore: DataStore<Preferences> by preferencesDataStore(name = "viva_prefs")

data class VivaSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val autoReconnectEnabled: Boolean = true,
    val notifyOnDisconnect: Boolean = true,
    val notifyOnReconnect: Boolean = true,
    val findPhoneFlashlight: Boolean = true,
    val findPhoneVibrate: Boolean = true
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val NOTIFY_DISCONNECT = booleanPreferencesKey("notify_disconnect")
        val NOTIFY_RECONNECT = booleanPreferencesKey("notify_reconnect")
        val FIND_FLASHLIGHT = booleanPreferencesKey("find_flashlight")
        val FIND_VIBRATE = booleanPreferencesKey("find_vibrate")
    }

    val settingsFlow: Flow<VivaSettings> = context.vivaDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: AppThemeMode.SYSTEM.name
        val themeMode = AppThemeMode.entries.firstOrNull { it.name == themeStr } ?: AppThemeMode.SYSTEM
        VivaSettings(
            themeMode = themeMode,
            autoReconnectEnabled = prefs[Keys.AUTO_RECONNECT] ?: true,
            notifyOnDisconnect = prefs[Keys.NOTIFY_DISCONNECT] ?: true,
            notifyOnReconnect = prefs[Keys.NOTIFY_RECONNECT] ?: true,
            findPhoneFlashlight = prefs[Keys.FIND_FLASHLIGHT] ?: true,
            findPhoneVibrate = prefs[Keys.FIND_VIBRATE] ?: true
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.vivaDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.vivaDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setNotifyOnDisconnect(enabled: Boolean) {
        context.vivaDataStore.edit { it[Keys.NOTIFY_DISCONNECT] = enabled }
    }

    suspend fun setNotifyOnReconnect(enabled: Boolean) {
        context.vivaDataStore.edit { it[Keys.NOTIFY_RECONNECT] = enabled }
    }

    suspend fun setFindPhoneFlashlight(enabled: Boolean) {
        context.vivaDataStore.edit { it[Keys.FIND_FLASHLIGHT] = enabled }
    }

    suspend fun setFindPhoneVibrate(enabled: Boolean) {
        context.vivaDataStore.edit { it[Keys.FIND_VIBRATE] = enabled }
    }
}
