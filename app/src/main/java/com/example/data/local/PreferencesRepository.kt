package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.folioDataStore by preferencesDataStore(name = "folio_preferences")

data class UserPreferences(
    val dynamicColorEnabled: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val lastSyncTimestamp: Long = 0L
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color_enabled")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_SYNC = longPreferencesKey("last_sync_timestamp")
    }

    val userPreferences: Flow<UserPreferences> = context.folioDataStore.data.map { prefs ->
        val modeRaw = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val mode = runCatching { ThemeMode.valueOf(modeRaw) }.getOrDefault(ThemeMode.SYSTEM)
        UserPreferences(
            dynamicColorEnabled = prefs[Keys.DYNAMIC_COLOR] ?: true,
            themeMode = mode,
            lastSyncTimestamp = prefs[Keys.LAST_SYNC] ?: 0L
        )
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        context.folioDataStore.edit { it[Keys.DYNAMIC_COLOR] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.folioDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLastSyncTimestamp(timestamp: Long) {
        context.folioDataStore.edit { it[Keys.LAST_SYNC] = timestamp }
    }
}
