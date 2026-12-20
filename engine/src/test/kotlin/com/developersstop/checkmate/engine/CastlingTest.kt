package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Castling: generation, the four refusal conditions, rights bookkeeping, and the rook hop.
 *
 * Squares the king must be safe on, per FIDE: kingside e1-f1-g1 (so f1 and g1); queenside
 * e1-d1-c1 (so d1 and c1). b1 is crossed only by the ROOK, so an attack on b1 must not block
 * queenside castling — [castlingIsOfferedEvenThoughTheRooksPathSquareB1IsAttacked] asserts that.
 * FEN fields are rank-8-first, so `8/8/8/8/8/8/8/4K2R` is White Ke1, Rh1.
 */
class CastlingTest {

    // ── Rights present at the start ──────────────────────────────────────────────────

    @Test
    fun allFourCastlingRightsArePresentAtStart() {
        val pos = Position.initial()
        assertThat(pos.castling).isEqualTo(CastlingRights.ALL)
        assertThat(pos.castling.whiteKingside).isTrue()
        assertThat(pos.castling.whiteQueenside).isTrue()
        assertThat(pos.castling.blackKingside).isTrue()
        assertThat(pos.castling.blackQueenside).isTrue()
    }

    @Test
    fun startPositionOffersNoCastleBecauseItsOwnPiecesBlockBothPaths() {
        val castles = RuleEngine.legalMoves(Position.initial())
            .filter { it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE }
        assertThat(castles).isEmpty()
    }

    @Test
    fun clearBackRankOffersBothWhiteCastles() {
        // White Ra1, Ke1, Rh1; black Ke8, Rh8. All of b1,c1,d1,f1,g1 empty and unattacked.
        val pos = Position.fromFen("4k2r/8/8/8/8/8/8/R3K2R w KQ - 0 1")
        val castles = RuleEngine.legalMoves(pos)
            .filter { it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE }
        assertThat(castles.map { it.uci() }.sorted()).containsExactly("e1c1", "e1g1")
    }

    // ── Blocked by pieces in between ─────────────────────────────────────────────────

    @Test
    fun kingsideIsNotOfferedWhenF1IsOccupied() {
        // rank 1 "4KN1R" = Ke1, Nf1, Rh1: the knight sits on the square the king must cross.
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4KN1R w K - 0 1")
        assertThat(RuleEngine.legalMoves(pos).filter { it.special == MoveSpecial.CASTLE_KINGSIDE }).isEmpty()
    }

    @Test
    fun queensideIsNotOfferedWhenC1IsOccupied() {
        // rank 1 "R1B1K3" = Ra1, Bc1, Ke1.
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/R1B1K3 w Q - 0 1")
        assertThat(RuleEngine.legalMoves(pos).filter { it.special == MoveSpecial.CASTLE_QUEENSIDE }).isEmpty()
    }

    @Test
    fun queensideIsNotOfferedWhenD1IsOccupied() {
        // rank 1 "R2BK3" = Ra1, Bd1, Ke1 — d1 (a square the king must cross) is blocked.
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/R2BK3 w Q - 0 1")
        assertThat(RuleEngine.legalMoves(pos).filter { it.special == MoveSpecial.CASTLE_QUEENSIDE }).isEmpty()
    }

    // ── Not offered while the king is in check ───────────────────────────────────────

    @Test
    fun castlingIsNotOfferedWhileTheKingIsInCheck() {
        // Bb4 checks Ke1 along b4-c3-d2-e1, all empty.
        val white = Position.fromFen("r3k2r/8/8/8/1b6/8/8/4K2R w KQkq - 0 1")
        assertThat(RuleEngine.isInCheck(white, Color.WHITE)).isTrue()
        val whiteCastles = RuleEngine.legalMoves(white)
            .filter { it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE }
        assertThat(whiteCastles).isEmpty()

        // Bb5 (a WHITE bishop) checks Ke8 along b5-c6-d7-e8, all empty.
        val black = Position.fromFen("r3k2r/8/8/1B6/8/8/8/4K2R b KQkq - 0 1")
        assertThat(RuleEngine.isInCheck(black, Color.BLACK)).isTrue()
        val blackCastles = RuleEngine.legalMoves(black)
            .filter { it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE }
        assertThat(blackCastles).isEmpty()
    }

    // ── Not offered when a crossed square is attacked ────────────────────────────────

