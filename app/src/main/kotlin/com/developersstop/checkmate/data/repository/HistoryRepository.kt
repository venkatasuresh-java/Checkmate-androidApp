package com.developersstop.checkmate.data.repository

import com.developersstop.checkmate.data.PositionCodec
import com.developersstop.checkmate.data.local.GameRecordDao
import com.developersstop.checkmate.data.local.GameRecordEntity
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.domain.session.MatchResult
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.Position
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Read/write access to finished matches, behind the history screen.
 *
 * The DAO returns [GameRecordEntity] with encoded position blobs. This repository is the boundary
 * that turns those into display-ready [HistoryEntry] values and decode-ready [ReplayableGame]
 * values, so no UI layer ever touches [PositionCodec] directly and the storage format can change
 * without touching screens.
 */
class HistoryRepository(private val dao: GameRecordDao) {

    /** Live list for the history screen, newest first, capped by the DAO. */
    fun observeEntries(): Flow<List<HistoryEntry>> =
        dao.observeRecent().map { records -> records.map { it.toEntry() } }

    /** Live list filtered to one outcome, used by the filter button. */
    fun observeEntriesFor(outcome: MatchOutcome?): Flow<List<HistoryEntry>> {
        if (outcome == null) return observeEntries()
        return dao.observeRecentByOutcome(outcome.label).map { records -> records.map { it.toEntry() } }
    }

    /** Statistics strip: totals computed from the table, never from hardcoded numbers. */
    suspend fun stats(): HistoryStats {
        val counts = dao.outcomeCounts()
        var white = 0
        var black = 0
        var draw = 0
        for (row in counts) {
            when (MatchOutcome.fromLabel(row.outcome)) {
                MatchOutcome.WHITE_WON -> white = row.total
                MatchOutcome.BLACK_WON -> black = row.total
                MatchOutcome.DRAW -> draw = row.total
            }
        }
        return HistoryStats(total = white + black + draw, whiteWins = white, blackWins = black, draws = draw)
    }

    /**
     * Record a finished match and trim the table to the display cap.
     *
     * Insert-then-trim rather than trim-then-insert so the game just played is never the row that
     * gets discarded, even when the table is already full.
     */
    suspend fun recordFinishedGame(
        whiteName: String,
        blackName: String,
        result: MatchResult,
        timeControlMinutes: Int,
        positions: List<Position>,
        moves: List<Move>,
        sans: List<String>,
        playedAtEpochMillis: Long
    ): Long {
        val id = dao.insert(
            GameRecordEntity(
                playedAtEpochMillis = playedAtEpochMillis,
                whiteName = whiteName,
                blackName = blackName,
                outcome = result.outcome.label,
                reason = result.reason.label,
                timeControl = timeControlLabel(timeControlMinutes),
                timeControlMinutes = timeControlMinutes,
                moves = result.moveCount,
                pgnResult = result.pgnResult,
                positions = PositionCodec.encodePositions(positions),
                moveTokens = PositionCodec.encodeMoves(moves),
                moveSans = PositionCodec.encodeSans(sans)
            )
        )
        dao.trimToLimit()
        return id
    }

    /** Load one stored game for replay. Null when the row is missing or unreadable. */
    suspend fun loadForReplay(id: Long): ReplayableGame? {
        val record = dao.findById(id) ?: return null
        val positions = PositionCodec.decodePositions(record.positions)
        if (positions.isEmpty()) return null

        val decodedMoves = PositionCodec.decodeMoves(record.moveTokens)
        val decodedSans = PositionCodec.decodeSans(record.moveSans)
        val plies = PositionCodec.combine(positions, decodedMoves, decodedSans)

        return ReplayableGame(
            id = record.id,
            whiteName = record.whiteName,
            blackName = record.blackName,
            outcome = MatchOutcome.fromLabel(record.outcome),
            reason = EndReason.fromLabel(record.reason),
            timeControlMinutes = record.timeControlMinutes,
            positions = positions,
            plies = plies
        )
    }

    suspend fun clearAll() {
        dao.deleteAll()
    }

    private fun GameRecordEntity.toEntry() = HistoryEntry(
        id = id,
        playedAtEpochMillis = playedAtEpochMillis,
        whiteName = whiteName,
        blackName = blackName,
        outcome = MatchOutcome.fromLabel(outcome),
        reason = EndReason.fromLabel(reason),
        timeControl = timeControl,
        moves = moves,
        pgnResult = pgnResult
    )
}

/** One history row, display-ready. */
data class HistoryEntry(
    val id: Long,
    val playedAtEpochMillis: Long,
    val whiteName: String,
    val blackName: String,
    val outcome: MatchOutcome,
    val reason: EndReason,
    val timeControl: String,
    val moves: Int,
    val pgnResult: String
)

/** Totals shown in the history screen's stats strip. */
data class HistoryStats(
    val total: Int,
    val whiteWins: Int,
    val blackWins: Int,
    val draws: Int
)

/** A stored game decoded into replayable positions. */
data class ReplayableGame(
    val id: Long,
    val whiteName: String,
    val blackName: String,
    val outcome: MatchOutcome,
    val reason: EndReason,
    val timeControlMinutes: Int,
    val positions: List<Position>,
    val plies: List<PositionCodec.ReplayPly>
)

/** Shared so history rows and saved games label time control identically. */
fun timeControlLabel(minutes: Int): String = if (minutes == 0) "Unlimited" else "$minutes min"
