package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Context.ludexDataStore by preferencesDataStore(name = "ludex_settings")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val accentThemeKey = stringPreferencesKey("accent_theme")
    private val isProCachedKey = booleanPreferencesKey("is_pro_cached")
    private val aiCoachUsageDateKey = stringPreferencesKey("ai_coach_usage_date")
    private val aiCoachUsageCountKey = intPreferencesKey("ai_coach_usage_count")
    private val offlineSavedGuideIdsKey = stringSetPreferencesKey("offline_saved_guide_ids")
    private val lastAppliedCacheVersionKey = intPreferencesKey("last_applied_cache_version")

    val themeMode: Flow<ThemeMode> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[themeModeKey]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
    }

    val accentTheme: Flow<AccentTheme> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[accentThemeKey]
        AccentTheme.entries.firstOrNull { it.name == raw } ?: AccentTheme.LIME
    }

    val isProCached: Flow<Boolean> = context.ludexDataStore.data.map { prefs ->
        prefs[isProCachedKey] ?: false
    }

    val aiCoachUsedToday: Flow<Int> = context.ludexDataStore.data.map { prefs ->
        val storedDate = prefs[aiCoachUsageDateKey]
        if (storedDate == todayDateKey()) {
            (prefs[aiCoachUsageCountKey] ?: 0).coerceAtLeast(0)
        } else {
            0
        }
    }

    val offlineSavedGuideIds: Flow<Set<String>> = context.ludexDataStore.data.map { prefs ->
        prefs[offlineSavedGuideIdsKey] ?: emptySet()
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.ludexDataStore.edit { prefs ->
            prefs[themeModeKey] = mode.name
        }
    }

    suspend fun setAccentTheme(accent: AccentTheme) {
        context.ludexDataStore.edit { prefs ->
            prefs[accentThemeKey] = accent.name
        }
    }

    suspend fun setProCached(isPro: Boolean) {
        context.ludexDataStore.edit { prefs ->
            prefs[isProCachedKey] = isPro
        }
    }

    suspend fun recordAiCoachQuestionAsked(): Int {
        val today = todayDateKey()
        var updatedCount = 1
        context.ludexDataStore.edit { prefs ->
            val currentCount = if (prefs[aiCoachUsageDateKey] == today) {
                (prefs[aiCoachUsageCountKey] ?: 0).coerceAtLeast(0)
            } else {
                0
            }
            updatedCount = currentCount + 1
            prefs[aiCoachUsageDateKey] = today
            prefs[aiCoachUsageCountKey] = updatedCount
        }
        return updatedCount
    }

    suspend fun setGuideSavedOffline(gameId: String, saved: Boolean) {
        val cleanId = gameId.trim().lowercase()
        if (cleanId.isEmpty()) return
        context.ludexDataStore.edit { prefs ->
            val current = prefs[offlineSavedGuideIdsKey]?.toMutableSet() ?: mutableSetOf()
            if (saved) current.add(cleanId) else current.remove(cleanId)
            prefs[offlineSavedGuideIdsKey] = current
        }
    }

    suspend fun getLastAppliedCacheVersion(): Int =
        context.ludexDataStore.data.first()[lastAppliedCacheVersionKey] ?: 0

    suspend fun setLastAppliedCacheVersion(version: Int) {
        context.ludexDataStore.edit { prefs ->
            prefs[lastAppliedCacheVersionKey] = version
        }
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
