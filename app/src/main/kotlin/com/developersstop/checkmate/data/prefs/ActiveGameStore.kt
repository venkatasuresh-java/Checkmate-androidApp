package com.developersstop.checkmate.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.developersstop.checkmate.data.PositionCodec
import com.developersstop.checkmate.domain.ClockSnapshot
import com.developersstop.checkmate.domain.session.MatchPhase
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.Position
import kotlinx.coroutines.flow.first

/**
 * Persists the match in progress, so the home screen's resume card reflects a real game.
 *
 * The reference stored `cm_v2_active` as one JSON blob and cleared it on game end, which is the
 * right shape for a single autosaved record — but it stored only the board and the two clock
 * values, so a resumed game lost its castling rights and en-passant target. This store persists
 * full [Position] data plus the clock state, so a resumed match is legally identical to the one
 * that was saved.
 *
 * Keys are written as separate preference entries rather than one blob so a partial write cannot
 * corrupt unrelated fields, and so [hasSavedGame] can be answered without decoding positions.
 */
private val Context.activeGameDataStore: DataStore<Preferences> by preferencesDataStore(name = "checkmate_active_game")

class ActiveGameStore(private val context: Context) {

    /**
     * Save the match in progress.
     *
     * @param undoDepth how many undo points existed at save time, so a resumed match can offer the
     *   same Undo affordance. The undo stack itself is not stored: [positions] plus
     *   [savedPositions] can rebuild a one-step Undo, and deeper Undo is reconstructed by stepping
     *   back through the recorded positions rather than duplicating them.
     */
    suspend fun save(snapshot: ActiveGameSnapshot) {
        context.activeGameDataStore.edit { preferences ->
            preferences[Keys.WHITE_NAME] = snapshot.whiteName
            preferences[Keys.BLACK_NAME] = snapshot.blackName
            preferences[Keys.TIME_MINUTES] = snapshot.timeControlMinutes.toLong()
            preferences[Keys.POSITIONS] = PositionCodec.encodePositions(snapshot.positions)
            preferences[Keys.MOVE_TOKENS] = PositionCodec.encodeMoves(snapshot.moves)
            preferences[Keys.MOVE_SANS] = PositionCodec.encodeSans(snapshot.sans)
            preferences[Keys.WHITE_MS] = snapshot.clock.whiteRemainingMillis
            preferences[Keys.BLACK_MS] = snapshot.clock.blackRemainingMillis
            preferences[Keys.CLOCK_UNLIMITED] = snapshot.clock.unlimited
            preferences[Keys.RUNNING_SIDE] = snapshot.clock.runningSide?.fenChar?.toString() ?: Keys.RUNNING_SIDE_NONE
            // When the save happened, so clock gaps across a process death can be charged honestly.
            // A null timestamp is simply not written, and load() then reports null back.
            snapshot.savedAtElapsedRealtime?.let { elapsed -> preferences[Keys.SAVED_AT_ELAPSED] = elapsed }
            preferences[Keys.AUTO_FLIP] = snapshot.autoFlip
            preferences[Keys.FLIPPED] = snapshot.flipped
            preferences[Keys.CAPTURED_WHITE] = snapshot.capturedByWhite.joinToString(",")
            preferences[Keys.CAPTURED_BLACK] = snapshot.capturedByBlack.joinToString(",")
            preferences[Keys.LAST_MOVE] = snapshot.lastMove?.let { PositionCodec.encodeMoves(listOf(it)) } ?: ""
            preferences[Keys.REPETITION] = snapshot.repetition.entries.joinToString(",") { "${it.key}=${it.value}" }
        }
    }

    /** Clear the saved match, e.g. after a game ends or the player starts fresh. */
    suspend fun clear() {
        context.activeGameDataStore.edit { preferences ->
            preferences.clear()
        }
    }

    /** Cheap existence check for the resume card, without decoding positions. */
    suspend fun hasSavedGame(): Boolean {
        val preferences = context.activeGameDataStore.data.first()
        val positions = preferences[Keys.POSITIONS]
        return !positions.isNullOrBlank()
    }

