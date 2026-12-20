package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Terminal positions and pins.
 *
 * Fool's mate is played move by move through [RuleEngine.applyMove] rather than loaded from a FEN,
 * so the mate itself is part of what is verified. The pin test uses the arrangement the task asks
 * for — white king e1, white rook e2, black rook e8 — written rank-8-first:
 * `4r3` (rank 8: rook e8) / 6 empty ranks / `4R3` (rank 2: rook e2) / `4K3` (rank 1: king e1).
 */
class MateAndStalemateTest {

    // ── Fool's mate: 1. f3 e5 2. g4 Qh4# ─────────────────────────────────────────────

    @Test
    fun foolsMateIsCheckmateWithBlackAsWinner() {
        var pos = play(Position.initial(), "f2f3")
        pos = play(pos, "e7e5")
        pos = play(pos, "g2g4")
        pos = play(pos, "d8h4")

        val outcome = RuleEngine.outcome(pos)
        assertThat(outcome).isInstanceOf(RuleEngine.GameOutcome.Checkmate::class.java)
        assertThat((outcome as RuleEngine.GameOutcome.Checkmate).winner).isEqualTo(Color.BLACK)

        assertThat(RuleEngine.isInCheck(pos, Color.WHITE)).isTrue()
        assertThat(RuleEngine.legalMoves(pos)).isEmpty()
        assertThat(RuleEngine.checkSquare(pos, Color.WHITE)).isEqualTo(Square.parse("e1"))
    }

    /**
     * Why the mate holds, square by square. The queen on h4 attacks e1 along h4-g3-f2-e1; both
     * g3 and f2 were vacated by White's own pawn moves, so the king is in check. Nothing can
     * capture the queen (no white piece reaches h4), nothing can block (the checking line h4-e1
     * has only g3 and f2 on it, and neither can be occupied by a white piece in one move: the
     * g1 knight is boxed in by its own pawns, g2 is empty but a piece moving there — Ng1 is
     * blocked, Bf1 cannot reach g2 — and f2 cannot be reoccupied either), and the king has no
     * flight square: d1, d2, e2 and f1 are all occupied by White's own pieces. Checkmate.
     */
    @Test
    fun foolsMateLeavesNoLegalReplyOfAnyKind() {
        var pos = play(Position.initial(), "f2f3")
        pos = play(pos, "e7e5")
        pos = play(pos, "g2g4")
        pos = play(pos, "d8h4")

        // No move can capture the checker, block the line, or run away.
        assertThat(RuleEngine.legalMoves(pos)).isEmpty()
        assertThat(RuleEngine.hasAnyLegalMove(pos, Color.WHITE)).isFalse()
        assertThat(Perft.perft(pos, 1)).isEqualTo(0L)
    }

    // ── Stalemate ────────────────────────────────────────────────────────────────────

    /**
     * The textbook K+Q vs K stalemate in the corner: black king h8, white queen f7, white king g6.
     * Qf7 covers g7, h7 (rank 7) and g8 (diagonal) without attacking h8 itself; Kg6 covers g7 and
     * h7 as well. Every black king flight square (g8, g7, h7) is attacked; h8 is not, so this is
     * stalemate, not mate.
     */
    @Test
    fun kQvsKStalemateIsReportedAsStalemate() {
        val pos = Position.fromFen("7k/5Q2/6K1/8/8/8/8/8 b - - 0 1")
        assertThat(RuleEngine.isInCheck(pos, Color.BLACK)).isFalse()
        assertThat(RuleEngine.legalMoves(pos)).isEmpty()
        assertThat(RuleEngine.outcome(pos)).isEqualTo(RuleEngine.GameOutcome.Stalemate)
    }

    /**
     * A second, independent construction in the opposite corner: black king a8, white queen c7,
     * white king b6. Qc7 covers b7, b8 and a7 (rank 7 up to the king's own file); Kb6 covers a7
     * and b7. a8 is attacked by neither (c7's diagonal runs c7-b8 only), so it is stalemate.
     */
    @Test
    fun stalemateInTheOtherCornerIsReportedAsStalemate() {
        val pos = Position.fromFen("k7/2Q5/1K6/8/8/8/8/8 b - - 0 1")
        assertThat(RuleEngine.isInCheck(pos, Color.BLACK)).isFalse()
        assertThat(RuleEngine.legalMoves(pos)).isEmpty()
        assertThat(RuleEngine.outcome(pos)).isEqualTo(RuleEngine.GameOutcome.Stalemate)
    }

