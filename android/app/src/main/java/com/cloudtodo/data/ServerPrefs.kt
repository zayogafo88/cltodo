package com.cloudtodo.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cloudtodo.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cloudtodo_prefs")

class ServerPrefs(private val context: Context) {
    private val keyServerUrl = stringPreferencesKey("server_url")
    private val keyToken = stringPreferencesKey("bearer_token")
    private val keyUserId = stringPreferencesKey("user_id")
    private val keyUsername = stringPreferencesKey("username")
    private val keySyncCursor = longPreferencesKey("sync_cursor")
    private val keyFontScale = floatPreferencesKey("font_scale")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyWidgetScope = stringPreferencesKey("widget_scope")

    val serverUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[keyServerUrl]?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_SERVER_URL
    }

    val token: Flow<String?> = context.dataStore.data.map { prefs -> prefs[keyToken] }
    val userId: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyUserId] ?: "" }
    val username: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyUsername] ?: "" }
    val syncCursor: Flow<Long> = context.dataStore.data.map { prefs -> prefs[keySyncCursor] ?: 0L }
    val fontScale: Flow<Float> = context.dataStore.data.map { prefs -> prefs[keyFontScale] ?: 1.05f }
    /** "system" | "light" | "dark" */
    val themeMode: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyThemeMode] ?: "system" }
    /** "myday" | "all" */
    val widgetScope: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyWidgetScope] ?: "myday" }

    suspend fun saveServerUrl(url: String) {
        val normalized = url.trim().trimEnd('/')
        context.dataStore.edit { it[keyServerUrl] = normalized }
    }

    suspend fun saveSession(token: String?, userId: String = "", username: String = "") {
        context.dataStore.edit {
            if (token == null) {
                it.remove(keyToken)
                it.remove(keyUserId)
                it.remove(keyUsername)
            } else {
                it[keyToken] = token
                it[keyUserId] = userId
                it[keyUsername] = username
            }
        }
    }

    suspend fun saveSyncCursor(cursor: Long) {
        context.dataStore.edit { it[keySyncCursor] = cursor }
    }

    suspend fun saveFontScale(scale: Float) {
        context.dataStore.edit { it[keyFontScale] = scale.coerceIn(0.9f, 1.3f) }
    }

    suspend fun saveThemeMode(mode: String) {
        val safe = if (mode in setOf("system", "light", "dark")) mode else "system"
        context.dataStore.edit { it[keyThemeMode] = safe }
    }

    suspend fun saveWidgetScope(scope: String) {
        context.dataStore.edit { it[keyWidgetScope] = scope }
    }

    suspend fun cycleWidgetScope(availableScopes: List<String>): String {
        var next = availableScopes.firstOrNull() ?: "myday"
        context.dataStore.edit { prefs ->
            val current = prefs[keyWidgetScope] ?: "myday"
            val idx = availableScopes.indexOf(current)
            next = if (idx >= 0 && availableScopes.isNotEmpty()) {
                availableScopes[(idx + 1) % availableScopes.size]
            } else {
                availableScopes.firstOrNull() ?: "myday"
            }
            prefs[keyWidgetScope] = next
        }
        return next
    }
}
