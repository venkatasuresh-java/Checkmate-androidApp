package com.developersstop.checkmate

import com.developersstop.checkmate.domain.ChessClock
import com.developersstop.checkmate.domain.FakeTimeSource
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.GameSession
import com.developersstop.checkmate.domain.session.ReviewEntry
import com.developersstop.checkmate.domain.session.TapOutcome
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.PieceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * GameSession behaviour tests.
 *
 * These run on the JVM; the session depends on the engine and the clock, both of which are pure
 * Kotlin, so no Android framework is needed.
 */
class GameSessionTest {

    private fun newSession(minutes: Int = 10): GameSession =
        GameSession(
            whiteName = "W",
            blackName = "B",
            timeControlMinutes = minutes,
            clock = ChessClock.forMinutes(minutes, FakeTimeSource()),
            autoFlip = false
        )

    /** Play e4 as White, e5 as Black by tapping squares through the session's tap API. */
    private fun playOpening(session: GameSession) {
        // White pawn e2->e4
        session.onSquareTapped(Square_e2, false)
        session.onSquareTapped(Square_e4, false)
        // Black pawn e7->e5
        session.onSquareTapped(Square_e7, false)
        session.onSquareTapped(Square_e5, false)
    }

    @Test
    fun `tap piece selects and lists legal targets`() {
        val session = newSession()
        val outcome = session.onSquareTapped(Square_e2, moveConfirmEnabled = false)
        val selected = outcome as TapOutcome.Selected
        assertEquals(Square_e2, selected.square)
        // The pawn on e2 has two legal moves from the starting position.
        assertEquals(2, selected.legalTargets.size)
    }

    @Test
    fun `full opening move commits and flips turn`() {
        val session = newSession()
        playOpening(session)
        // Two plies played (1. e4 e5): the turn flipped to Black after White's move and back
        // to White after Black's reply.
        assertEquals(Color.WHITE, session.position.sideToMove)
        assertEquals(2, session.moveCount)
        assertEquals("e4", session.moveRecords[0].san)
        assertEquals("e5", session.moveRecords[1].san)
    }

    @Test
    fun `tapping the selected piece again deselects`() {
        val session = newSession()
        session.onSquareTapped(Square_e2, false)
        val outcome = session.onSquareTapped(Square_e2, false)
        assertTrue(outcome is TapOutcome.Deselected)
        assertNull(session.selection.selectedSquare)
    }

    @Test
    fun `undo restores position and move records`() {
        val session = newSession()
        playOpening(session)
        assertEquals(2, session.moveCount)

        session.undoLastMove()
        assertEquals(1, session.moveCount)
        assertEquals(Color.BLACK, session.position.sideToMove)
        assertEquals(1, session.moveRecords.size)
    }

    @Test
    fun `undo restores clocks - decision D2`() {
        val clockSource = FakeTimeSource()
        val session = GameSession(
            whiteName = "W",
            blackName = "B",
            timeControlMinutes = 1,
            clock = ChessClock.forMinutes(1, clockSource),
            autoFlip = false
        )

        // White spends 30 seconds before moving.
        session.onSquareTapped(Square_e2, false)
        clockSource.advance(30_000)
        session.onSquareTapped(Square_e4, false)

        // Black immediately moves; then undo.
        session.onSquareTapped(Square_e7, false)
        session.onSquareTapped(Square_e5, false)
        session.undoLastMove()

        // White's clock must be back at the full minute, not burned by 30 s.
        assertEquals(60_000L, session.clock.remainingMillis(Color.WHITE))
    }

    @Test
    fun `move confirm gates the commit`() {
        val session = newSession()
        val outcome = session.onSquareTapped(Square_e2, moveConfirmEnabled = true)
        // Select
        assertTrue(outcome is TapOutcome.Selected)
        val pending = session.onSquareTapped(Square_e4, moveConfirmEnabled = true)
        assertTrue(pending is TapOutcome.AwaitingConfirmation)
        assertNotNull(session.pendingMove)
        assertEquals(0, session.moveCount)

        session.confirmPendingMove()
        assertEquals(1, session.moveCount)
    }

    @Test
    fun `cancel pending move does not play it`() {
        val session = newSession()
        session.onSquareTapped(Square_e2, true)
        session.onSquareTapped(Square_e4, true)
        session.cancelPendingMove()
        assertEquals(0, session.moveCount)
    }