    @Test
    fun anOngoingPositionIsNotMistakenForStalemate() {
        val pos = Position.initial()
        val outcome = RuleEngine.outcome(pos)
        assertThat(outcome).isInstanceOf(RuleEngine.GameOutcome.Ongoing::class.java)
    }

    // ── checkSquare ──────────────────────────────────────────────────────────────────

    @Test
    fun checkSquareReturnsTheMatedKingsSquare() {
        // The Fool's mate position reached by playing the moves.
        var pos = play(Position.initial(), "f2f3")
        pos = play(pos, "e7e5")
        pos = play(pos, "g2g4")
        pos = play(pos, "d8h4")

        assertThat(RuleEngine.checkSquare(pos, Color.WHITE)).isEqualTo(Square.parse("e1"))
        // The winning side is not itself in check.
        assertThat(RuleEngine.checkSquare(pos, Color.BLACK)).isEqualTo(Square.NONE)
    }

    @Test
    fun checkSquareReturnsTheSquareMinus1ConstantWhenNotInCheck() {
        val pos = Position.initial()
        // Square.NONE is the sentinel, documented as -1.
        assertThat(Square.NONE).isEqualTo(-1)
        assertThat(RuleEngine.checkSquare(pos, Color.WHITE)).isEqualTo(Square.NONE)
        assertThat(RuleEngine.checkSquare(pos, Color.BLACK)).isEqualTo(-1)
    }

    @Test
    fun checkSquarePointsAtTheKingUnderASimpleRookCheck() {
        // White Re1, black Ke8, open e-file: black to move is in check from e1.
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4RK2 b - - 0 1")
        assertThat(RuleEngine.isInCheck(pos, Color.BLACK)).isTrue()
        assertThat(RuleEngine.checkSquare(pos, Color.BLACK)).isEqualTo(Square.parse("e8"))
    }

    // ── Pins ─────────────────────────────────────────────────────────────────────────

    /**
     * The arrangement from the task: white king e1, white rook e2, black rook e8.
     * The e2 rook is absolutely pinned along the open e-file, so every rook move that leaves the
     * e-file is illegal. Along the file it may still slide — e3, e4, e5, e6, e7 and the capture
     * on e8 all keep the king shielded.
     */
    @Test
    fun pinnedRookHasNoLegalMoveOffTheEFile() {
        val pos = Position.fromFen("4r3/8/8/8/8/8/4R3/4K3 w - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("e2"))

        val offFile = moves.filter { Square.colOf(it.to) != Square.colOf(Square.parse("e2")) }
        assertThat(offFile).isEmpty()

        // Along the pin line the rook may still move, up to and including capturing the pinner.
        assertThat(moves.map { it.uci() }.sorted())
            .containsExactly("e2e3", "e2e4", "e2e5", "e2e6", "e2e7", "e2e8")
        assertThat(moves.single { it.to == Square.parse("e8") }.isCapture).isTrue()
    }

    /** A knight is even more helpless: it has no move at all along a rook pin line. */
    @Test
    fun pinnedKnightHasNoLegalMovesAtAll() {
        // White Kd1, white Nd2, black Rd8 (open d-file), black Kh8. The d-file pin is absolute:
        // every knight move steps off it and would expose the king.
        val pos = Position.fromFen("3r3k/8/8/8/8/8/3N4/3K4 w - - 0 1")
        assertThat(RuleEngine.legalMoves(pos, Square.parse("d2"))).isEmpty()
    }

    /** A pinned pawn may push along the file but may not capture sideways off it. */
    @Test
    fun pinnedPawnMayPushAlongTheFileButNotCaptureOffIt() {
        // White Ke1, white Pe2, black Re8, black pawns d3 and f3 as capture bait.
        val pos = Position.fromFen("4r3/8/8/8/8/3p1p2/4P3/4K3 w - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("e2"))
        assertThat(moves.map { it.uci() }.sorted()).containsExactly("e2e3", "e2e4")
        assertThat(moves.none { it.isCapture }).isTrue()
    }

    private fun play(pos: Position, uci: String): Position =
        RuleEngine.applyMove(pos, RuleEngine.legalMoves(pos).first { it.uci() == uci })
}
