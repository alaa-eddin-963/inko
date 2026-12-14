package com.inklayer.app.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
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
    val theme: AppTheme = AppTheme.DARK,
    val startOverlayOnBoot: Boolean = false,
    /** Each app keeps its own ink; switching apps swaps it (needs the accessibility service). */
    val separateInkPerApp: Boolean = true,
    /** Language tag that translations and explanations are shown in. */
    val meaningLanguage: String = "ar"
)

class SettingsRepository(private val context: Context) {
    private object Keys {
        val BUTTON_X = intPreferencesKey("floating_button_x")
        val BUTTON_Y = intPreferencesKey("floating_button_y")
        val PEN_COLOR = longPreferencesKey("default_pen_color")
        val PEN_WIDTH = floatPreferencesKey("default_pen_width")
        val TOOLBAR_ORIENTATION = stringPreferencesKey("toolbar_orientation")
        val THEME = stringPreferencesKey("theme")
        val START_ON_BOOT = booleanPreferencesKey("start_overlay_on_boot")
        val INK_PER_APP = booleanPreferencesKey("separate_ink_per_app")
        val MEANING_LANGUAGE = stringPreferencesKey("meaning_language")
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
            theme = prefs[Keys.THEME]
                ?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() }
                ?: AppTheme.DARK,
            startOverlayOnBoot = prefs[Keys.START_ON_BOOT] ?: false,
            separateInkPerApp = prefs[Keys.INK_PER_APP] ?: true,
            meaningLanguage = prefs[Keys.MEANING_LANGUAGE] ?: "ar"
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

    suspend fun setTheme(theme: AppTheme) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setSeparateInkPerApp(enabled: Boolean) {
        context.dataStore.edit { it[Keys.INK_PER_APP] = enabled }
    }

    suspend fun setMeaningLanguage(tag: String) {
        context.dataStore.edit { it[Keys.MEANING_LANGUAGE] = tag }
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
