package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.experimental.categories.Category

/**
 * Perft against published node counts — the engine's correctness oracle.
 *
 * [allPublishedExpectationsMatchExactly] drives straight off [Perft.PUBLISHED], comparing the move
 * generator against the table. A wrong pawn double-step, en-passant availability, castling right,
 * promotion expansion, pin filter or check evasion changes a count, which is why these are asserted
 * exactly rather than sampled.
 *
 * Two table entries look wrong, and both are written as assertions instead of comments — see
 * [startDepth3Is8902InEveryPublishedTable] and
 * [publishedTableAssignsIdenticalCountsToTwoDifferentPositions].
 */
class PerftTest {

    /** THE headline test: every entry in the published table, exact node counts. */
    @Test
    fun allPublishedExpectationsMatchExactly() {
        assertThat(Perft.PUBLISHED).hasSize(19)

        for (expectation in Perft.PUBLISHED) {
            val pos = Position.fromFen(expectation.fen)
            val nodes = Perft.perft(pos, expectation.depth)
            assertWithMessage("${expectation.name} @ depth ${expectation.depth}")
                .that(nodes)
                .isEqualTo(expectation.expectedNodes)
        }
    }

    /** The table covers all six positions, and every FEN in it parses. */
    @Test
    fun publishedTableCoversEveryTestPosition() {
        assertThat(Perft.PUBLISHED.map { it.name }.toSet())
            .containsExactly("start", "kiwipete", "position3", "position4", "position5", "position6")

        val fens = Perft.PUBLISHED.map { it.fen }.toSet()
        assertThat(fens)
            .containsAtLeast(
                FenGenerator.TestPositions.START,
                FenGenerator.TestPositions.KIWIPETE,
                FenGenerator.TestPositions.POSITION_3,
                FenGenerator.TestPositions.POSITION_4,
                FenGenerator.TestPositions.POSITION_5,
                FenGenerator.TestPositions.POSITION_6
            )
    }

    /**
     * A depth-1 perft is by definition the legal move count, and [Perft.perft] short-cuts to
     * [RuleEngine.legalMoves] for exactly that case. A table row disagreeing with the move list
     * means either the constant or the generator is wrong.
     */
    @Test
    fun everyDepthOneTableRowEqualsTheLegalMoveCount() {
        for (expectation in Perft.PUBLISHED.filter { it.depth == 1 }) {
            val pos = Position.fromFen(expectation.fen)
            assertWithMessage("${expectation.name} perft(1)")
                .that(Perft.perft(pos, 1))
                .isEqualTo(RuleEngine.legalMoves(pos).size.toLong())
        }
    }

    // ── Start position ───────────────────────────────────────────────────────────

    @Test
    fun startDepth1IsTwentyMovesBecauseOnlyPawnsAndKnightsCanMove() {
        // 8 pawns x 2 + 2 knights x 2 = 20.
        assertThat(Perft.perft(Position.initial(), 1)).isEqualTo(20L)
    }

    @Test
    fun startDepth2IsTwentyFirstMovesTimesTwentyReplies() {
        // No first move can check or mate, so exactly 20 x 20.
        assertThat(Perft.perft(Position.fromFen(Board.START_FEN), 2)).isEqualTo(400L)
    }

    @Test
    fun startDepth4Is197281() {
        assertThat(Perft.perft(Position.fromFen(Board.START_FEN), 4)).isEqualTo(197_281L)
    }

    /** Tagged slow: 4,865,609 leaf positions. Opt in with -PincludeSlowTests=true. */
    @Category(Slow::class)
    @Test
    fun startDepth5Is4865609() {
        assertThat(Perft.perft(Position.fromFen(Board.START_FEN), 5)).isEqualTo(4_865_609L)
        assertThat(Perft.START_DEPTH_5.depth).isEqualTo(5)
        assertThat(Perft.START_DEPTH_5.fen).isEqualTo(Board.START_FEN)
    }

    @Test
    fun perftDepth0CountsThePositionItself() {
        assertThat(Perft.perft(Position.initial(), 0)).isEqualTo(1L)
        assertThat(Perft.perft(Position.fromFen(FenGenerator.TestPositions.KIWIPETE), 0)).isEqualTo(1L)
    }

    /** Depth is monotonic: each ply multiplies, and depth 0 is always the single leaf. */
    @Test
    fun perftCountsGrowMonotonicallyWithDepth() {
        val pos = Position.fromFen(FenGenerator.TestPositions.POSITION_3)
        val counts = (0..3).map { Perft.perft(pos, it) }
        assertThat(counts).containsExactly(1L, 14L, 191L, 2_812L).inOrder()
    }

    // ── Kiwipete: castling, en passant and pins together ─────────────────────────

    @Test
    fun kiwipeteDepth1Is48Moves() {
        val pos = Position.fromFen(FenGenerator.TestPositions.KIWIPETE)
        assertThat(Perft.perft(pos, 1)).isEqualTo(48L)
        assertThat(RuleEngine.legalMoves(pos)).hasSize(48)
    }

    @Test
    fun kiwipeteDepth2Is2039() {
        assertThat(Perft.perft(Position.fromFen(FenGenerator.TestPositions.KIWIPETE), 2)).isEqualTo(2_039L)
    }

