package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * [RuleEngine.applyMove], behaviour by behaviour:
 *  - a quiet move clears the origin, fills the destination and flips [Position.sideToMove]
 *  - a capture is reflected on the board
 *  - the fullmove number increments only after Black's move
 *  - castling moves BOTH king and rook
 *  - promotion replaces the pawn with the chosen [PieceType]
 *  - en passant removes the pawn beside the mover, leaving the destination square occupied
 *
 * FENs are rank-8-first, matching the engine's `index = row * 8 + col` with row 0 = rank 8.
 */
class ApplyMoveTest {

    // ── Quiet move ───────────────────────────────────────────────────────────────────

    @Test
    fun quietMoveClearsTheOriginFillsTheDestinationAndFlipsSideToMove() {
        val start = Position.initial()
        val after = RuleEngine.applyMove(start, uci(start, "e2e4"))

        assertThat(after[Square.parse("e2")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("e4")]).isEqualTo(Piece.of(Color.WHITE, PieceType.PAWN))
        assertThat(after.sideToMove).isEqualTo(Color.BLACK)
        assertThat(start.sideToMove).isEqualTo(Color.WHITE) // the input position is untouched
    }

    @Test
    fun quietMoveLeavesEveryOtherSquareAlone() {
        val start = Position.initial()
        val after = RuleEngine.applyMove(start, uci(start, "g1f3"))
        assertThat(after[Square.parse("a1")]).isEqualTo(Piece.of(Color.WHITE, PieceType.ROOK))
        assertThat(after[Square.parse("a8")]).isEqualTo(Piece.of(Color.BLACK, PieceType.ROOK))
        assertThat(after[Square.parse("g1")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("f3")]).isEqualTo(Piece.of(Color.WHITE, PieceType.KNIGHT))
    }

    // ── Capture ──────────────────────────────────────────────────────────────────────

    @Test
    fun captureReplacesTheCapturedPieceOnTheBoard() {
        val start = Position.fromFen("rnbqkbnr/ppp1pppp/8/3p4/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 1")
        val capture = uci(start, "e4d5")
        assertThat(capture.isCapture).isTrue()
        assertThat(capture.captured).isEqualTo(Piece.of(Color.BLACK, PieceType.PAWN))

        val after = RuleEngine.applyMove(start, capture)
        assertThat(after[Square.parse("d5")]).isEqualTo(Piece.of(Color.WHITE, PieceType.PAWN))
        assertThat(after[Square.parse("e4")]).isEqualTo(Piece.EMPTY)
        assertThat(after.sideToMove).isEqualTo(Color.BLACK)
    }

    @Test
    fun captureOfAMajorPieceIsReflectedOnTheBoard() {
        // Rook a1 takes the rook on a8.
        val start = Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val after = RuleEngine.applyMove(start, uci(start, "a1a8"))

        assertThat(after[Square.parse("a8")]).isEqualTo(Piece.of(Color.WHITE, PieceType.ROOK))
        assertThat(after[Square.parse("a1")]).isEqualTo(Piece.EMPTY)
    }

    // ── Side to move ─────────────────────────────────────────────────────────────────

    @Test
    fun sideToMoveFlipsOnEveryApplyMove() {
        var pos: Position = Position.initial()
        assertThat(pos.sideToMove).isEqualTo(Color.WHITE)
        pos = play(pos, "e2e4")
        assertThat(pos.sideToMove).isEqualTo(Color.BLACK)
        pos = play(pos, "e7e5")
        assertThat(pos.sideToMove).isEqualTo(Color.WHITE)
        pos = play(pos, "g1f3")
        assertThat(pos.sideToMove).isEqualTo(Color.BLACK)
    }

    // ── fullmoveNumber ───────────────────────────────────────────────────────────────

    @Test
    fun fullmoveNumberIncrementsOnlyAfterBlacksMove() {
        var pos: Position = Position.initial()
        assertThat(pos.fullmoveNumber).isEqualTo(1)

        pos = play(pos, "e2e4") // White
        assertThat(pos.fullmoveNumber).isEqualTo(1)

        pos = play(pos, "e7e5") // Black
        assertThat(pos.fullmoveNumber).isEqualTo(2)

        pos = play(pos, "g1f3") // White
        assertThat(pos.fullmoveNumber).isEqualTo(2)

        pos = play(pos, "g8f6") // Black
        assertThat(pos.fullmoveNumber).isEqualTo(3)
    }

    // ── Castling: both pieces move ───────────────────────────────────────────────────

