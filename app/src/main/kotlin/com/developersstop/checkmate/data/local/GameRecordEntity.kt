package com.developersstop.checkmate.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One finished match, as shown on the history screen.
 *
 * Mirrors the reference's `gameHistory` entries. Two differences matter:
 *
 * - The reference stored `date` as a pre-formatted display string ("Today, 7:45 PM"), which cannot
 *   be re-labelled tomorrow. Here [playedAtEpochMillis] is stored and formatted at display time,
 *   so a game played yesterday reads as "Yesterday, 3:20 PM" today and "Dec 17, 3:20 PM" next week.
 * - The reference stored snapshots as nested JSON arrays of board strings. Here the three encoded
 *   columns hold complete [com.developersstop.checkmate.engine.Position] data, so replay restores
 *   castling rights and the en-passant target rather than only a drawable board.
 *
 * [outcome] and [reason] hold the [com.developersstop.checkmate.domain.session.MatchOutcome] and
 * [EndReason] label strings rather than an ordinal, so a database opened after a refactor that
 * reorders an enum still reads correctly.
 */
@Entity(
    tableName = "game_records",
    indices = [
        // The history screen's two queries: newest-first listing, and filter by outcome.
        Index(value = ["played_at"]),
        Index(value = ["outcome"])
    ]
)
data class GameRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    @ColumnInfo(name = "played_at")
    val playedAtEpochMillis: Long,

    @ColumnInfo(name = "white_name")
    val whiteName: String,

    @ColumnInfo(name = "black_name")
    val blackName: String,

    @ColumnInfo(name = "outcome")
    val outcome: String,

    @ColumnInfo(name = "reason")
    val reason: String,

    /** "10 min" or "Unlimited", matching the reference's `timeControl` field. */
    @ColumnInfo(name = "time_control")
    val timeControl: String,

    /** Time control as a number of minutes, 0 for unlimited. Kept separate from [timeControl] so
     * the PGN `[TimeControl]` header and the clock display can both be derived without parsing. */
    @ColumnInfo(name = "time_control_minutes")
    val timeControlMinutes: Int,

    @ColumnInfo(name = "moves")
    val moves: Int,

    /** PGN result token: `1-0`, `0-1` or `1/2-1/2`. */
    @ColumnInfo(name = "pgn_result")
    val pgnResult: String,

    /** Complete positions, one per ply including the opening position. See [PositionCodec]. */
    @ColumnInfo(name = "positions")
    val positions: String,

    /** The moves played, in order. */
    @ColumnInfo(name = "move_tokens")
    val moveTokens: String,

    /** SAN labels, positionally aligned with [moveTokens]. */
    @ColumnInfo(name = "move_sans")
    val moveSans: String,

    /** Engine version that produced this row, for future migration decisions. */
    @ColumnInfo(name = "schema_version")
    val schemaVersion: Int = SCHEMA_VERSION
) {
    companion object {
        /** Bump alongside the Room database version when the shape of a row changes. */
        const val SCHEMA_VERSION = 1
    }
}
