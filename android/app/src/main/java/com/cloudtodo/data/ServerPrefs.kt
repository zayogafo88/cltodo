package com.cloudtodo.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.cloudtodo.BuildConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "cloudtodo_prefs")

data class GeneralPrefs(
    val addTaskAtTop: Boolean = true,
    val moveStarredToTop: Boolean = true,
    val playSoundOnComplete: Boolean = true,
    val confirmBeforeDelete: Boolean = true,
    val showDueTodayInMyDay: Boolean = true,
    val detectDateInTitle: Boolean = true,
    val removeDateFromTitle: Boolean = false,
    /** "system" | "monday" | "sunday" */
    val startOfWeek: String = "system"
)

data class ListSortPref(
    /** "none" | "importance" | "due_date" | "my_day" | "alphabetical" | "created_date" */
    val sortBy: String = "none",
    val ascending: Boolean = false
)

class ServerPrefs(private val context: Context) {
    private val keyServerUrl = stringPreferencesKey("server_url")
    private val keyToken = stringPreferencesKey("bearer_token")
    private val keyUserId = stringPreferencesKey("user_id")
    private val keyUsername = stringPreferencesKey("username")
    private val keySyncCursor = longPreferencesKey("sync_cursor")
    private val keyFontScale = floatPreferencesKey("font_scale")
    private val keyThemeMode = stringPreferencesKey("theme_mode")
    private val keyWidgetScope = stringPreferencesKey("widget_scope")
    private val keyGuestMode = booleanPreferencesKey("guest_mode")

    // General Microsoft To Do settings
    private val keyAddTaskAtTop = booleanPreferencesKey("pref_add_task_at_top")
    private val keyMoveStarredToTop = booleanPreferencesKey("pref_move_starred_to_top")
    private val keyPlaySoundOnComplete = booleanPreferencesKey("pref_play_sound_on_complete")
    private val keyConfirmBeforeDelete = booleanPreferencesKey("pref_confirm_before_delete")
    private val keyShowDueTodayInMyDay = booleanPreferencesKey("pref_show_due_today_in_my_day")
    private val keyDetectDateInTitle = booleanPreferencesKey("pref_detect_date_in_title")
    private val keyRemoveDateFromTitle = booleanPreferencesKey("pref_remove_date_from_title")
    private val keyStartOfWeek = stringPreferencesKey("pref_start_of_week")

    val serverUrl: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[keyServerUrl]?.takeIf { it.isNotBlank() } ?: BuildConfig.DEFAULT_SERVER_URL
    }

    val token: Flow<String?> = context.dataStore.data.map { prefs -> prefs[keyToken] }
    val guestMode: Flow<Boolean> = context.dataStore.data.map { prefs -> prefs[keyGuestMode] ?: false }
    val userId: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyUserId] ?: "" }
    val username: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyUsername] ?: "" }
    val syncCursor: Flow<Long> = context.dataStore.data.map { prefs -> prefs[keySyncCursor] ?: 0L }
    val fontScale: Flow<Float> = context.dataStore.data.map { prefs -> prefs[keyFontScale] ?: 1.05f }
    /** "system" | "light" | "dark" */
    val themeMode: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyThemeMode] ?: "system" }
    /** Initial default scope for newly placed widgets */
    val widgetScope: Flow<String> = context.dataStore.data.map { prefs -> prefs[keyWidgetScope] ?: "myday" }

    val generalPrefs: Flow<GeneralPrefs> = context.dataStore.data.map { prefs ->
        GeneralPrefs(
            addTaskAtTop = prefs[keyAddTaskAtTop] ?: true,
            moveStarredToTop = prefs[keyMoveStarredToTop] ?: true,
            playSoundOnComplete = prefs[keyPlaySoundOnComplete] ?: true,
            confirmBeforeDelete = prefs[keyConfirmBeforeDelete] ?: true,
            showDueTodayInMyDay = prefs[keyShowDueTodayInMyDay] ?: true,
            detectDateInTitle = prefs[keyDetectDateInTitle] ?: true,
            removeDateFromTitle = prefs[keyRemoveDateFromTitle] ?: false,
            startOfWeek = prefs[keyStartOfWeek] ?: "system"
        )
    }

    fun observeListSort(listKey: String): Flow<ListSortPref> {
        val kBy = stringPreferencesKey("sort_by_$listKey")
        val kAsc = booleanPreferencesKey("sort_asc_$listKey")
        return context.dataStore.data.map { prefs ->
            ListSortPref(
                sortBy = prefs[kBy] ?: "none",
                ascending = prefs[kAsc] ?: false
            )
        }
    }

    suspend fun saveListSort(listKey: String, sortBy: String, ascending: Boolean) {
        val kBy = stringPreferencesKey("sort_by_$listKey")
        val kAsc = booleanPreferencesKey("sort_asc_$listKey")
        context.dataStore.edit { prefs ->
            if (sortBy == "none") {
                prefs.remove(kBy)
                prefs.remove(kAsc)
            } else {
                prefs[kBy] = sortBy
                prefs[kAsc] = ascending
            }
        }
    }

    suspend fun saveGeneralFlag(key: String, value: Boolean) {
        context.dataStore.edit { prefs ->
            when (key) {
                "addTaskAtTop" -> prefs[keyAddTaskAtTop] = value
                "moveStarredToTop" -> prefs[keyMoveStarredToTop] = value
                "playSoundOnComplete" -> prefs[keyPlaySoundOnComplete] = value
                "confirmBeforeDelete" -> prefs[keyConfirmBeforeDelete] = value
                "showDueTodayInMyDay" -> prefs[keyShowDueTodayInMyDay] = value
                "detectDateInTitle" -> prefs[keyDetectDateInTitle] = value
                "removeDateFromTitle" -> prefs[keyRemoveDateFromTitle] = value
            }
        }
    }

    suspend fun saveStartOfWeek(mode: String) {
        val allowed = setOf("system", "sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")
        val safe = if (mode in allowed) mode else "system"
        context.dataStore.edit { it[keyStartOfWeek] = safe }
    }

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

    suspend fun setGuestMode(enabled: Boolean) {
        context.dataStore.edit { it[keyGuestMode] = enabled }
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