    @Test
    fun whiteKingsideCastlingMovesKingToG1AndRookToF1() {
        val start = Position.fromFen("4k2r/8/8/8/8/8/8/4K2R w K - 0 1")
        val after = RuleEngine.applyMove(start, uci(start, "e1g1"))

        assertThat(after[Square.parse("g1")]).isEqualTo(Piece.of(Color.WHITE, PieceType.KING))
        assertThat(after[Square.parse("f1")]).isEqualTo(Piece.of(Color.WHITE, PieceType.ROOK))
        assertThat(after[Square.parse("e1")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("h1")]).isEqualTo(Piece.EMPTY)
        assertThat(after.sideToMove).isEqualTo(Color.BLACK)
    }

    @Test
    fun whiteQueensideCastlingMovesKingToC1AndRookToD1() {
        val start = Position.fromFen("r3k3/8/8/8/8/8/8/R3K3 w Q - 0 1")
        val after = RuleEngine.applyMove(start, uci(start, "e1c1"))

        assertThat(after[Square.parse("c1")]).isEqualTo(Piece.of(Color.WHITE, PieceType.KING))
        assertThat(after[Square.parse("d1")]).isEqualTo(Piece.of(Color.WHITE, PieceType.ROOK))
        assertThat(after[Square.parse("e1")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("a1")]).isEqualTo(Piece.EMPTY)
    }

    @Test
    fun blackKingsideCastlingMovesKingToG8AndRookToF8() {
        val start = Position.fromFen("4k2r/8/8/8/8/8/8/4K3 b k - 0 1")
        val after = RuleEngine.applyMove(start, uci(start, "e8g8"))

        assertThat(after[Square.parse("g8")]).isEqualTo(Piece.of(Color.BLACK, PieceType.KING))
        assertThat(after[Square.parse("f8")]).isEqualTo(Piece.of(Color.BLACK, PieceType.ROOK))
        assertThat(after[Square.parse("e8")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("h8")]).isEqualTo(Piece.EMPTY)
        assertThat(after.sideToMove).isEqualTo(Color.WHITE)
    }

    @Test
    fun blackQueensideCastlingMovesKingToC8AndRookToD8() {
        val start = Position.fromFen("r3k3/8/8/8/8/8/8/4K3 b q - 0 1")
        val after = RuleEngine.applyMove(start, uci(start, "e8c8"))

        assertThat(after[Square.parse("c8")]).isEqualTo(Piece.of(Color.BLACK, PieceType.KING))
        assertThat(after[Square.parse("d8")]).isEqualTo(Piece.of(Color.BLACK, PieceType.ROOK))
        assertThat(after[Square.parse("e8")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("a8")]).isEqualTo(Piece.EMPTY)
    }

    @Test
    fun castlingRevokesBothRightsOfTheCastlingSide() {
        val start = Position.fromFen("4k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1")
        val after = RuleEngine.applyMove(start, uci(start, "e1g1"))
        assertThat(after.castling.whiteKingside).isFalse()
        assertThat(after.castling.whiteQueenside).isFalse()
        assertThat(after.castling.blackKingside).isTrue()
        assertThat(after.castling.blackQueenside).isTrue()
    }

    // ── Promotion ────────────────────────────────────────────────────────────────────

    @Test
    fun promotionReplacesThePawnWithTheChosenPieceType() {
        for (type in listOf(PieceType.QUEEN, PieceType.ROOK, PieceType.BISHOP, PieceType.KNIGHT)) {
            val start = Position.fromFen("4k3/P7/8/8/8/8/8/4K3 w - - 0 1")
            val move = Move(
                from = Square.parse("a7"),
                to = Square.parse("a8"),
                special = MoveSpecial.PROMOTION,
                piece = Piece.of(Color.WHITE, PieceType.PAWN),
                promotion = type
            )
            val after = RuleEngine.applyMove(start, move)
            assertThat(after[Square.parse("a8")]).isEqualTo(Piece.of(Color.WHITE, type))
            assertThat(after[Square.parse("a7")]).isEqualTo(Piece.EMPTY)
        }
    }

    @Test
    fun promotionByCaptureReplacesAndRemovesTheCapturedPiece() {
        // White pawn a7, black rook b8: a7xb8=N underpromotes to a knight.
        val start = Position.fromFen("1r2k3/P7/8/8/8/8/8/4K3 w - - 0 1")
        val move = uci(start, "a7b8n")
        assertThat(move.special).isEqualTo(MoveSpecial.PROMOTION)

        val after = RuleEngine.applyMove(start, move)
        assertThat(after[Square.parse("b8")]).isEqualTo(Piece.of(Color.WHITE, PieceType.KNIGHT))
        assertThat(after[Square.parse("a7")]).isEqualTo(Piece.EMPTY)
        assertThat(Piece.colorOf(after[Square.parse("b8")])).isEqualTo(Color.WHITE)
    }

    // ── En passant ───────────────────────────────────────────────────────────────────

