package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ludexDataStore by preferencesDataStore(name = "ludex_settings")

class ThemePreferences(private val context: Context) {
    private val themeModeKey = stringPreferencesKey("theme_mode")
    private val accentThemeKey = stringPreferencesKey("accent_theme")
    private val isProCachedKey = booleanPreferencesKey("is_pro_cached")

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
}