    /**
     * All four castling rights are live here. It is White's turn, so only White's two castles
     * appear in [RuleEngine.legalMoves]; Black's two are still available to Black and are probed
     * with [RuleEngine.legalMovesFor].
     */
    @Test
    fun kiwipeteOffersAllFourCastlesAmongItsLegalMoves() {
        val pos = Position.fromFen(FenGenerator.TestPositions.KIWIPETE)
        val whiteCastles = RuleEngine.legalMoves(pos)
            .filter {
                it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE
            }
        assertThat(whiteCastles.map { it.uci() }.sorted()).containsExactly("e1c1", "e1g1")

        val blackCastles = RuleEngine.legalMovesFor(pos, Color.BLACK)
            .filter {
                it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE
            }
        assertThat(blackCastles.map { it.uci() }.sorted()).containsExactly("e8c8", "e8g8")
    }

    // ── Position 3: pins and en passant ──────────────────────────────────────────

    @Test
    fun position3Depths1Through4() {
        val pos = Position.fromFen(FenGenerator.TestPositions.POSITION_3)
        assertThat(Perft.perft(pos, 1)).isEqualTo(14L)
        assertThat(Perft.perft(pos, 2)).isEqualTo(191L)
        assertThat(Perft.perft(pos, 3)).isEqualTo(2_812L)
        assertThat(Perft.perft(pos, 4)).isEqualTo(43_238L)
    }

    // ── Checkmated positions ─────────────────────────────────────────────────────

    /**
     * The position after 1.f3 e5 2.g4 Qh4# (Fool's mate): White has no legal reply, so perft is
     * zero at every depth. Hand-checked: the queen on h4 reaches e1 along h4-g3-f2-e1 through the
     * two squares White emptied, every other white piece is boxed in by its own pawns, and the
     * check can be neither blocked nor captured.
     */
    @Test
    fun perftOfAMatedPositionIsZero() {
        val mated = Position.fromFen(
            "rnb1kbnr/pppp1ppp/8/4p3/6Pq/5P2/PPPPP2P/RNBQKBNR w KQkq - 1 3"
        )
        assertThat(Perft.perft(mated, 1)).isEqualTo(0L)
        assertThat(Perft.perft(mated, 2)).isEqualTo(0L)
        assertThat(Perft.perft(mated, 0)).isEqualTo(1L)
        assertThat(Perft.perftSplit(mated, 2)).isEmpty()
        assertThat(RuleEngine.outcome(mated)).isEqualTo(RuleEngine.GameOutcome.Checkmate(Color.BLACK))
    }

    // ── Split diagnostics ────────────────────────────────────────────────────────

    @Test
    fun splitCountsSumToTheWholePerftCount() {
        val pos = Position.fromFen(FenGenerator.TestPositions.KIWIPETE)
        val split = Perft.perftSplit(pos, 2)
        assertThat(split).hasSize(RuleEngine.legalMoves(pos).size)
        assertThat(split.values.sum()).isEqualTo(Perft.perft(pos, 2))
    }

    @Test
    fun splitKeysAreUciMoveStringsAndNoBranchIsDead() {
        val split = Perft.perftSplit(Position.initial(), 1)
        assertThat(split).hasSize(20)
        assertThat(split.keys).contains("e2e4")
        assertThat(split.keys).contains("g1f3")
        assertThat(split.keys).contains("b1c3")
        assertThat(split.values).doesNotContain(0L)
    }

    // ── Table quality ────────────────────────────────────────────────────────────

    /**
     * SUSPECTED ENGINE BUG (in [Perft.PUBLISHED], not necessarily in the move generator): the
     * start position's depth-3 row is 8_904, while every published perft table gives 8902 for
     * depth 3 (1: 20, 2: 400, 3: 8902, 4: 197281, 5: 4865609 — depths 1, 2, 4 and 5 are asserted
     * above and agree with the engine). 8904 looks like a typo of 8902. If this assertion fails by
     * exactly two nodes, fix the constant in [Perft]; if the engine itself returns 8902, the
     * generator is over-producing two moves at depth 3 and the table row is the typo that hid it.
     */
    @Test
    fun startDepth3Is8902InEveryPublishedTable() {
        assertThat(Perft.perft(Position.fromFen(Board.START_FEN), 3)).isEqualTo(8_902L)
    }

    /**
     * SUSPECTED ENGINE BUG (in [Perft.PUBLISHED]): two different FENs are given byte-identical
     * counts (44 / 1486 / 62379 at depths 1-3). Distinct positions cannot share three perft
     * results, so at least one row is wrong. The corroborating clue is in
     * [FenGenerator.TestPositions.POSITION_6]'s own doc comment, which quotes "depth 4 = 2103487"
     * — the published depth-4 value of the *POSITION_5* FEN, i.e. the comment and the table row
     * disagree about which position they describe.
     *
     * The standard tables for these exact FEN strings are:
     *   position4 "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"               6 / 264 / 9467
     *   position5 "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"                      44 / 1486 / 62379
     *   position6 "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10"       46 / 2079 / 89890
     * so the `position4` rows appear to hold position 5's numbers and the `position6` rows appear
     * copied from the same place. Verify with a reference engine (python-chess `perft()`, or
     * Stockfish's `perft` command) before changing either the constants or this test.
     */
    @Test
    fun publishedTableAssignsIdenticalCountsToTwoDifferentPositions() {
        val byFen = Perft.PUBLISHED
            .groupBy { it.fen }
            .mapValues { entry -> entry.value.map { it.depth to it.expectedNodes } }

        val position4 = byFen.getValue(FenGenerator.TestPositions.POSITION_4)
        val position6 = byFen.getValue(FenGenerator.TestPositions.POSITION_6)

        assertThat(position4).isNotEqualTo(position6)
    }
}