    /**
     * Load the saved match, or null when there is none or the record is unreadable.
     *
     * Returning null rather than throwing is deliberate: a record left by a newer app version, or
     * truncated by a crash mid-write, should make the resume card offer a new game rather than
     * crash the home screen.
     */
    suspend fun load(): ActiveGameSnapshot? {
        val preferences = context.activeGameDataStore.data.first()
        val positionsText = preferences[Keys.POSITIONS] ?: return null

        val positions = PositionCodec.decodePositions(positionsText)
        if (positions.isEmpty()) return null

        val moves = PositionCodec.decodeMoves(preferences[Keys.MOVE_TOKENS])
        val sans = PositionCodec.decodeSans(preferences[Keys.MOVE_SANS])

        val runningChar: String = preferences[Keys.RUNNING_SIDE] ?: Keys.RUNNING_SIDE_NONE
        val runningSide = when (runningChar) {
            "w" -> Color.WHITE
            "b" -> Color.BLACK
            else -> null
        }

        return ActiveGameSnapshot(
            whiteName = preferences[Keys.WHITE_NAME] ?: "Player 1",
            blackName = preferences[Keys.BLACK_NAME] ?: "Player 2",
            timeControlMinutes = (preferences[Keys.TIME_MINUTES] ?: 10L).toInt(),
            positions = positions,
            moves = moves,
            sans = sans,
            clock = ClockSnapshot(
                whiteRemainingMillis = preferences[Keys.WHITE_MS] ?: ChessClockDefaults.unlimitedMillis,
                blackRemainingMillis = preferences[Keys.BLACK_MS] ?: ChessClockDefaults.unlimitedMillis,
                runningSide = runningSide,
                unlimited = preferences[Keys.CLOCK_UNLIMITED] ?: false
            ),
            savedAtElapsedRealtime = preferences[Keys.SAVED_AT_ELAPSED],
            autoFlip = preferences[Keys.AUTO_FLIP] ?: false,
            flipped = preferences[Keys.FLIPPED] ?: false,
            capturedByWhite = parsePieceList(preferences[Keys.CAPTURED_WHITE]),
            capturedByBlack = parsePieceList(preferences[Keys.CAPTURED_BLACK]),
            lastMove = PositionCodec.decodeMoves(preferences[Keys.LAST_MOVE]).firstOrNull(),
            repetition = parseRepetition(preferences[Keys.REPETITION])
        )
    }

    private fun parsePieceList(text: String?): List<Int> {
        if (text.isNullOrBlank()) return emptyList()
        return text.split(",").mapNotNull { entry -> entry.toIntOrNull() }
    }

    private fun parseRepetition(text: String?): Map<Int, Int> {
        if (text.isNullOrBlank()) return emptyMap()
        val out = HashMap<Int, Int>()
        for (entry in text.split(",")) {
            val (keyText, countText) = entry.splitOrNull('=') ?: continue
            val key = keyText.toIntOrNull() ?: continue
            val count = countText.toIntOrNull() ?: continue
            out[key] = count
        }
        return out
    }

    private fun String.splitOrNull(separator: Char): Pair<String, String>? {
        val index = indexOf(separator)
        if (index <= 0 || index == length - 1) return null
        return substring(0, index) to substring(index + 1)
    }
}

/**
 * DataStore keys for the in-progress match. File-scoped so every read and write in
 * [ActiveGameStore] resolves them, and typed to match exactly how each field is stored above.
 *
 * Names must never be reused for a different meaning: an old preferences file would silently
 * supply the wrong type.
 */
private object Keys {
    /** Stored marker for "no side is running", matching [ClockSnapshot.runningSide] being null. */
    const val RUNNING_SIDE_NONE = "n"
    val WHITE_NAME = stringPreferencesKey("white_name")
    val BLACK_NAME = stringPreferencesKey("black_name")
    val TIME_MINUTES = longPreferencesKey("time_minutes")
    val POSITIONS = stringPreferencesKey("positions")
    val MOVE_TOKENS = stringPreferencesKey("move_tokens")
    val MOVE_SANS = stringPreferencesKey("move_sans")
    val WHITE_MS = longPreferencesKey("white_ms")
    val BLACK_MS = longPreferencesKey("black_ms")
    val CLOCK_UNLIMITED = booleanPreferencesKey("clock_unlimited")
    val RUNNING_SIDE = stringPreferencesKey("running_side")
    val SAVED_AT_ELAPSED = longPreferencesKey("saved_at_elapsed")
    val AUTO_FLIP = booleanPreferencesKey("auto_flip")
    val FLIPPED = booleanPreferencesKey("flipped")
    val CAPTURED_WHITE = stringPreferencesKey("captured_white")
    val CAPTURED_BLACK = stringPreferencesKey("captured_black")
    val LAST_MOVE = stringPreferencesKey("last_move")
    val REPETITION = stringPreferencesKey("repetition")
}

/**
 * Complete state of an in-progress match.
 *
 * [savedAtElapsedRealtime] is the value of `SystemClock.elapsedRealtime()` at save time. On load,
 * the gap between that and now is charged to [ActiveGameSnapshot.clock]'s running side only, which
 * is the honest reading of "the clock kept running while the app was closed" — charging nobody
 * would let a player end the app to freeze their remaining time.
 */
data class ActiveGameSnapshot(
    val whiteName: String,
    val blackName: String,
    val timeControlMinutes: Int,
    val positions: List<Position>,
    val moves: List<Move>,
    val sans: List<String>,
    val clock: ClockSnapshot,
    val savedAtElapsedRealtime: Long?,
    val autoFlip: Boolean,
    val flipped: Boolean,
    val capturedByWhite: List<Int>,
    val capturedByBlack: List<Int>,
    val lastMove: Move?,
    val repetition: Map<Int, Int>
) {
    /** Plies played. */
    val moveCount: Int get() = moves.size

    /** Phase of the saved match: a stored record is always an unfinished game, since finished
     * matches move to the history table and this record is cleared. */
    val phase: MatchPhase get() = MatchPhase.ACTIVE
}

/** Defaults used when a clock field is missing from a partially written record. */
private object ChessClockDefaults {
    /** Matches [com.developersstop.checkmate.domain.ChessClock.UNLIMITED]. */
    const val unlimitedMillis = Long.MAX_VALUE
}
