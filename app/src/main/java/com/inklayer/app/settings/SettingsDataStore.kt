package com.inklayer.app.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.inklayer.app.meaning.KnownLanguage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "inklayer_settings")

enum class ToolbarOrientation { HORIZONTAL, VERTICAL }
enum class AppTheme { DARK, LIGHT }

data class AppSettings(
    val floatingButtonX: Int = -1,
    val floatingButtonY: Int = 200,
    val defaultPenColor: Long = 0xFF3A86FF,
    val defaultPenWidth: Float = 6f,
    val toolbarOrientation: ToolbarOrientation = ToolbarOrientation.HORIZONTAL,
    /** The toolbar shrinks to a small pill at the screen edge, and fades, while it is not used. */
    val smallToolbar: Boolean = true,
    val toolbarOnRight: Boolean = true,
    /** Distance from the top, as a share of the screen height. */
    val toolbarHeight: Float = 0.3f,
    val theme: AppTheme = AppTheme.DARK,
    val startOverlayOnBoot: Boolean = false,
    /** Each app keeps its own ink; switching apps swaps it (needs the accessibility service). */
    val separateInkPerApp: Boolean = true,
    /** Language tags that text is explained in, depending on the language of the text. */
    val meaningLanguage: String = "ar",
    val meaningLanguageForEnglish: String = "en",
    val meaningLanguageForArabic: String = "en"
) {
    fun meaningLanguageFor(textLanguage: String): String = when (KnownLanguage.fromLabel(textLanguage)) {
        KnownLanguage.ENGLISH -> meaningLanguageForEnglish
        KnownLanguage.ARABIC -> meaningLanguageForArabic
        else -> meaningLanguage
    }
}

class SettingsRepository(private val context: Context) {
    private object Keys {
        val BUTTON_X = intPreferencesKey("floating_button_x")
        val BUTTON_Y = intPreferencesKey("floating_button_y")
        val PEN_COLOR = longPreferencesKey("default_pen_color")
        val PEN_WIDTH = floatPreferencesKey("default_pen_width")
        val TOOLBAR_ORIENTATION = stringPreferencesKey("toolbar_orientation")
        val SMALL_TOOLBAR = booleanPreferencesKey("small_toolbar")
        val TOOLBAR_ON_RIGHT = booleanPreferencesKey("toolbar_on_right")
        val TOOLBAR_HEIGHT = floatPreferencesKey("toolbar_height")
        val THEME = stringPreferencesKey("theme")
        val START_ON_BOOT = booleanPreferencesKey("start_overlay_on_boot")
        val INK_PER_APP = booleanPreferencesKey("separate_ink_per_app")
        val MEANING_LANGUAGE = stringPreferencesKey("meaning_language")
        val MEANING_LANGUAGE_EN = stringPreferencesKey("meaning_language_for_en")
        val MEANING_LANGUAGE_AR = stringPreferencesKey("meaning_language_for_ar")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            floatingButtonX = prefs[Keys.BUTTON_X] ?: -1,
            floatingButtonY = prefs[Keys.BUTTON_Y] ?: 200,
            defaultPenColor = prefs[Keys.PEN_COLOR] ?: 0xFF3A86FF,
            defaultPenWidth = prefs[Keys.PEN_WIDTH] ?: 6f,
            toolbarOrientation = prefs[Keys.TOOLBAR_ORIENTATION]
                ?.let { runCatching { ToolbarOrientation.valueOf(it) }.getOrNull() }
                ?: ToolbarOrientation.HORIZONTAL,
            smallToolbar = prefs[Keys.SMALL_TOOLBAR] ?: true,
            toolbarOnRight = prefs[Keys.TOOLBAR_ON_RIGHT] ?: true,
            toolbarHeight = prefs[Keys.TOOLBAR_HEIGHT] ?: 0.3f,
            theme = prefs[Keys.THEME]
                ?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.DARK,
            startOverlayOnBoot = prefs[Keys.START_ON_BOOT] ?: false,
            separateInkPerApp = prefs[Keys.INK_PER_APP] ?: true,
            meaningLanguage = prefs[Keys.MEANING_LANGUAGE] ?: "ar",
            meaningLanguageForEnglish = prefs[Keys.MEANING_LANGUAGE_EN] ?: "en",
            meaningLanguageForArabic = prefs[Keys.MEANING_LANGUAGE_AR] ?: "en"
        )
    }

    suspend fun setFloatingButtonPosition(x: Int, y: Int) {
        context.dataStore.edit {
            it[Keys.BUTTON_X] = x
            it[Keys.BUTTON_Y] = y
        }
    }

    suspend fun setDefaultPenColor(color: Long) {
        context.dataStore.edit { it[Keys.PEN_COLOR] = color }
    }

    suspend fun setDefaultPenWidth(width: Float) {
        context.dataStore.edit { it[Keys.PEN_WIDTH] = width }
    }

    suspend fun setToolbarOrientation(orientation: ToolbarOrientation) {
        context.dataStore.edit { it[Keys.TOOLBAR_ORIENTATION] = orientation.name }
    }

    suspend fun setSmallToolbar(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SMALL_TOOLBAR] = enabled }
    }

    suspend fun setToolbarPlace(onRight: Boolean, height: Float) {
        context.dataStore.edit {
            it[Keys.TOOLBAR_ON_RIGHT] = onRight
            it[Keys.TOOLBAR_HEIGHT] = height
        }
    }

    suspend fun setTheme(theme: AppTheme) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setSeparateInkPerApp(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INK_PER_APP] = enabled }
    }

    /** Remembered separately for each [textLanguage], so English can stay in English. */
    suspend fun setMeaningLanguage(textLanguage: String, tag: String) {
        val key = when (KnownLanguage.fromLabel(textLanguage)) {
            KnownLanguage.ENGLISH -> Keys.MEANING_LANGUAGE_EN
            KnownLanguage.ARABIC -> Keys.MEANING_LANGUAGE_AR
            else -> Keys.MEANING_LANGUAGE
        }
        context.dataStore.edit { it[key] = tag }
    }

    suspend fun resetFloatingButtonPosition() {
        context.dataStore.edit {
            it.remove(Keys.BUTTON_X)
            it.remove(Keys.BUTTON_Y)
        }
    }

    suspend fun setStartOverlayOnBoot(enabled: Boolean) {
        context.dataStore.edit { it[Keys.START_ON_BOOT] = enabled }
    }
}