    @Test
    fun kingsideIsNotOfferedWhenF1IsAttacked() {
        // Rf8 with an open f-file attacks f1. e1 itself is not attacked, so this is not a check.
        val pos = Position.fromFen("5r2/8/8/8/8/8/8/4K2R w K - 0 1")
        assertThat(RuleEngine.isInCheck(pos, Color.WHITE)).isFalse()
        assertThat(AttackMap.isAttacked(pos.board, Square.parse("f1"), Color.BLACK)).isTrue()
        assertThat(RuleEngine.legalMoves(pos).filter { it.uci() == "e1g1" }).isEmpty()
    }

    @Test
    fun kingsideIsNotOfferedWhenG1IsAttacked() {
        // Nh3 attacks g1 (h3 -> g1) and does not touch e1, so this is not a check.
        val pos = Position.fromFen("4k3/8/8/8/8/7n/8/4K2R w K - 0 1")
        assertThat(RuleEngine.isInCheck(pos, Color.WHITE)).isFalse()
        assertThat(AttackMap.isAttacked(pos.board, Square.parse("g1"), Color.BLACK)).isTrue()
        assertThat(RuleEngine.legalMoves(pos).filter { it.uci() == "e1g1" }).isEmpty()
    }

    @Test
    fun queensideIsNotOfferedWhenD1IsAttacked() {
        // Rd8 with an open d-file attacks d1; e1 is not attacked.
        val pos = Position.fromFen("3r4/8/8/8/8/8/8/R3K3 w Q - 0 1")
        assertThat(RuleEngine.isInCheck(pos, Color.WHITE)).isFalse()
        assertThat(AttackMap.isAttacked(pos.board, Square.parse("d1"), Color.BLACK)).isTrue()
        assertThat(RuleEngine.legalMoves(pos).filter { it.uci() == "e1c1" }).isEmpty()
    }

    @Test
    fun queensideIsNotOfferedWhenTheLandingSquareC1IsAttacked() {
        // Nb3 attacks c1 (b3->c1) and a1, but not e1 or d1.
        val pos = Position.fromFen("4k3/8/8/8/8/1n6/8/R3K3 w Q - 0 1")
        assertThat(AttackMap.isAttacked(pos.board, Square.parse("c1"), Color.BLACK)).isTrue()
        assertThat(AttackMap.isAttacked(pos.board, Square.parse("d1"), Color.BLACK)).isFalse()
        assertThat(RuleEngine.legalMoves(pos).filter { it.uci() == "e1c1" }).isEmpty()
    }

    /**
     * b1 is crossed only by the rook in queenside castling, so an attack on b1 alone must NOT
     * block the castle. Na3 attacks b1 (a3->b1) and c2/c4/b5, never c1, d1 or e1.
     */
    @Test
    fun castlingIsOfferedEvenThoughTheRooksPathSquareB1IsAttacked() {
        val pos = Position.fromFen("4k3/8/8/8/8/n7/8/R3K3 w Q - 0 1")
        assertThat(AttackMap.isAttacked(pos.board, Square.parse("b1"), Color.BLACK)).isTrue()
        assertThat(RuleEngine.legalMoves(pos).map { it.uci() }).contains("e1c1")
    }

    // ── Not offered when the rook is absent ──────────────────────────────────────────

    @Test
    fun castlingIsNotOfferedWhenTheCornerRookIsAbsentOrWrong() {
        // No rook at all, but the FEN still claims both rights.
        val noRook = RuleEngine.legalMoves(Position.fromFen("4k3/8/8/8/8/8/8/4K3 w KQ - 0 1"))
            .filter { it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE }
        assertThat(noRook).isEmpty()

        // A bishop on h1 is not a rook: the kingside right cannot be exercised.
        val bishopOnH1 = RuleEngine.legalMoves(Position.fromFen("4k3/8/8/8/8/8/8/4K1BR w K - 0 1"))
            .filter { it.special == MoveSpecial.CASTLE_KINGSIDE || it.special == MoveSpecial.CASTLE_QUEENSIDE }
        assertThat(bishopOnH1).isEmpty()
    }

    // ── Rights revoked by the king, by a rook, and by a corner capture ───────────────

