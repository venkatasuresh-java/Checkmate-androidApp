package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Move generation, rule by rule.
 *
 * Every expected value is hand-computed from the diagram in its FEN, so a disagreement means the
 * generator is wrong rather than the expectation. FEN fields are rank-8-first, which maps straight
 * onto the engine's `index = row * 8 + col` (row 0 = rank 8): `8/8/8/8/4N3/8/8/8` is a white knight
 * on e4; `8/8/8/8/1p2R3/8/8/8` is a black pawn on b4 and a white rook on e4.
 */
class MoveGenTest {

    // ── Pawn pushes ──────────────────────────────────────────────────────────────────

    @Test
    fun pawnOnItsHomeRankOffersOneSinglePushAndOneDoublePush() {
        val moves = RuleEngine.legalMoves(Position.initial(), Square.parse("e2"))
        assertThat(moves.map { it.uci() }.sorted()).containsExactly("e2e3", "e2e4")
        val quiet = moves.single { it.special == MoveSpecial.NONE }
        assertThat(quiet.uci()).isEqualTo("e2e3")
        assertThat(quiet.isCapture).isFalse()
        val dbl = moves.single { it.special == MoveSpecial.DOUBLE_PAWN }
        assertThat(dbl.from).isEqualTo(Square.parse("e2"))
        assertThat(dbl.to).isEqualTo(Square.parse("e4"))

        val black = Position.fromFen("4k3/4p3/8/8/8/8/8/4K3 b - - 0 1")
        assertThat(RuleEngine.legalMoves(black, Square.parse("e7")).map { it.uci() }.sorted())
            .containsExactly("e7e5", "e7e6")
    }

