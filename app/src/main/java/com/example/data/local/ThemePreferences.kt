package com.example.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AccentTheme
import com.example.ui.theme.CardDensity
import com.example.ui.theme.DarkSurfaceStyle
import com.example.ui.theme.TextScaleOption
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
    private val customAccentHueKey = floatPreferencesKey("custom_accent_hue")
    private val customAccentSaturationKey = floatPreferencesKey("custom_accent_saturation")
    private val darkSurfaceStyleKey = stringPreferencesKey("dark_surface_style")
    private val cardDensityKey = stringPreferencesKey("card_density")
    private val textScaleKey = stringPreferencesKey("text_scale_option")
    private val isProCachedKey = booleanPreferencesKey("is_pro_cached")
    private val aiCoachUsageDateKey = stringPreferencesKey("ai_coach_usage_date")
    private val aiCoachUsageCountKey = intPreferencesKey("ai_coach_usage_count")
    private val offlineSavedGuideIdsKey = stringSetPreferencesKey("offline_saved_guide_ids")
    private val lastAppliedCacheVersionKey = intPreferencesKey("last_applied_cache_version")
    private val followedStudioKeysKey = stringSetPreferencesKey("followed_studio_keys")
    private val aiCoachAdCreditsKey = intPreferencesKey("ai_coach_ad_credits")
    private val fpsOptimizerAdCreditsKey = intPreferencesKey("fps_optimizer_ad_credits")

    companion object {
        val DEFAULT_FOLLOWED_STUDIOS = setOf("playstation", "rockstar_games")
        const val DEFAULT_CUSTOM_HUE = 84f
        const val DEFAULT_CUSTOM_SATURATION = 0.78f
    }

    val themeMode: Flow<ThemeMode> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[themeModeKey]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.DARK
    }

    val accentTheme: Flow<AccentTheme> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[accentThemeKey]
        AccentTheme.entries.firstOrNull { it.name == raw } ?: AccentTheme.LIME
    }

    val customAccentHue: Flow<Float> = context.ludexDataStore.data.map { prefs ->
        (prefs[customAccentHueKey] ?: DEFAULT_CUSTOM_HUE).coerceIn(0f, 360f)
    }

    val customAccentSaturation: Flow<Float> = context.ludexDataStore.data.map { prefs ->
        (prefs[customAccentSaturationKey] ?: DEFAULT_CUSTOM_SATURATION).coerceIn(0.2f, 1f)
    }

    val darkSurfaceStyle: Flow<DarkSurfaceStyle> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[darkSurfaceStyleKey]
        DarkSurfaceStyle.entries.firstOrNull { it.name == raw } ?: DarkSurfaceStyle.SLATE
    }

    val cardDensity: Flow<CardDensity> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[cardDensityKey]
        CardDensity.entries.firstOrNull { it.name == raw } ?: CardDensity.COMFORTABLE
    }

    val textScale: Flow<TextScaleOption> = context.ludexDataStore.data.map { prefs ->
        val raw = prefs[textScaleKey]
        TextScaleOption.entries.firstOrNull { it.name == raw } ?: TextScaleOption.DEFAULT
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

    val followedStudioKeys: Flow<Set<String>> = context.ludexDataStore.data.map { prefs ->
        prefs[followedStudioKeysKey] ?: DEFAULT_FOLLOWED_STUDIOS
    }

    val aiCoachAdCredits: Flow<Int> = context.ludexDataStore.data.map { prefs ->
        (prefs[aiCoachAdCreditsKey] ?: 0).coerceAtLeast(0)
    }

    val fpsOptimizerAdCredits: Flow<Int> = context.ludexDataStore.data.map { prefs ->
        (prefs[fpsOptimizerAdCreditsKey] ?: 0).coerceAtLeast(0)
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

    suspend fun setCustomAccentColor(hue: Float, saturation: Float) {
        context.ludexDataStore.edit { prefs ->
            prefs[customAccentHueKey] = hue.coerceIn(0f, 360f)
            prefs[customAccentSaturationKey] = saturation.coerceIn(0.2f, 1f)
            prefs[accentThemeKey] = AccentTheme.CUSTOM.name
        }
    }

    suspend fun setDarkSurfaceStyle(style: DarkSurfaceStyle) {
        context.ludexDataStore.edit { prefs ->
            prefs[darkSurfaceStyleKey] = style.name
        }
    }

    suspend fun setCardDensity(density: CardDensity) {
        context.ludexDataStore.edit { prefs ->
            prefs[cardDensityKey] = density.name
        }
    }

    suspend fun setTextScale(scale: TextScaleOption) {
        context.ludexDataStore.edit { prefs ->
            prefs[textScaleKey] = scale.name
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

    suspend fun setFollowedStudioKeys(keys: Set<String>) {
        context.ludexDataStore.edit { prefs ->
            prefs[followedStudioKeysKey] = keys
        }
    }

    suspend fun grantAiCoachAdCredit(): Int {
        var updated = 1
        context.ludexDataStore.edit { prefs ->
            updated = ((prefs[aiCoachAdCreditsKey] ?: 0).coerceAtLeast(0) + 1)
            prefs[aiCoachAdCreditsKey] = updated
        }
        return updated
    }

    suspend fun consumeAiCoachAdCredit(): Int {
        var updated = 0
        context.ludexDataStore.edit { prefs ->
            updated = ((prefs[aiCoachAdCreditsKey] ?: 0) - 1).coerceAtLeast(0)
            prefs[aiCoachAdCreditsKey] = updated
        }
        return updated
    }

    suspend fun grantFpsOptimizerAdCredit(): Int {
        var updated = 1
        context.ludexDataStore.edit { prefs ->
            updated = ((prefs[fpsOptimizerAdCreditsKey] ?: 0).coerceAtLeast(0) + 1)
            prefs[fpsOptimizerAdCreditsKey] = updated
        }
        return updated
    }

    suspend fun consumeFpsOptimizerAdCredit(): Int {
        var updated = 0
        context.ludexDataStore.edit { prefs ->
            updated = ((prefs[fpsOptimizerAdCreditsKey] ?: 0) - 1).coerceAtLeast(0)
            prefs[fpsOptimizerAdCreditsKey] = updated
        }
        return updated
    }

    private fun todayDateKey(): String =
        SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
}