    @Test
    fun castlingRevokesBothRightsForTheCastlingSide() {
        val pos = play(Position.fromFen("4k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "e1g1")
        assertThat(pos.castling.whiteKingside).isFalse()
        assertThat(pos.castling.whiteQueenside).isFalse()
        // Black's rights are untouched by White's king move.
        assertThat(pos.castling.blackKingside).isTrue()
        assertThat(pos.castling.blackQueenside).isTrue()
    }

    @Test
    fun aPlainKingMoveRevokesBothOfThatSidesRights() {
        val pos = play(Position.fromFen("4k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "e1e2")
        assertThat(pos.castling.whiteKingside).isFalse()
        assertThat(pos.castling.whiteQueenside).isFalse()
        assertThat(pos.castling.blackKingside).isTrue()
    }

    @Test
    fun movingOneRookRevokesOnlyThatWingsRight() {
        // h1 -> h3: path h2 empty.
        val kingside = play(Position.fromFen("4k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "h1h3")
        assertThat(kingside.castling.whiteKingside).isFalse()
        assertThat(kingside.castling.whiteQueenside).isTrue()

        // a1 -> a3: path a2 empty.
        val queenside = play(Position.fromFen("4k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "a1a3")
        assertThat(queenside.castling.whiteQueenside).isFalse()
        assertThat(queenside.castling.whiteKingside).isTrue()
    }

    @Test
    fun capturingTheBlackQueensideRookOnA8RevokesBlackQueensideOnly() {
        // Ra1xa8: a2..a7 are empty, a8 holds the black rook.
        val pos = play(Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "a1a8")
        assertThat(pos.castling.blackQueenside).isFalse()
        assertThat(pos.castling.blackKingside).isTrue()
        // The moving rook also forfeits White's own queenside right (it left a1).
        assertThat(pos.castling.whiteQueenside).isFalse()
        assertThat(pos.castling.whiteKingside).isTrue()
    }

    @Test
    fun capturingTheBlackKingsideRookOnH8RevokesBlackKingsideOnly() {
        val pos = play(Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "h1h8")
        assertThat(pos.castling.blackKingside).isFalse()
        assertThat(pos.castling.blackQueenside).isTrue()
        assertThat(pos.castling.whiteKingside).isFalse()
        assertThat(pos.castling.whiteQueenside).isTrue()
    }

    @Test
    fun capturingTheWhiteQueensideRookOnA1RevokesWhiteQueensideOnly() {
        val pos = play(Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R b KQkq - 0 1"), "a8a1")
        assertThat(pos.castling.whiteQueenside).isFalse()
        assertThat(pos.castling.whiteKingside).isTrue()
        assertThat(pos.castling.blackQueenside).isFalse()
        assertThat(pos.castling.blackKingside).isTrue()
    }

    // ── The rook lands on the right square after applyMove ───────────────────────────

    @Test
    fun castlingByApplyMoveLandsBothKingAndRookOnTheSquaresMoveGeneratorNames() {
        val cases = listOf(
            "4k2r/8/8/8/8/8/8/4K2R w K - 0 1" to "e1g1",
            "r3k3/8/8/8/8/8/8/R3K3 w Q - 0 1" to "e1c1",
            "4k2r/8/8/8/8/8/8/4K3 b k - 0 1" to "e8g8",
            "r3k3/8/8/8/8/8/8/4K3 b q - 0 1" to "e8c8"
        )
        for ((fen, castleUci) in cases) {
            val start = Position.fromFen(fen)
            val castle = RuleEngine.legalMoves(start).single { it.uci() == castleUci }
            val (rookFrom, rookTo) = MoveGenerator.castlingRookSquares(castle)!!

            val after = RuleEngine.applyMove(start, castle)
            // The king sits on the move's destination, the rook on the paired square.
            assertThat(after[castle.to]).isEqualTo(castle.piece)
            assertThat(after[rookTo]).isEqualTo(Piece.of(Piece.colorOf(castle.piece), PieceType.ROOK))
            assertThat(after[castle.from]).isEqualTo(Piece.EMPTY)
            assertThat(after[rookFrom]).isEqualTo(Piece.EMPTY)
            // And castlingRookSquares agrees with the FIDE corners for this colour.
            val homeRow = if (Piece.colorOf(castle.piece) == Color.WHITE) 7 else 0
            val wing = if (castle.special == MoveSpecial.CASTLE_KINGSIDE) 7 else 0
            assertThat(rookFrom).isEqualTo(Square.index(homeRow, wing))
            assertThat(rookTo).isEqualTo(Square.index(homeRow, if (wing == 7) 5 else 3))
        }
    }

    private fun play(pos: Position, uci: String): Position =
        RuleEngine.applyMove(pos, RuleEngine.legalMoves(pos).first { it.uci() == uci })
}
