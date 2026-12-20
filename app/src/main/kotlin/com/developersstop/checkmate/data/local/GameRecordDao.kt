package com.developersstop.checkmate.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * Access to finished matches.
 *
 * Three shapes are exposed deliberately:
 * - a [Flow] for the live list, so the history screen updates when a game is saved without any
 *   manual refresh call (the reference re-rendered by hand from `renderHistory()`)
 * - suspend one-shot reads for the stats strip and the filter chips, which are simple enough to
 *   run directly
 * - a single-row read by id, needed when a Review button opens a specific game
 *
 * All list queries cap at [MAX_STORED_GAMES] descending on [GameRecordEntity.playedAtEpochMillis],
 * matching the reference's "showing last 30 local matches" behaviour. The cap is enforced on read
 * as well as on write so a database written by an earlier build with more rows still displays 30.
 */
@Dao
interface GameRecordDao {

    /** Newest first, up to the display cap. */
    @Query("SELECT * FROM game_records ORDER BY played_at DESC LIMIT :limit")
    fun observeRecent(limit: Int = MAX_STORED_GAMES): Flow<List<GameRecordEntity>>

    /** Newest first for one outcome, e.g. only draws. */
    @Query(
        """
        SELECT * FROM game_records
        WHERE outcome = :outcome
        ORDER BY played_at DESC
        LIMIT :limit
        """
    )
    fun observeRecentByOutcome(outcome: String, limit: Int = MAX_STORED_GAMES): Flow<List<GameRecordEntity>>

    @Query("SELECT * FROM game_records ORDER BY played_at DESC LIMIT :limit")
    suspend fun recent(limit: Int = MAX_STORED_GAMES): List<GameRecordEntity>

    @Query("SELECT * FROM game_records WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): GameRecordEntity?

    /** Count per outcome, for the stats strip. Returns rows of `outcome` and `count`. */
    @Query("SELECT outcome, COUNT(*) AS total FROM game_records GROUP BY outcome")
    suspend fun outcomeCounts(): List<OutcomeCount>

    @Query("SELECT COUNT(*) FROM game_records")
    suspend fun count(): Int

    @Insert
    suspend fun insert(record: GameRecordEntity): Long

    @Delete
    suspend fun delete(record: GameRecordEntity)

    @Query("DELETE FROM game_records")
    suspend fun deleteAll()

    /**
     * Trim to the cap by deleting the oldest rows beyond [MAX_STORED_GAMES].
     *
     * `ROWID NOT IN (...)` rather than a `LIMIT` on the DELETE because Room's SQLite does not
     * enable `DELETE ... LIMIT` by default.
     */
    @Query(
        """
        DELETE FROM game_records
        WHERE id NOT IN (
            SELECT id FROM game_records ORDER BY played_at DESC LIMIT :limit
        )
        """
    )
    suspend fun trimToLimit(limit: Int = MAX_STORED_GAMES)

    companion object {
        /** The reference's 30-game history cap. */
        const val MAX_STORED_GAMES = 30
    }
}

/** One row of [GameRecordDao.outcomeCounts]. */
data class OutcomeCount(
    val outcome: String,
    val total: Int
)