    @Test
    fun `promotion asks for a piece and plays the chosen one`() {
        // White pawn on a7, black king somewhere harmless. fromSquares takes (square, code)
        // pairs where the code is 2 chars like "wP".
        val session = sessionAt(
            "a1" to "wK",
            "c8" to "bK",
            "a7" to "wP"
        )
        session.onSquareTapped(Square_a7, false)
        val outcome = session.onSquareTapped(Square_a8, false)
        assertTrue(outcome is TapOutcome.AwaitingPromotion)
        val awaiting = outcome as TapOutcome.AwaitingPromotion
        assertEquals(4, awaiting.choices.size)

        session.resolvePromotion(PieceType.QUEEN)
        assertEquals(1, session.moveCount)
        assertTrue(session.moveRecords[0].san.startsWith("a8="))
        // A white queen now occupies a8.
        val promoted = session.position.board[Square_a8]
        assertEquals(PieceType.QUEEN, com.developersstop.checkmate.engine.Piece.typeOf(promoted))
        assertEquals(Color.WHITE, com.developersstop.checkmate.engine.Piece.colorOf(promoted))
    }

    @Test
    fun `fools mate ends the game with black winning`() {
        val session = newSession()
        // 1. f3 e5  2. g4 Qh4#
        session.onSquareTapped(Square_f2, false); session.onSquareTapped(Square_f3, false)
        session.onSquareTapped(Square_e7, false); session.onSquareTapped(Square_e5, false)
        session.onSquareTapped(Square_g2, false); session.onSquareTapped(Square_g4, false)
        session.onSquareTapped(Square_d8, false); session.onSquareTapped(Square_h4, false)

        assertTrue(session.result != null)
        assertEquals(EndReason.CHECKMATE, session.result!!.reason)
        // White is the mated side, so Black wins.
        assertEquals(MatchOutcomeHelper.blackWins, session.result!!.outcome)
    }

    @Test
    fun `stalemate ends in a draw`() {
        // Canonical stalemate: Black king a8 to move; White king b6 and queen c7 cover a7/b7/b8
        // while a8 itself is not attacked. fromSquares takes (square, code) pairs where the code
        // is 2 chars like "wK", and defaults to White to move, so force Black onto the move.
        val position = com.developersstop.checkmate.engine.Position
            .fromSquares(
                "b6" to "wK",
                "c7" to "wQ",
                "a8" to "bK"
            )
            .withSideToMove(Color.BLACK)
        val outcome = com.developersstop.checkmate.engine.RuleEngine.outcome(position)
        // With black to move, no legal moves and not in check -> Stalemate
        assertTrue(outcome is com.developersstop.checkmate.engine.RuleEngine.GameOutcome.Stalemate)
    }

    @Test
    fun `resign gives the opponent the win`() {
        val session = newSession()
        val result = session.resign()
        assertEquals(MatchOutcomeHelper.blackWins, result.outcome)
        assertEquals(EndReason.RESIGNATION, result.reason)
    }

    @Test
    fun `draw by agreement`() {
        val session = newSession()
        val result = session.agreeToDraw()
        assertEquals(MatchOutcomeHelper.draw, result.outcome)
        assertEquals(EndReason.AGREEMENT, result.reason)
    }

    @Test
    fun `review mode steps and clamps`() {
        val session = newSession()
        playOpening(session)
        session.enterReview(ReviewEntry_GAME_SCREEN)
        assertEquals(2, session.reviewIndex)
        session.stepReview(-1)
        assertEquals(1, session.reviewIndex)
        session.stepReview(-1)
        assertEquals(0, session.reviewIndex)
        // Clamped at zero.
        session.stepReview(-1)
        assertEquals(0, session.reviewIndex)
        session.stepReview(1)
        assertEquals(1, session.reviewIndex)
    }

    @Test
    fun `review entry is remembered for exit - decision D6`() {
        val session = newSession()
        playOpening(session)
        session.enterReview(ReviewEntry_GAME_OVER_MODAL)
        val entry = session.exitReview()
        assertEquals(ReviewEntry_GAME_OVER_MODAL, entry)
    }

    @Test
    fun `repetition counted and released on undo`() {
        val session = newSession()
        val startKey = session.position.repetitionKey()
        playOpening(session)
        session.undoLastMove()
        session.undoLastMove()
        // The starting position's count should be back to exactly 1.
        // (Not directly observable, but a second cycle must not trip threefold.)
        playOpening(session)
        session.undoLastMove()
        session.undoLastMove()
        assertNull(session.result)
        assertFalse(session.phase == com.developersstop.checkmate.domain.session.MatchPhase.FINISHED)
    }

