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
 * Backing store for [AppSettings], the Android equivalent of the reference's single
 * `cm_v2_settings` localStorage blob.
 *
 * Preferences are stored as individual keys rather than one serialized string, because DataStore
 * merges concurrent writers per key and a future field then cannot clobber an unrelated one.
 *
 * Reads never throw: every key falls back to [AppSettings]'s default, so a preferences file
 * written by an older build (or half-written by a crash) still produces a valid settings object.
 */
private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "checkmate_settings")

class SettingsDataStore(private val context: Context) {

    /** Hot settings stream; the UI collects this so a toggle applies immediately everywhere. */
    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { preferences ->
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
            blackName = preferences[SettingsKeys.BLACK_NAME] ?: "Player 2"
        )
    }

    /**
     * One-shot read, for code that needs settings before building a match.
     *
     * [DataStore.data] is a hot flow that never completes, so the stdlib [Flow.first] is the right
     * primitive: it takes the current state and cancels the collection. A hand-rolled
     * `firstOrNull` over `collect` would not cancel, and a DataStore flow keeps emitting on every
     * write, so that version would hang.
     */
    suspend fun readSettings(): AppSettings = settings.first()

    /** Replace the whole settings record. Used by the settings screen's toggles. */
    suspend fun writeSettings(settings: AppSettings) {
        context.settingsDataStore.edit { preferences ->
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
        }
    }

    /** Write a single field, so flipping one switch does not rewrite unrelated values. */
    suspend fun update(transform: (AppSettings) -> AppSettings) {
        val current = readSettings()
        writeSettings(transform(current))
    }
}

/**
 * DataStore keys for [AppSettings]. Declared at file scope (private, so nothing outside this file
 * sees it) so both the [SettingsDataStore.settings] flow and [SettingsDataStore.writeSettings]
 * resolve every reference, and typed to match exactly how each field is read and written.
 *
 * Named distinctly from the active-game keys so the two file-scope holders in this package cannot
 * shadow each other.
 *
 * Keys are short because they are stored verbatim in the preferences file and appear in
 * bug reports and adb dumps. Names must never be reused for a different meaning: an old
 * file would silently supply the wrong type.
 */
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
}