    @Test
    fun doubleStepPublishesTheEnPassantTargetAndAQuietMoveClearsIt() {
        val afterDouble = play(Position.initial(), "e2e4")
        assertThat(afterDouble.enPassantTarget).isEqualTo(Square.parse("e3"))

        val afterQuiet = play(afterDouble, "a7a6")
        assertThat(afterQuiet.enPassantTarget).isEqualTo(Square.NONE)
    }

    @Test
    fun enPassantRemovesTheCapturedPawnBesideTheMoverAndFillsTheDestination() {
        // 1.e4 a6 2.e5 d5 3.exd6 (en passant)
        var pos = play(Position.initial(), "e2e4")
        pos = play(pos, "a7a6")
        pos = play(pos, "e4e5")
        pos = play(pos, "d7d5")

        val ep = RuleEngine.legalMoves(pos, Square.parse("e5")).single { it.special == MoveSpecial.EN_PASSANT }
        // The captured pawn stands beside the mover (rank 5) on the destination file.
        assertThat(ep.capturedSquare).isEqualTo(Square.parse("d5"))
        assertThat(ep.to).isEqualTo(Square.parse("d6"))

        val after = RuleEngine.applyMove(pos, ep)
        assertThat(after[Square.parse("d5")]).isEqualTo(Piece.EMPTY)                       // captured pawn gone
        assertThat(after[Square.parse("d6")]).isEqualTo(Piece.of(Color.WHITE, PieceType.PAWN)) // destination occupied
        assertThat(after[Square.parse("e5")]).isEqualTo(Piece.EMPTY)                       // mover left
    }

    @Test
    fun blackEnPassantRemovesTheWhitePawnBesideTheMover() {
        // Black pawn b4, white pawn a4 (just double-stepped), ep target a3.
        val start = Position.fromFen("4k3/8/8/8/Pp6/8/8/7K b - a3 0 1")
        val ep = RuleEngine.legalMoves(start, Square.parse("b4")).single { it.special == MoveSpecial.EN_PASSANT }
        assertThat(ep.capturedSquare).isEqualTo(Square.parse("a4"))

        val after = RuleEngine.applyMove(start, ep)
        assertThat(after[Square.parse("a4")]).isEqualTo(Piece.EMPTY)
        assertThat(after[Square.parse("a3")]).isEqualTo(Piece.of(Color.BLACK, PieceType.PAWN))
        assertThat(after[Square.parse("b4")]).isEqualTo(Piece.EMPTY)
    }

    // ── Halfmove clock inside applyMove ──────────────────────────────────────────────

    @Test
    fun halfmoveClockIncrementsOnQuietMovesAndResetsOnPawnMovesAndCaptures() {
        // Note: this FEN has no pawns, so every a-file move below is a ROOK move until the pawn
        // test at the end. A separate test covers the pawn-move reset.
        var pos = play(Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "e1e2")
        assertThat(pos.halfmoveClock).isEqualTo(1)
        pos = play(pos, "a8a7")
        assertThat(pos.halfmoveClock).isEqualTo(2)
        pos = play(pos, "e2e1") // king move back
        assertThat(pos.halfmoveClock).isEqualTo(3)
        pos = play(pos, "a7a6") // rook move, still quiet
        assertThat(pos.halfmoveClock).isEqualTo(4)
        pos = play(pos, "a1a6") // capture the black rook on a6
        assertThat(pos.halfmoveClock).isEqualTo(0)
    }

    @Test
    fun halfmoveClockResetsToZeroOnAPawnMove() {
        // White pawn a2 exists in this FEN, so a2a3 is a genuine pawn move.
        var pos = play(Position.fromFen("r3k2r/8/8/8/8/8/P7/R3K2R w KQkq - 3 20"), "e1e2")
        assertThat(pos.halfmoveClock).isEqualTo(4)
        pos = play(pos, "a8a7")
        assertThat(pos.halfmoveClock).isEqualTo(5)
        pos = play(pos, "a2a3") // pawn move resets
        assertThat(pos.halfmoveClock).isEqualTo(0)
    }

    // ── Rook captured on its home corner revokes that right ──────────────────────────

    @Test
    fun capturingTheBlackRookOnH8RevokesOnlyBlackKingside() {
        val after = play(Position.fromFen("r3k2r/8/8/8/8/8/8/R3K2R w KQkq - 0 1"), "h1h8")
        assertThat(after.castling.blackKingside).isFalse()
        assertThat(after.castling.blackQueenside).isTrue()
    }

    private fun play(pos: Position, uci: String): Position =
        RuleEngine.applyMove(pos, RuleEngine.legalMoves(pos).first { it.uci() == uci })

    private fun uci(pos: Position, uci: String): Move =
        RuleEngine.legalMoves(pos).first { it.uci() == uci }
}