    @Test
    fun `resolveFlagFall settles a clock that ran out with nobody moving`() {
        val clockSource = FakeTimeSource()
        val session = GameSession(
            whiteName = "W",
            blackName = "B",
            timeControlMinutes = 1,
            clock = ChessClock.forMinutes(1, clockSource),
            autoFlip = false
        )

        // A session built directly does not start its own clock (the ViewModel does it when it
        // adopts the match), so start it the way a live board would before burning the minute.
        session.resumeClock()

        // Nothing played: the query that is not a move must still be able to decide the match.
        assertNull(session.resolveFlagFall())

        clockSource.advance(60_000)
        val result = session.resolveFlagFall()
        assertNotNull("White's minute has elapsed, so the flag must be settled", result)
        assertEquals(EndReason.TIMEOUT, result!!.reason)
        // The opening position gives Black a full army, so Black has mating force and wins on time
        // rather than the game being drawn (decision D3).
        assertEquals(MatchOutcomeHelper.blackWins, result.outcome)
        assertEquals(com.developersstop.checkmate.domain.session.MatchPhase.FINISHED, session.phase)
        assertEquals(0, result.moveCount)
    }

    @Test
    fun `resolveFlagFall is idempotent so a poll cannot record the same timeout twice`() {
        val clockSource = FakeTimeSource()
        val session = GameSession(
            whiteName = "W",
            blackName = "B",
            timeControlMinutes = 1,
            clock = ChessClock.forMinutes(1, clockSource),
            autoFlip = false
        )
        session.resumeClock()
        clockSource.advance(60_000)

        assertNotNull(session.resolveFlagFall())
        // Every later tick reads the same zero clock; only the first one may produce a result.
        assertNull(session.resolveFlagFall())
        assertNull(session.resolveFlagFall())
    }

    @Test
    fun `flag fall in a dead position is a draw on the polled path too - decision D3`() {
        val clockSource = FakeTimeSource()
        val position = com.developersstop.checkmate.engine.Position
            .fromSquares("e1" to "wK", "e8" to "bK")
            .copy(sideToMove = Color.WHITE)
        val session = GameSession(
            whiteName = "W",
            blackName = "B",
            timeControlMinutes = 1,
            clock = ChessClock.forMinutes(1, clockSource),
            startPosition = position,
            autoFlip = false
        )
        session.resumeClock()
        clockSource.advance(60_000)

        val result = session.resolveFlagFall()
        assertNotNull(result)
        assertEquals(EndReason.TIMEOUT, result!!.reason)
        assertEquals(
            "Bare kings cannot mate, so the flag fall is a draw rather than a win for Black",
            MatchOutcomeHelper.draw,
            result.outcome
        )
    }

    // ── helpers ────────────────────────────────────────────────────────────────

    private fun sessionAt(vararg placements: Pair<String, String>): GameSession {
        val position = com.developersstop.checkmate.engine.Position.fromSquares(*placements)
        // fromSquares defaults to BLACK to move; most tests need WHITE.
        val fixed = position.copy(sideToMove = Color.WHITE)
        return GameSession(
            whiteName = "W",
            blackName = "B",
            timeControlMinutes = 0,
            clock = ChessClock.forMinutes(0, FakeTimeSource()),
            startPosition = fixed,
            autoFlip = false
        )
    }

    private object MatchOutcomeHelper {
        val whiteWins = com.developersstop.checkmate.domain.session.MatchOutcome.WHITE_WON
        val blackWins = com.developersstop.checkmate.domain.session.MatchOutcome.BLACK_WON
        val draw = com.developersstop.checkmate.domain.session.MatchOutcome.DRAW
    }

    private val ReviewEntry_GAME_SCREEN = ReviewEntry.GAME_SCREEN
    private val ReviewEntry_GAME_OVER_MODAL = ReviewEntry.GAME_OVER_MODAL

    private companion object {
        // Square indices, computed the same way the engine does (row 0 = rank 8).
        const val Square_e2 = 52
        const val Square_e4 = 36
        const val Square_e7 = 12
        const val Square_e5 = 28
        const val Square_f2 = 53
        const val Square_f3 = 45
        const val Square_g2 = 54
        const val Square_g4 = 38
        const val Square_d8 = 3
        const val Square_h4 = 39
        const val Square_a7 = 8
        const val Square_a8 = 0
    }
}