    @Test
    fun pawnThatLeftItsHomeRankCanOnlyStepOneSquare() {
        val pos = Position.fromFen("4k3/8/8/8/8/4P3/8/4K3 w - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("e3"))
        assertThat(moves.map { it.uci() }).containsExactly("e3e4")
        assertThat(moves.single().special).isEqualTo(MoveSpecial.NONE)
    }

    @Test
    fun everyStartPawnOffersExactlyTwoPushesAndNothingElse() {
        val pawnMoves = RuleEngine.legalMoves(Position.initial())
            .filter { Piece.typeOf(it.piece) == PieceType.PAWN }
        // 8 files x 2 pushes = 16; no other white piece can move on turn one.
        assertThat(pawnMoves).hasSize(16)
        assertThat(pawnMoves.count { it.special == MoveSpecial.DOUBLE_PAWN }).isEqualTo(8)
        assertThat(pawnMoves.none { it.isCapture }).isTrue()
    }

    @Test
    fun doublePushIsSkippedWhenOnlyTheLandingSquareIsOccupied() {
        // e3 empty, e4 holds a black knight: the step is legal, the jump is not.
        val pos = Position.fromFen("4k3/8/8/8/4n3/8/4P3/4K3 w - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("e2"))
        assertThat(moves.map { it.uci() }).containsExactly("e2e3")
        assertThat(moves.none { it.special == MoveSpecial.DOUBLE_PAWN }).isTrue()
    }

    @Test
    fun doublePushIsSkippedWhenTheIntermediateSquareIsOccupied() {
        // White: the intermediate e3 (also the single-push square) holds a black knight.
        val white = Position.fromFen("4k3/8/8/8/8/4n3/4P3/4K3 w - - 0 1")
        assertThat(RuleEngine.legalMoves(white, Square.parse("e2"))).isEmpty()

        // Black: the intermediate e6 (also the single-push square) holds a white knight.
        val black = Position.fromFen("4k3/4p3/4N3/8/8/8/8/4K3 b - - 0 1")
        assertThat(RuleEngine.legalMoves(black, Square.parse("e7"))).isEmpty()
    }

    @Test
    fun singlePushIsBlockedByWhateverStandsDirectlyAhead() {
        val enemy = Position.fromFen("4k3/8/8/4p3/4P3/8/8/7K w - - 0 1")
        assertThat(RuleEngine.legalMoves(enemy, Square.parse("e4"))).isEmpty()

        val own = Position.fromFen("4k3/8/8/4P3/4P3/8/8/7K w - - 0 1")
        assertThat(RuleEngine.legalMoves(own, Square.parse("e4"))).isEmpty()
    }

    // ── Diagonal capture ─────────────────────────────────────────────────────────────

    @Test
    fun pawnCapturesDiagonallyOnBothFlanksAndNeverStraightAhead() {
        val pos = Position.fromFen("4k3/8/8/3p1p2/4P3/8/8/7K w - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("e4"))
        assertThat(moves.map { it.uci() }.sorted()).containsExactly("e4d5", "e4e5", "e4f5")

        val captures = moves.filter { it.isCapture }
        assertThat(captures).hasSize(2)
        assertThat(captures.map { Square.algebraic(it.capturedSquare) }.sorted())
            .containsExactly("d5", "f5")
        assertThat(captures.map { it.captured }.distinct())
            .containsExactly(Piece.of(Color.BLACK, PieceType.PAWN))
        assertThat(captures.none { it.special == MoveSpecial.EN_PASSANT }).isTrue()
    }

    @Test
    fun diagonalCaptureNeverRunsOffTheAFileOrTheHFile() {
        val aFile = Position.fromFen("4k3/8/8/8/8/1p6/P7/4K3 w - - 0 1")
        assertThat(RuleEngine.legalMoves(aFile, Square.parse("a2")).map { it.uci() }.sorted())
            .containsExactly("a2a3", "a2a4", "a2b3")

        val hFile = Position.fromFen("4k3/8/8/8/8/6p1/7P/7K w - - 0 1")
        assertThat(RuleEngine.legalMoves(hFile, Square.parse("h2")).map { it.uci() }.sorted())
            .containsExactly("h2g3", "h2h3", "h2h4")
    }

    // ── En passant ───────────────────────────────────────────────────────────────────

    @Test
    fun doublePawnMovePublishesTheSkippedSquareViaCreatedEpTarget() {
        val dbl = RuleEngine.legalMoves(Position.initial(), Square.parse("e2"))
            .single { it.special == MoveSpecial.DOUBLE_PAWN }
        assertThat(dbl.createdEpTarget).isEqualTo(Square.parse("e3"))

        val single = RuleEngine.legalMoves(Position.initial(), Square.parse("e2"))
            .single { it.special == MoveSpecial.NONE }
        assertThat(single.createdEpTarget).isEqualTo(Square.NONE)

        val afterDouble = RuleEngine.applyMove(Position.initial(), dbl)
        assertThat(afterDouble.enPassantTarget).isEqualTo(Square.parse("e3"))
        val afterQuiet = RuleEngine.applyMove(
            afterDouble,
            RuleEngine.legalMoves(afterDouble, Square.parse("a7")).single { it.uci() == "a7a6" }
        )
        assertThat(afterQuiet.enPassantTarget).isEqualTo(Square.NONE)
    }

    @Test
    fun enPassantCaptureIsAvailableOnTheNextPly() {
        // 1.e4 a6 2.e5 d5 : the black pawn skipped d6, so exd6 is legal.
        var pos = play(Position.initial(), "e2e4")
        pos = play(pos, "a7a6")
        pos = play(pos, "e4e5")
        pos = play(pos, "d7d5")
        assertThat(pos.enPassantTarget).isEqualTo(Square.parse("d6"))

        val ep = RuleEngine.legalMoves(pos, Square.parse("e5")).single { it.special == MoveSpecial.EN_PASSANT }
        assertThat(ep.from).isEqualTo(Square.parse("e5"))
        assertThat(ep.to).isEqualTo(Square.parse("d6"))
        assertThat(ep.captured).isEqualTo(Piece.of(Color.BLACK, PieceType.PAWN))
        assertThat(ep.createdEpTarget).isEqualTo(Square.NONE)
    }

    @Test
    fun enPassantRemovesThePawnBesideTheMoverNotTheOneOnTheDestinationSquare() {
        var pos = play(Position.initial(), "e2e4")
        pos = play(pos, "a7a6")
        pos = play(pos, "e4e5")
        pos = play(pos, "d7d5")

        val ep = RuleEngine.legalMoves(pos, Square.parse("e5")).single { it.special == MoveSpecial.EN_PASSANT }
        // capturedSquare = the mover's own rank on the destination file.
        assertThat(ep.capturedSquare).isEqualTo(Square.parse("d5"))
        assertThat(ep.capturedSquare).isNotEqualTo(ep.to)

        val result = RuleEngine.applyMove(pos, ep)
        assertThat(result[Square.parse("d5")]).isEqualTo(Piece.EMPTY)
        assertThat(result[Square.parse("d6")]).isEqualTo(Piece.of(Color.WHITE, PieceType.PAWN))
        assertThat(result[Square.parse("e5")]).isEqualTo(Piece.EMPTY)
    }

    @Test
    fun noEnPassantIsOfferedWithoutAnEpTarget() {
        // White e5 facing a black d5 pawn, but no ep target published.
        val pos = Position.fromFen("4k3/8/8/3pP3/8/8/8/7K w - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("e5"))
        assertThat(moves.map { it.uci() }).containsExactly("e5e6")
        assertThat(moves.none { it.special == MoveSpecial.EN_PASSANT }).isTrue()
    }

    // ── Promotion: exactly four moves Q/R/B/N ────────────────────────────────────────

    @Test
    fun promotionExpandsToExactlyFourMovesInMoveGenerator() {
        val pos = Position.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val pseudo = MoveGenerator.pseudoLegalMoves(pos, Square.parse("a7"))
        assertThat(pseudo).hasSize(4)
        assertThat(pseudo.map { it.special }.distinct()).containsExactly(MoveSpecial.PROMOTION)
        assertThat(pseudo.map { it.promotion })
            .containsExactly(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT).inOrder()
        assertThat(pseudo.map { it.uci() })
            .containsExactly("a7a8q", "a7a8r", "a7a8b", "a7a8n").inOrder()
        assertThat(pseudo.map { it.to }.distinct()).containsExactly(Square.parse("a8"))
        assertThat(pseudo.none { it.special == MoveSpecial.DOUBLE_PAWN }).isTrue()
    }

    @Test
    fun promotionExpandsToExactlyFourMovesInRuleEngineLegalMoves() {
        val pos = Position.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val promos = RuleEngine.legalMoves(pos).filter { it.special == MoveSpecial.PROMOTION }
        assertThat(promos).hasSize(4)
        assertThat(promos.map { it.promotion })
            .containsExactly(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)
        assertThat(promos.map { it.uci() }.sorted())
            .containsExactly("a7a8b", "a7a8n", "a7a8q", "a7a8r")
    }

    @Test
    fun promotionByCaptureExpandsToFourCapturingMoves() {
        // Black pawn b2: b2-b1 gives 4 promotions, b2xa1 (white rook) gives 4 more.
        val pos = Position.fromFen("4k3/8/8/8/8/8/1p6/R3K3 b - - 0 1")
        val moves = RuleEngine.legalMoves(pos, Square.parse("b2"))
        assertThat(moves).hasSize(8)
        assertThat(moves.map { it.special }.distinct()).containsExactly(MoveSpecial.PROMOTION)
        assertThat(moves.count { it.isCapture }).isEqualTo(4)
        assertThat(moves.filter { it.isCapture }.map { it.captured }.distinct())
            .containsExactly(Piece.of(Color.WHITE, PieceType.ROOK))
        assertThat(moves.map { it.uci() }.sorted())
            .containsExactly("b2a1b", "b2a1n", "b2a1q", "b2a1r", "b2b1b", "b2b1n", "b2b1q", "b2b1r")
    }

    // ── Knight offsets and board-edge clipping ───────────────────────────────────────

    @Test
    fun knightOffsetsAndEdgeClipping() {
        val centre = Position.fromFen("8/8/8/8/4N3/8/8/8 w - - 0 1")
        assertThat(RuleEngine.legalMoves(centre, Square.parse("e4")).map { Square.algebraic(it.to) }.sorted())
            .containsExactly("c3", "c5", "d2", "d6", "f2", "f6", "g3", "g5")

        // a1: only b3 and c2 are on the board.
        val corner = Position.fromFen("8/8/8/8/8/8/8/N7 w - - 0 1")
        assertThat(RuleEngine.legalMoves(corner, Square.parse("a1")).map { Square.algebraic(it.to) }.sorted())
            .containsExactly("b3", "c2")

        // b1 (bottom edge) and b8 (top edge): three destinations each.
        val bottom = Position.fromFen("8/8/8/8/8/8/8/1N6 w - - 0 1")
        assertThat(RuleEngine.legalMoves(bottom, Square.parse("b1")).map { Square.algebraic(it.to) }.sorted())
            .containsExactly("a3", "c3", "d2")
        val top = Position.fromFen("1N6/8/8/8/8/8/8/8 w - - 0 1")
        assertThat(RuleEngine.legalMoves(top, Square.parse("b8")).map { Square.algebraic(it.to) }.sorted())
            .containsExactly("a6", "c6", "d7")
    }

    // ── Sliding pieces: blocked by an intervening piece ──────────────────────────────

    @Test
    fun bishopRaysSlideUntilTheFirstBlockerWhichIsCapturedOnlyIfEnemy() {
        val open = Position.fromFen("8/8/8/8/4B3/8/8/8 w - - 0 1")
        val openMoves = RuleEngine.legalMoves(open, Square.parse("e4"))
        assertThat(openMoves).hasSize(13)
        assertThat(openMoves.map { Square.algebraic(it.to) }.sorted())
            .containsExactly("a8", "b1", "b7", "c2", "c6", "d3", "d5", "f3", "f5", "g2", "g6", "h1", "h7")

        // Black pawn on b7 blocks e4-d5-c6-b7; a8 lies beyond and is unreachable.
        val blocked = Position.fromFen("8/1p6/8/8/4B3/8/8/8 w - - 0 1")
        val blockedMoves = RuleEngine.legalMoves(blocked, Square.parse("e4"))
        assertThat(blockedMoves).hasSize(12)
        assertThat(blockedMoves.map { Square.algebraic(it.to) }.sorted())
            .containsExactly("b1", "b7", "c2", "c6", "d3", "d5", "f3", "f5", "g2", "g6", "h1", "h7")
        assertThat(blockedMoves.single { it.to == Square.parse("b7") }.captured)
            .isEqualTo(Piece.of(Color.BLACK, PieceType.PAWN))

        // Own pawn on b7: the ray stops before it and no capture is offered (13 - 2 = 11).
        val ownBlocker = Position.fromFen("8/1P6/8/8/4B3/8/8/8 w - - 0 1")
        val ownMoves = RuleEngine.legalMoves(ownBlocker, Square.parse("e4"))
        assertThat(ownMoves).hasSize(11)
        assertThat(ownMoves.map { Square.algebraic(it.to) }.sorted())
            .containsExactly("b1", "c2", "c6", "d3", "d5", "f3", "f5", "g2", "g6", "h1", "h7")
        assertThat(ownMoves.none { it.isCapture }).isTrue()
    }

    @Test
    fun rookRaysStopAtTheFirstBlockerAndAPawnBehindItBecomesUnreachable() {
        val open = Position.fromFen("8/8/8/8/4R3/8/8/8 w - - 0 1")
        val openMoves = RuleEngine.legalMoves(open, Square.parse("e4"))
        assertThat(openMoves).hasSize(14)
        assertThat(openMoves.map { Square.algebraic(it.to) }.sorted())
            .containsExactly("a4", "b4", "c4", "d4", "e1", "e2", "e3", "e5", "e6", "e7", "e8", "f4", "g4", "h4")

        // Black pawn on b4 blocks the west ray: a4 is gone, b4 becomes a capture -> 14 - 1.
        val blocked = Position.fromFen("8/8/8/8/1p2R3/8/8/8 w - - 0 1")
        val blockedMoves = RuleEngine.legalMoves(blocked, Square.parse("e4"))
        assertThat(blockedMoves).hasSize(13)
        assertThat(blockedMoves.map { Square.algebraic(it.to) }.sorted())
            .containsExactly("b4", "c4", "d4", "e1", "e2", "e3", "e5", "e6", "e7", "e8", "f4", "g4", "h4")
        assertThat(blockedMoves.single { it.to == Square.parse("b4") }.captured)
            .isEqualTo(Piece.of(Color.BLACK, PieceType.PAWN))
    }

    @Test
    fun queenCombinesBothRaySetsAndABlockerStopsOnlyItsOwnRay() {
        val open = Position.fromFen("8/8/8/8/4Q3/8/8/8 w - - 0 1")
        val openMoves = RuleEngine.legalMoves(open, Square.parse("e4"))
        // 14 orthogonal + 13 diagonal; no square lies on both ray sets from e4.
        assertThat(openMoves).hasSize(27)
        assertThat(openMoves.map { it.to }.distinct()).hasSize(27)

        // Black pawn on b4 blocks only the west ray: a4 unreachable, b4 a capture -> 26.
        val blocked = Position.fromFen("8/8/8/8/1p2Q3/8/8/8 w - - 0 1")
        val blockedMoves = RuleEngine.legalMoves(blocked, Square.parse("e4"))
        assertThat(blockedMoves).hasSize(26)
        assertThat(blockedMoves.map { Square.algebraic(it.to) }).doesNotContain("a4")
        assertThat(blockedMoves.map { Square.algebraic(it.to) })
            .containsAtLeast("a8", "b7", "d5", "b4", "f3", "h1", "e8", "h4")
    }

    // ── King single steps ────────────────────────────────────────────────────────────

    @Test
    fun kingStepsEightFromTheCentreThreeFromACornerFiveFromTheEdge() {
        val centre = Position.fromFen("8/8/8/8/4K3/8/8/8 w - - 0 1")
        val moves = RuleEngine.legalMoves(centre, Square.parse("e4"))
        assertThat(moves).hasSize(8)
        assertThat(moves.map { Square.algebraic(it.to) }.sorted())
            .containsExactly("d3", "d4", "d5", "e3", "e5", "f3", "f4", "f5")
        assertThat(moves.all { it.special == MoveSpecial.NONE }).isTrue()

        val corner = Position.fromFen("8/8/8/8/8/8/8/K7 w - - 0 1")
        assertThat(RuleEngine.legalMoves(corner, Square.parse("a1")).map { Square.algebraic(it.to) }.sorted())
            .containsExactly("a2", "b1", "b2")

        val edge = Position.fromFen("8/8/8/8/8/8/8/1K6 w - - 0 1")
        assertThat(RuleEngine.legalMoves(edge, Square.parse("b1")).map { Square.algebraic(it.to) }.sorted())
            .containsExactly("a1", "a2", "b2", "c1", "c2")
    }

    // ── No move may capture its own colour ───────────────────────────────────────────

    @Test
    fun noMoveOnTheStartPositionCapturesAnything() {
        val start = Position.initial()
        val moves = RuleEngine.legalMoves(start)
        assertThat(moves).hasSize(20)
        assertThat(moves.filter { it.isCapture }).isEmpty()
        assertThat(moves.none { Piece.belongsTo(start[it.to], Color.WHITE) }).isTrue()
    }

    @Test
    fun queenRookKnightBishopAndKingNeverCaptureTheirOwnColour() {
        // White Qd4, Be4, Rd3, Ke3, Nf3 crowded together; black Kb8, safely off every ray.
        // Every white piece is adjacent to friendly pieces, so any "capture" of its own colour
        // would be a generator bug.
        val pos = Position.fromFen("1k6/8/8/8/3QB3/3RKN2/8/8 w - - 0 1")
        val all = RuleEngine.legalMoves(pos)
        assertThat(all).isNotEmpty()
        assertThat(all.filter { it.isCapture }).isEmpty()
        assertThat(all.none { Piece.belongsTo(pos[it.to], Color.WHITE) }).isTrue()
    }

    private fun play(pos: Position, uci: String): Position =
        RuleEngine.applyMove(pos, RuleEngine.legalMoves(pos).first { it.uci() == uci })
}
