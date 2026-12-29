
package com.developersstop.checkmate.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.ui.theme.BoardPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Backing store for [AppSettings].
 *
 * Preferences are stored as individual keys so updating one setting does not
 * require serializing the entire settings object.
 */
private val Context.settingsDataStore: DataStore<Preferences> by
preferencesDataStore(name = "checkmate_settings")

class SettingsDataStore(
    context: Context,
    private val dataStore: DataStore<Preferences> = context.settingsDataStore
) {

    /** Hot settings stream; UI collects this to apply changes immediately. */
    val settings: Flow<AppSettings> = dataStore.data.map { preferences ->
        AppSettings(
            autoFlip = preferences[SettingsKeys.AUTO_FLIP] ?: false,
            moveConfirm = preferences[SettingsKeys.MOVE_CONFIRM] ?: false,
            showLegalMoves = preferences[SettingsKeys.SHOW_LEGAL_MOVES] ?: true,
            sound = preferences[SettingsKeys.SOUND] ?: true,
            haptics = preferences[SettingsKeys.HAPTICS] ?: true,
            boardThemeId = preferences[SettingsKeys.BOARD_THEME] ?: BoardPalette.Forest.id,
            defaultMinutes = preferences[SettingsKeys.DEFAULT_MINUTES] ?: 10,
            rulesBookmarked = preferences[SettingsKeys.RULES_BOOKMARKED] ?: false,
            whiteName = preferences[SettingsKeys.WHITE_NAME] ?: "Player 1",
            blackName = preferences[SettingsKeys.BLACK_NAME] ?: "Player 2",
            landscapeMode = preferences[SettingsKeys.LANDSCAPE_MODE] ?: false
        )
    }

    /** Read the current settings once. */
    suspend fun readSettings(): AppSettings = settings.first()

    /** Replace all stored settings. */
    suspend fun writeSettings(settings: AppSettings) {
        dataStore.edit { preferences ->
            preferences[SettingsKeys.AUTO_FLIP] = settings.autoFlip
            preferences[SettingsKeys.MOVE_CONFIRM] = settings.moveConfirm
            preferences[SettingsKeys.SHOW_LEGAL_MOVES] = settings.showLegalMoves
            preferences[SettingsKeys.SOUND] = settings.sound
            preferences[SettingsKeys.HAPTICS] = settings.haptics
            preferences[SettingsKeys.BOARD_THEME] = settings.boardThemeId
            preferences[SettingsKeys.DEFAULT_MINUTES] = settings.defaultMinutes
            preferences[SettingsKeys.RULES_BOOKMARKED] = settings.rulesBookmarked
            preferences[SettingsKeys.WHITE_NAME] = settings.whiteName
            preferences[SettingsKeys.BLACK_NAME] = settings.blackName
            preferences[SettingsKeys.LANDSCAPE_MODE] = settings.landscapeMode
        }
    }

    /** Update settings while preserving fields not changed by the transform. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = readSettings()
        writeSettings(transform(current))
    }
}

/** Typed DataStore keys for AppSettings. */
private object SettingsKeys {
    val AUTO_FLIP = booleanPreferencesKey("auto_flip")
    val MOVE_CONFIRM = booleanPreferencesKey("move_confirm")
    val SHOW_LEGAL_MOVES = booleanPreferencesKey("show_legal_moves")
    val SOUND = booleanPreferencesKey("sound")
    val HAPTICS = booleanPreferencesKey("haptics")
    val BOARD_THEME = stringPreferencesKey("board_theme")
    val DEFAULT_MINUTES = intPreferencesKey("default_minutes")
    val RULES_BOOKMARKED = booleanPreferencesKey("rules_bookmarked")
    val WHITE_NAME = stringPreferencesKey("white_name")
    val BLACK_NAME = stringPreferencesKey("black_name")
    val LANDSCAPE_MODE = booleanPreferencesKey("landscape_mode")
}
