package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * [SanGenerator.san] and [SanGenerator.pgn].
 *
 * Disambiguation rules implemented by SanGenerator.disambiguation: among the side's OTHER pieces
 * of the same type that can legally reach the same destination — if none share the mover's FILE
 * the file letter is used; else if none share the mover's RANK the rank digit is used; else the
 * full origin square. Note the precedence: when rivals exist, the FILE is preferred, which is why
 * two knights on b1 and b3 that both reach d2 produce N1d2/N3d2 (they share the b-file, so the
 * file test fails and the rank is used), while two knights on b1 and f3 reaching d2 produce
 * Nbd2/Nfd2 (different files, file wins).
 */
class SanTest {

    // ── Plain moves ──────────────────────────────────────────────────────────────────

    @Test
    fun pawnMoveFromE2ToE4IsPlainE4WithNoDisambiguation() {
        val pos = Position.initial()
        assertThat(SanGenerator.san(pos, findMove(pos, "e2", "e4"))).isEqualTo("e4")
    }

    @Test
    fun knightMoveFromG1ToF3IsNf3() {
        val pos = Position.initial()
        assertThat(SanGenerator.san(pos, findMove(pos, "g1", "f3"))).isEqualTo("Nf3")
    }

    @Test
    fun aQuietPawnPushCarriesNoFileLetterAndNoCaptureMark() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "e2", "e3"))).isEqualTo("e3")
        assertThat(SanGenerator.san(pos, findMove(pos, "e2", "e4"))).isEqualTo("e4")
    }

    // ── Pawn captures: originating file, not destination file ────────────────────────

    @Test
    fun pawnCaptureIsExd5WithTheOriginatingFile() {
        // White pawn e4, black pawn d5.
        val pos = Position.fromFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "e4", "d5"))).isEqualTo("exd5")
    }

    @Test
    fun pawnCaptureFromTheGFileIsGxh3() {
        // White pawn g2, black pawn h3: g2xh3.
        val pos = Position.fromFen("4k3/8/8/8/8/7p/6P1/4K3 w - - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "g2", "h3"))).isEqualTo("gxh3")
    }

    // ── Castling ─────────────────────────────────────────────────────────────────────

    @Test
    fun kingsideCastlingIsO_O() {
        val pos = Position.fromFen("4k2r/8/8/8/8/8/8/4K2R w K - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "e1", "g1"))).isEqualTo("O-O")
    }

    @Test
    fun queensideCastlingIsO_O_O() {
        val pos = Position.fromFen("r3k3/8/8/8/8/8/8/R3K3 w Q - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "e1", "c1"))).isEqualTo("O-O-O")
    }

    // ── Check and mate suffixes ──────────────────────────────────────────────────────

    @Test
    fun aCheckingMoveGetsAPlusSuffix() {
        // Re8+ : the rook lands on rank 8 giving check to the black king on a8 (b8/c8/d8 clear).
        val pos = Position.fromFen("k7/8/8/8/8/8/8/4R1K1 w - - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "e1", "e8"))).isEqualTo("Re8+")
    }

    @Test
    fun aMatingMoveGetsAHashSuffix() {
        // Fool's mate: the last move Qh4 is mate, so san ends in '#'.
        var pos = play(Position.initial(), "f2f3")
        pos = play(pos, "e7e5")
        pos = play(pos, "g2g4")
        assertThat(SanGenerator.san(pos, findMove(pos, "d8", "h4"))).isEqualTo("Qh4#")
    }

    @Test
    fun sanPlainStripsBothSuffixes() {
        val pos = Position.fromFen("k7/8/8/8/8/8/8/4R1K1 w - - 0 1")
        assertThat(SanGenerator.sanPlain(pos, findMove(pos, "e1", "e8"))).isEqualTo("Re8")
    }

    @Test
    fun aQuietMoveGetsNeitherSuffix() {
        val pos = Position.initial()
        assertThat(SanGenerator.san(pos, findMove(pos, "e2", "e4"))).isEqualTo("e4")
    }

    // ── Promotion ────────────────────────────────────────────────────────────────────

    @Test
    fun promotionToQueenIsE8EqualsQ() {
        // Black king parked on h5 so the new piece delivers no check (a quiet promotion).
        val pos = Position.fromFen("8/P7/8/7k/8/8/8/4K3 w - - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "a7", "a8"))).isEqualTo("a8=Q")
    }

    @Test
    fun promotionByCaptureCarriesBothTheFileAndThePiece() {
        // White pawn a7, black rook b8: a7xb8=Q. Black king on h5 stays out of check.
        val pos = Position.fromFen("1r6/P7/8/7k/8/8/8/4K3 w - - 0 1")
        assertThat(SanGenerator.san(pos, findMove(pos, "a7", "b8"))).isEqualTo("axb8=Q")
    }

    @Test
    fun eachUnderpromotionUsesItsOwnSanLetter() {
        val pos = Position.fromFen("8/P7/8/7k/8/8/8/4K3 w - - 0 1")
        assertThat(SanGenerator.san(pos, uci(pos, "a7a8q"))).isEqualTo("a8=Q")
        assertThat(SanGenerator.san(pos, uci(pos, "a7a8r"))).isEqualTo("a8=R")
        assertThat(SanGenerator.san(pos, uci(pos, "a7a8b"))).isEqualTo("a8=B")
        assertThat(SanGenerator.san(pos, uci(pos, "a7a8n"))).isEqualTo("a8=N")
    }

    // ── Disambiguation ───────────────────────────────────────────────────────────────

    /**
     * Expected "Nbd2"/"Nfd2". Knights on b1 and f3 both reach d2; they sit on different files, so
     * disambiguation() takes its first branch — `!shareFile -> fileChar` — and emits the file
     * letter of the mover.
     */
    @Test
    fun twoKnightsOnDifferentFilesDisambiguateByFile() {
        val pos = Position.fromFen("4k3/8/8/8/8/5N2/8/1N2K3 w - - 0 1")
        val fromB1 = RuleEngine.legalMoves(pos, Square.parse("b1")).single { it.to == Square.parse("d2") }
        val fromF3 = RuleEngine.legalMoves(pos, Square.parse("f3")).single { it.to == Square.parse("d2") }
        assertThat(SanGenerator.san(pos, fromB1)).isEqualTo("Nbd2")
        assertThat(SanGenerator.san(pos, fromF3)).isEqualTo("Nfd2")
    }

    /**
     * Expected "N1d2"/"N3d2". Knights on b1 and b3 both reach d2; they share the b-file, so the
     * file branch fails (`shareFile` is true) and the second branch emits the mover's rank digit.
     */
    @Test
    fun twoKnightsSharingAFileDisambiguateByRank() {
        val pos = Position.fromFen("4k3/8/8/8/8/1N6/8/1N2K3 w - - 0 1")
        val fromB1 = RuleEngine.legalMoves(pos, Square.parse("b1")).single { it.to == Square.parse("d2") }
        val fromB3 = RuleEngine.legalMoves(pos, Square.parse("b3")).single { it.to == Square.parse("d2") }
        assertThat(SanGenerator.san(pos, fromB1)).isEqualTo("N1d2")
        assertThat(SanGenerator.san(pos, fromB3)).isEqualTo("N3d2")
    }

    /**
     * Expected "Qd1e3"-style full-square output is NOT reachable with a queen here; the classic
     * full-square case is three or more rooks/knights. Two rooks on a1, a5 and a8 all reaching a3
     * share the a-file AND no single rank is unique, so disambiguation falls through to the
     * origin square. With only the two rooks a1/a8 both reaching a5 the file is shared and the
     * ranks differ, so the rank digit is used: R1a5 / R8a5.
     */
    @Test
    fun twoRooksOnOneFileDisambiguateByRank() {
        val pos = Position.fromFen("4k3/8/8/R7/8/8/8/R3K3 w - - 0 1")
        val fromA1 = RuleEngine.legalMoves(pos, Square.parse("a1")).single { it.to == Square.parse("a4") }
        val fromA5 = RuleEngine.legalMoves(pos, Square.parse("a5")).single { it.to == Square.parse("a4") }
        assertThat(SanGenerator.san(pos, fromA1)).isEqualTo("R1a4")
        assertThat(SanGenerator.san(pos, fromA5)).isEqualTo("R5a4")
    }

    @Test
    fun twoRooksOnOneRankDisambiguateByFileOnAnEmptyTarget() {
        // Rooks a1 and h1, white king d2 so the first rank is clear — both rooks reach f1.
        val pos = Position.fromFen("4k3/8/8/8/8/8/3K4/R6R w - - 0 1")
        val fromA1 = RuleEngine.legalMoves(pos, Square.parse("a1")).single { it.to == Square.parse("f1") }
        val fromH1 = RuleEngine.legalMoves(pos, Square.parse("h1")).single { it.to == Square.parse("f1") }
        assertThat(SanGenerator.san(pos, fromA1)).isEqualTo("Raf1")
        assertThat(SanGenerator.san(pos, fromH1)).isEqualTo("Rhf1")
    }

    /** No rivals at all: no disambiguation, even for a piece type with several copies on the board. */
    @Test
    fun noDisambiguationWhenOnlyOnePieceOfThatTypeCanReachTheSquare() {
        val pos = Position.initial()
        // Both knights could in principle reach e2? No: Nb1-e2 is legal, Ng1-e2 is legal — they
        // DO rival. Pick f3 instead: only the g1 knight reaches it from the start position.
        assertThat(SanGenerator.san(pos, findMove(pos, "g1", "f3"))).isEqualTo("Nf3")
    }

    /**
     * Expected "Nbd2"/"Nfd2" with a comment on the intent: the rivals list is filtered by LEGAL
     * moves, so a pinned knight that could pseudo-reach the square does not force disambiguation.
     * Here the f3 knight is pinned by the e8 rook against the e1 king (black rook e8, white king
     * e1, white knights b1 and f3... no — pin runs along the e-file). Construct: white Ke1, white
     * Ne2 (pinned by black Re8), white Nb1; target d2? Ne2 cannot move at all, so only Nb1 rivals.
     */
    @Test
    fun aPinnedRivalDoesNotForceDisambiguation() {
        // White Ke1, Ne2 (absolutely pinned by the black rook on e8), Nb1. Target c3:
        // Nb1 can reach c3; Ne2 cannot (it is pinned and a knight has no move along the file).
        val pos = Position.fromFen("4r3/8/8/8/8/8/4N3/1N2K3 w - - 0 1")
        val fromB1 = RuleEngine.legalMoves(pos, Square.parse("b1")).single { it.to == Square.parse("c3") }
        assertThat(SanGenerator.san(pos, fromB1)).isEqualTo("Nc3")
    }

    // ── PGN ──────────────────────────────────────────────────────────────────────────

    /** "1. e4 e5 2. Nf3 Nc6" for the four moves that open practically every chess game. */
    @Test
    fun pgnProducesStandardNumberedMovetext() {
        var pos: Position = Position.initial()
        val moves = ArrayList<Move>()
        for (uci in listOf("e2e4", "e7e5", "g1f3", "b8c6")) {
            moves.add(RuleEngine.legalMoves(pos).first { it.uci() == uci })
            pos = RuleEngine.applyMove(pos, moves.last())
        }
        assertThat(SanGenerator.pgn(Position.initial(), moves)).isEqualTo("1. e4 e5 2. Nf3 Nc6 *")
    }

    /** Scholar's mate: the movetext carries the '#' on the final move. */
    @Test
    fun pgnIncludesCheckAndMateSuffixes() {
        var pos: Position = Position.initial()
        val moves = ArrayList<Move>()
        for (uci in listOf("e2e4", "e7e5", "d1h5", "b8c6", "f1c4", "g8f6", "h5f7")) {
            moves.add(RuleEngine.legalMoves(pos).first { it.uci() == uci })
            pos = RuleEngine.applyMove(pos, moves.last())
        }
        assertThat(SanGenerator.pgn(Position.initial(), moves))
            .isEqualTo("1. e4 e5 2. Qh5 Nc6 3. Bc4 Nf6 4. Qxf7# *")
    }

    /** A custom result token is appended verbatim. */
    @Test
    fun pgnAppendsTheResultToken() {
        var pos: Position = Position.initial()
        val moves = ArrayList<Move>()
        for (uci in listOf("e2e4", "e7e5")) {
            moves.add(RuleEngine.legalMoves(pos).first { it.uci() == uci })
            pos = RuleEngine.applyMove(pos, moves.last())
        }
        assertThat(SanGenerator.pgn(Position.initial(), moves, "1-0")).isEqualTo("1. e4 e5 1-0")
    }

    /** A game that starts with Black to move prints the ellipsis form. */
    @Test
    fun pgnStartingFromBlackToMoveUsesTheEllipsisForm() {
        val start = Position.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR b KQkq - 0 1")
        var pos = start
        val moves = ArrayList<Move>()
        for (uci in listOf("e7e5", "e2e4")) {
            moves.add(RuleEngine.legalMoves(pos).first { it.uci() == uci })
            pos = RuleEngine.applyMove(pos, moves.last())
        }
        assertThat(SanGenerator.pgn(start, moves)).isEqualTo("1. .. e5 2. e4 *")
    }

    /** An empty move list still emits a movetext line with just the result. */
    @Test
    fun pgnOfNoMovesIsJustTheResult() {
        assertThat(SanGenerator.pgn(Position.initial(), emptyList())).isEqualTo("1. *")
    }

    private fun play(pos: Position, uci: String): Position =
        RuleEngine.applyMove(pos, RuleEngine.legalMoves(pos).first { it.uci() == uci })

    private fun findMove(pos: Position, from: String, to: String): Move =
        RuleEngine.legalMoves(pos, Square.parse(from)).first { it.to == Square.parse(to) }

    private fun uci(pos: Position, uci: String): Move =
        RuleEngine.legalMoves(pos).first { it.uci() == uci }
}
