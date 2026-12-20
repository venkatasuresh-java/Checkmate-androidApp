package com.developersstop.checkmate.engine

/**
 * Perft — counts leaf positions reachable by legal moves to a given depth.
 *
 * This is the engine's correctness oracle. Published perft results for well-known positions
 * are fixed numbers, so any mistake in pawn double-steps, en passant, castling rights,
 * promotion expansion, pins or check detection makes a count disagree. A wrong move generator
 * rarely shows up as an obvious crash; it shows up as an off-by-a-few node count.
 *
 * Not used by the app at runtime. Compiled into the engine module so both the JVM tests and a
 * debug entry point can call it.
 */
object Perft {

    /** Legal leaf count at [depth] from [pos]. */
    fun perft(pos: Position, depth: Int): Long {
        if (depth == 0) return 1
        if (depth == 1) return divCaptureCount(pos)
        var total = 0L
        for (move in RuleEngine.legalMoves(pos)) {
            total += perft(RuleEngine.applyMove(pos, move), depth - 1)
        }
        return total
    }

    /** Depth-1 fast path: every legal move is one leaf. */
    private fun divCaptureCount(pos: Position): Long = RuleEngine.legalMoves(pos).size.toLong()

    /**
     * Perft broken down by first move, for diagnosing which rule is wrong.
     * Each entry is `e2e4: 197281` — compare against a known-good split list.
     */
    fun perftSplit(pos: Position, depth: Int): Map<String, Long> {
        val out = LinkedHashMap<String, Long>()
        for (move in RuleEngine.legalMoves(pos)) {
            out[move.uci()] = perft(RuleEngine.applyMove(pos, move), depth - 1)
        }
        return out
    }

    /** A published expectation to assert against. */
    data class Expectation(
        val name: String,
        val fen: String,
        val depth: Int,
        val expectedNodes: Long
    )

    /**
     * Standard published results, cross-checked against chessprogramming.org/Perft_Results.
     * Depths 1-4 only: depth 5 from the start position is 4,865,609 nodes and is slow enough on
     * a cold JVM to be worth a separate tagged test.
     *
     * Revision note: the first draft of this table carried three transcription errors — start
     * depth 3 written as 8,904 instead of 8,902, the position-4 and position-5 rows swapped, and
     * position 5's counts duplicated into position 6's rows. Caught by the test agents writing
     * against this table; the values below are the canonical ones.
     */
    val PUBLISHED: List<Expectation> = listOf(
        Expectation("start", Board.START_FEN, 1, 20),
        Expectation("start", Board.START_FEN, 2, 400),
        Expectation("start", Board.START_FEN, 3, 8_902),
        Expectation("start", Board.START_FEN, 4, 197_281),
        Expectation("kiwipete", FenGenerator.TestPositions.KIWIPETE, 1, 48),
        Expectation("kiwipete", FenGenerator.TestPositions.KIWIPETE, 2, 2_039),
        Expectation("position3", FenGenerator.TestPositions.POSITION_3, 1, 14),
        Expectation("position3", FenGenerator.TestPositions.POSITION_3, 2, 191),
        Expectation("position3", FenGenerator.TestPositions.POSITION_3, 3, 2_812),
        Expectation("position3", FenGenerator.TestPositions.POSITION_3, 4, 43_238),
        Expectation("position4", FenGenerator.TestPositions.POSITION_4, 1, 6),
        Expectation("position4", FenGenerator.TestPositions.POSITION_4, 2, 264),
        Expectation("position4", FenGenerator.TestPositions.POSITION_4, 3, 9_467),
        Expectation("position5", FenGenerator.TestPositions.POSITION_5, 1, 44),
        Expectation("position5", FenGenerator.TestPositions.POSITION_5, 2, 1_486),
        Expectation("position5", FenGenerator.TestPositions.POSITION_5, 3, 62_379),
        Expectation("position6", FenGenerator.TestPositions.POSITION_6, 1, 46),
        Expectation("position6", FenGenerator.TestPositions.POSITION_6, 2, 2_079),
        Expectation("position6", FenGenerator.TestPositions.POSITION_6, 3, 89_890)
    )

    /** Start position at depth 5, kept out of the default suite for runtime reasons. */
    val START_DEPTH_5 = Expectation("start", Board.START_FEN, 5, 4_865_609)
}
