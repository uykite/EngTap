package com.engtap.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.engTapDataStore: DataStore<Preferences> by preferencesDataStore(name = "engtap_settings")

enum class TranslatorMode(val labelRu: String, val shortLabel: String) {
    GOOGLE_ONLINE("Google Переводчик", "Google"),
    GEMINI_NANO("Gemini Nano (локально)", "Gemini Nano"),
    DEEPL_WITH_FALLBACK("DeepL API", "DeepL"),
    MLKIT_OFFLINE("ML Kit (Офлайн)", "ML Kit")
}

enum class OverlayVisibilityMode(val labelRu: String) {
    SELECTED_APPS("Только выбранные"),
    ALWAYS("Везде")
}

enum class ThemeMode(val labelRu: String) {
    DARK("Тёмная"),
    SYSTEM("Системная"),
    LIGHT("Светлая")
}

val DEFAULT_ALLOWED_OVERLAY_PACKAGES: Set<String> = setOf(
    "com.twitter.android",
    "com.twitter.android.lite",
    "com.x.android"
)

data class AppSettings(
    val autoSaveOverlay: Boolean = false,
    val translatorMode: TranslatorMode = TranslatorMode.GOOGLE_ONLINE,
    val deepLApiKey: String = "",
    val overlayEnabledInApp: Boolean = true,
    val overlayVisibilityMode: OverlayVisibilityMode = OverlayVisibilityMode.SELECTED_APPS,
    val overlayAllowedPackages: Set<String> = DEFAULT_ALLOWED_OVERLAY_PACKAGES,
    val overlayBubbleYRatio: Float = 0.45f,
    val overlayBubbleOnRight: Boolean = true,
    val darkThemeMode: ThemeMode = ThemeMode.DARK,
    val trainingSessionLength: Int = 10,
    val trainingDirection: String = "EN_TO_RU",
    val trainingAutoSpeak: Boolean = true,
    val autoUpdateEnabled: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val AUTO_SAVE_OVERLAY = booleanPreferencesKey("auto_save_overlay")
        val TRANSLATOR_MODE = stringPreferencesKey("translator_mode")
        val DEEPL_API_KEY = stringPreferencesKey("deepl_api_key")
        val OVERLAY_ENABLED_IN_APP = booleanPreferencesKey("overlay_enabled_in_app")
        val OVERLAY_VISIBILITY_MODE = stringPreferencesKey("overlay_visibility_mode")
        val OVERLAY_ALLOWED_PACKAGES = stringSetPreferencesKey("overlay_allowed_packages")
        val OVERLAY_BUBBLE_Y_RATIO = floatPreferencesKey("overlay_bubble_y_ratio")
        val OVERLAY_BUBBLE_ON_RIGHT = booleanPreferencesKey("overlay_bubble_on_right")
        val DARK_THEME_MODE = stringPreferencesKey("dark_theme_mode")
        val TRAINING_SESSION_LENGTH = intPreferencesKey("training_session_length")
        val TRAINING_DIRECTION = stringPreferencesKey("training_direction")
        val TRAINING_AUTO_SPEAK = booleanPreferencesKey("training_auto_speak")
        val AUTO_UPDATE_ENABLED = booleanPreferencesKey("auto_update_enabled")
    }

    val settingsFlow: Flow<AppSettings> = context.engTapDataStore.data.map { prefs ->
        val mode = prefs[Keys.TRANSLATOR_MODE]
            ?.let { raw -> runCatching { TranslatorMode.valueOf(raw) }.getOrNull() }
            ?: TranslatorMode.GOOGLE_ONLINE
        val visibilityMode = prefs[Keys.OVERLAY_VISIBILITY_MODE]
            ?.let { raw -> runCatching { OverlayVisibilityMode.valueOf(raw) }.getOrNull() }
            ?: OverlayVisibilityMode.SELECTED_APPS
        val allowedPackages = prefs[Keys.OVERLAY_ALLOWED_PACKAGES] ?: DEFAULT_ALLOWED_OVERLAY_PACKAGES
        val theme = prefs[Keys.DARK_THEME_MODE]
            ?.let { raw -> runCatching { ThemeMode.valueOf(raw) }.getOrNull() }
            ?: ThemeMode.DARK
        AppSettings(
            autoSaveOverlay = prefs[Keys.AUTO_SAVE_OVERLAY] ?: false,
            translatorMode = mode,
            deepLApiKey = prefs[Keys.DEEPL_API_KEY] ?: "",
            overlayEnabledInApp = prefs[Keys.OVERLAY_ENABLED_IN_APP] ?: true,
            overlayVisibilityMode = visibilityMode,
            overlayAllowedPackages = allowedPackages,
            overlayBubbleYRatio = (prefs[Keys.OVERLAY_BUBBLE_Y_RATIO] ?: 0.45f).coerceIn(0.08f, 0.88f),
            overlayBubbleOnRight = prefs[Keys.OVERLAY_BUBBLE_ON_RIGHT] ?: true,
            darkThemeMode = theme,
            trainingSessionLength = (prefs[Keys.TRAINING_SESSION_LENGTH] ?: 10).coerceIn(5, 20),
            trainingDirection = prefs[Keys.TRAINING_DIRECTION] ?: "EN_TO_RU",
            trainingAutoSpeak = prefs[Keys.TRAINING_AUTO_SPEAK] ?: true,
            autoUpdateEnabled = prefs[Keys.AUTO_UPDATE_ENABLED] ?: true
        )
    }

    suspend fun getSettings(): AppSettings = settingsFlow.first()

    suspend fun setAutoSaveOverlay(enabled: Boolean) {
        context.engTapDataStore.edit { it[Keys.AUTO_SAVE_OVERLAY] = enabled }
    }

    suspend fun setTranslatorMode(mode: TranslatorMode) {
        context.engTapDataStore.edit { it[Keys.TRANSLATOR_MODE] = mode.name }
    }

    suspend fun setDeepLApiKey(apiKey: String) {
        context.engTapDataStore.edit { it[Keys.DEEPL_API_KEY] = apiKey.trim() }
    }

    suspend fun setOverlayEnabledInApp(enabled: Boolean) {
        context.engTapDataStore.edit { it[Keys.OVERLAY_ENABLED_IN_APP] = enabled }
    }

    suspend fun setOverlayVisibilityMode(mode: OverlayVisibilityMode) {
        context.engTapDataStore.edit { it[Keys.OVERLAY_VISIBILITY_MODE] = mode.name }
    }

    suspend fun setOverlayAllowedPackages(packages: Set<String>) {
        context.engTapDataStore.edit { it[Keys.OVERLAY_ALLOWED_PACKAGES] = packages }
    }

    suspend fun setOverlayBubblePosition(yRatio: Float, onRight: Boolean) {
        context.engTapDataStore.edit {
            it[Keys.OVERLAY_BUBBLE_Y_RATIO] = yRatio.coerceIn(0.08f, 0.88f)
            it[Keys.OVERLAY_BUBBLE_ON_RIGHT] = onRight
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.engTapDataStore.edit { it[Keys.DARK_THEME_MODE] = mode.name }
    }

    suspend fun setTrainingSessionLength(length: Int) {
        context.engTapDataStore.edit { it[Keys.TRAINING_SESSION_LENGTH] = length.coerceIn(5, 20) }
    }

    suspend fun setTrainingDirection(directionName: String) {
        context.engTapDataStore.edit { it[Keys.TRAINING_DIRECTION] = directionName }
    }

    suspend fun setTrainingAutoSpeak(enabled: Boolean) {
        context.engTapDataStore.edit { it[Keys.TRAINING_AUTO_SPEAK] = enabled }
    }

    suspend fun setAutoUpdateEnabled(enabled: Boolean) {
        context.engTapDataStore.edit { it[Keys.AUTO_UPDATE_ENABLED] = enabled }
    }
}
