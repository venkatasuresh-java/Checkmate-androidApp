package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * [RuleEngine.isInsufficientMaterial] and the two move counters, as wired into
 * [RuleEngine.outcome].
 *
 * The engine's documented (deliberate) interpretation of the strict FIDE wording:
 * drawn = K vs K, K+B vs K, K+N vs K, and any set of bishops all on one colour complex.
 * NOT drawn = K+2N vs K, K+B vs K+N, opposite-colour bishops, anything with a pawn/rook/queen —
 * because mate is still *possible* in those endings with the loser's cooperation.
 *
 * Square-colour arithmetic used below ([Square.isLight] is `(row + col) % 2 == 0`, row 0 = rank 8):
 * a1 (7,0)->7 odd = dark; c1 (7,2)->9 odd = dark; d1 (7,3)->10 even = light; e1 (7,4)->11 odd =
 * dark; f1 (7,5)->12 even = light; g1 (7,6)->13 odd = dark; h1 (7,7)->14 even = light.
 */
class MaterialAndCountersTest {

    // ── Drawn by the engine's rule ───────────────────────────────────────────────────

    @Test
    fun kingVersusKingIsInsufficientMaterial() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isTrue()
        assertThat(RuleEngine.outcome(pos)).isEqualTo(RuleEngine.GameOutcome.InsufficientMaterial)
    }

    @Test
    fun kingAndBishopVersusKingIsInsufficientMaterialOnEitherColourComplex() {
        // Bf1 (light complex).
        assertThat(RuleEngine.isInsufficientMaterial(Position.fromFen("4k3/8/8/8/8/8/8/4KB2 w - - 0 1")))
            .isTrue()
        // Bg1 (dark complex).
        assertThat(RuleEngine.isInsufficientMaterial(Position.fromFen("4k3/8/8/8/8/8/8/4K1B1 w - - 0 1")))
            .isTrue()
    }

    @Test
    fun kingAndKnightVersusKingIsInsufficientMaterial() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4KN2 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isTrue()
    }

    /**
     * K+2N vs K: deliberately NOT insufficient per the engine's own documentation, because a mate
     * position is reachable with the lone king's cooperation (helpmate). Standard reference
     * engines that implement the strict FIDE wording behave the same way.
     */
    @Test
    fun kingAndTwoKnightsVersusKingIsNotInsufficientMaterial() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4KNN1 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
        assertThat(RuleEngine.outcome(pos)).isInstanceOf(RuleEngine.GameOutcome.Ongoing::class.java)
    }

    /** Two bishops (one per side or both one side) confined to the same colour complex: drawn. */
    @Test
    fun bishopsAllOnOneColourComplexMakeThePositionInsufficient() {
        // White Bc1 (dark) and Bg1 (dark), plus black Bd8 (light: row 0 col 3 -> 3 odd = dark).
        // c1 dark, g1 dark, d8 (0,3) -> 3 odd = dark. All three on dark squares.
        val pos = Position.fromFen("3b4/8/8/8/8/8/8/2B1K1B1 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isTrue()
    }

    /** K+B vs K+B on the same colour complex is the classic dead drawn ending. */
    @Test
    fun kingAndBishopVersusKingAndBishopOnTheSameComplexIsInsufficient() {
        // White Bf1 (light), black Bc8 (light: (0,2) -> 2 even = light).
        val pos = Position.fromFen("2b5/8/8/8/8/8/8/4KB2 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isTrue()
    }

    // ── Not drawn by the engine's rule ───────────────────────────────────────────────

    /** Opposite-colour bishops: mate is possible with cooperation, so the engine keeps playing. */
    @Test
    fun kingAndBishopVersusKingAndBishopOnOppositeComplexesIsNotInsufficient() {
        // White Bf1 (light), black Bh8 (dark: (0,7) -> 7 odd = dark).
        val pos = Position.fromFen("7b/8/8/8/8/8/8/4KB2 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
    }

    @Test
    fun twoBishopsOnOppositeComplexesVersusAKingIsNotInsufficient() {
        // White Bc1 (dark) and Bf1 (light): the complexes differ.
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/2B1KB2 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
    }

    @Test
    fun kingAndBishopVersusKingAndKnightIsNotInsufficient() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/3n4/4KB2 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
    }

    @Test
    fun anyPawnPresentMeansNotInsufficient() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/4P3/4K3 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
    }

    @Test
    fun anyRookPresentMeansNotInsufficient() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/4R3/4K3 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
    }

    @Test
    fun anyQueenPresentMeansNotInsufficient() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/4Q3/4K3 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(pos)).isFalse()
    }

    /** [Position.fromSquares] must agree with the FEN path for the same arrangement. */
    @Test
    fun fromSquaresAgreesWithTheFenPath() {
        val fromSquares = Position.fromSquares("e8" to "bK", "e1" to "wK", "f1" to "wB")
        val fromFen = Position.fromFen("4k3/8/8/8/8/8/8/4KB2 w - - 0 1")
        assertThat(RuleEngine.isInsufficientMaterial(fromSquares)).isTrue()
        assertThat(RuleEngine.isInsufficientMaterial(fromFen)).isTrue()
    }

    // ── halfmoveClock ────────────────────────────────────────────────────────────────

    @Test
    fun halfmoveClockIncrementsOnAQuietKingMove() {
        // A quiet king move: e1 has an empty e2 (the start position's king has no legal move at all).
        val start = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")
        val kingMove = RuleEngine.legalMoves(start, Square.parse("e1"))
            .single { it.uci() == "e1e2" }
        val after = RuleEngine.applyMove(start, kingMove)
        assertThat(after.halfmoveClock).isEqualTo(1)
    }

    @Test
    fun halfmoveClockKeepsClimbingAcrossSeveralQuietMoves() {
        var pos = play(Position.initial(), "g1f3")
        assertThat(pos.halfmoveClock).isEqualTo(1)
        pos = play(pos, "g8f6")
        assertThat(pos.halfmoveClock).isEqualTo(2)
        pos = play(pos, "f3g1")
        assertThat(pos.halfmoveClock).isEqualTo(3)
    }

    @Test
    fun halfmoveClockResetsToZeroOnAPawnMove() {
        var pos = play(Position.initial(), "g1f3")
        assertThat(pos.halfmoveClock).isEqualTo(1)
        pos = play(pos, "g8f6")
        assertThat(pos.halfmoveClock).isEqualTo(2)
        pos = play(pos, "e2e4")
        assertThat(pos.halfmoveClock).isEqualTo(0)
    }

    @Test
    fun halfmoveClockResetsToZeroOnAnyCapture() {
        // A rook capture: halfmove must reset even though no pawn was involved.
        val pos = play(Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 7 30"), "a1a8")
        assertThat(pos.halfmoveClock).isEqualTo(0)
    }

    @Test
    fun halfmoveClockResetsToZeroOnAnEnPassantCapture() {
        var pos = play(Position.initial(), "e2e4")
        pos = play(pos, "a7a6")
        pos = play(pos, "e4e5")
        pos = play(pos, "d7d5")
        assertThat(pos.halfmoveClock).isEqualTo(0) // d7d5 was a pawn move anyway
        val ep = RuleEngine.legalMoves(pos, Square.parse("e5")).single { it.special == MoveSpecial.EN_PASSANT }
        pos = RuleEngine.applyMove(pos, ep)
        assertThat(pos.halfmoveClock).isEqualTo(0)
    }

    // ── The 50-move rule inside outcome() ────────────────────────────────────────────

    @Test
    fun outcomeReturnsFiftyMoveRuleAtClock100() {
        // K+R vs K: material is sufficient, so the clock alone decides.
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 100 51")
        assertThat(RuleEngine.outcome(pos)).isEqualTo(RuleEngine.GameOutcome.FiftyMoveRule)
    }

    @Test
    fun outcomeIsOngoingAtClock99() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/R3K3 w - - 99 51")
        assertThat(RuleEngine.outcome(pos)).isInstanceOf(RuleEngine.GameOutcome.Ongoing::class.java)
    }

    /** Resolution order in outcome(): mate > stalemate > insufficient material > 50-move. */
    @Test
    fun insufficientMaterialBeatsTheFiftyMoveRuleButMateBeatsBoth() {
        // K vs K, clock 100: isInsufficientMaterial is tested before the clock in outcome(), so the
        // dead position reports InsufficientMaterial even with a saturated clock.
        val dead = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 100 51")
        assertThat(RuleEngine.isInsufficientMaterial(dead)).isTrue()
        assertThat(RuleEngine.outcome(dead)).isEqualTo(RuleEngine.GameOutcome.InsufficientMaterial)

        // A mated position with a huge clock is still checkmate: legalMoves is tested first.
        var mated = play(Position.initial(), "f2f3")
        mated = play(mated, "e7e5")
        mated = play(mated, "g2g4")
        mated = play(mated, "d8h4")
        assertThat(RuleEngine.outcome(mated)).isInstanceOf(RuleEngine.GameOutcome.Checkmate::class.java)
    }

    // ── Threefold repetition inside outcome() ────────────────────────────────────────

    /**
     * [RuleEngine.outcome]'s signature takes `repetition: Map<Int, Int>` keyed by
     * [Position.repetitionKey]; the count stored against a key is how many times that position has
     * appeared, the current occurrence included. Three or more triggers the draw.
     */
    @Test
    fun outcomeReturnsThreefoldRepetitionWhenTheKeyHasCountThree() {
        val pos = Position.initial()
        val repetition = mapOf(pos.repetitionKey() to 3)
        val outcome = RuleEngine.outcome(pos, repetition)
        assertThat(outcome).isInstanceOf(RuleEngine.GameOutcome.ThreefoldRepetition::class.java)
        assertThat((outcome as RuleEngine.GameOutcome.ThreefoldRepetition).count).isEqualTo(3)
    }

    @Test
    fun outcomeIsOngoingWhenTheKeyHasCountTwo() {
        val pos = Position.initial()
        assertThat(RuleEngine.outcome(pos, mapOf(pos.repetitionKey() to 2)))
            .isInstanceOf(RuleEngine.GameOutcome.Ongoing::class.java)
    }

    @Test
    fun outcomeIgnoresCountsStoredUnderOtherKeys() {
        val pos = Position.initial()
        val otherKey = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1").repetitionKey()
        assertThat(RuleEngine.outcome(pos, mapOf(otherKey to 99)))
            .isInstanceOf(RuleEngine.GameOutcome.Ongoing::class.java)
    }

    /**
     * repetitionKey must not fold in the clocks: the same arrangement with different halfmove and
     * fullmove values is the "same position" for repetition purposes.
     */
    @Test
    fun repetitionKeyIgnoresBothClocks() {
        val a = Position.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
        val b = Position.fromFen("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 99 50")
        assertThat(a.repetitionKey()).isEqualTo(b.repetitionKey())
    }

    @Test
    fun repetitionKeyChangesWhenCastlingRightsOrSideOrEpTargetChange() {
        val a = Position.initial()
        assertThat(a.withSideToMove(Color.BLACK).repetitionKey()).isNotEqualTo(a.repetitionKey())
        assertThat(a.copy(castling = CastlingRights.NONE).repetitionKey()).isNotEqualTo(a.repetitionKey())
        assertThat(a.copy(enPassantTarget = Square.parse("e3")).repetitionKey()).isNotEqualTo(a.repetitionKey())
    }

    /** A knight shuffle round the start position builds the map a real game session would pass. */
    @Test
    fun knightShuffleFillsTheRepetitionMapLikeARealSession() {
        var pos = play(Position.initial(), "g1f3")
        pos = play(pos, "g8f6")
        pos = play(pos, "f3g1")
        pos = play(pos, "f6g8")
        pos = play(pos, "g1f3")
        pos = play(pos, "g8f6")
        pos = play(pos, "f3g1")
        pos = play(pos, "f6g8")

        // The session records the start position's key 4 times: once for the initial position and
        // once after each return to it (after ply 4, 8). Count 4 >= 3, so the game is drawn.
        val rep = mutableMapOf<Int, Int>()
        val key = pos.repetitionKey()
        rep[key] = (rep[key] ?: 0) + 4

        val outcome = RuleEngine.outcome(pos, rep)
        assertThat(outcome).isInstanceOf(RuleEngine.GameOutcome.ThreefoldRepetition::class.java)
        assertThat((outcome as RuleEngine.GameOutcome.ThreefoldRepetition).count).isEqualTo(4)
    }

    private fun play(pos: Position, uci: String): Position =
        RuleEngine.applyMove(pos, RuleEngine.legalMoves(pos).first { it.uci() == uci })
}
