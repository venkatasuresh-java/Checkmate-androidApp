package com.developersstop.checkmate.engine

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

/**
 * `fromFen -> toFen -> fromFen` gives an equal [Position].
 *
 * [Position.equals] and [Position.hashCode] are hand-written because a `data class` would compare
 * the [Position.board] `IntArray` by identity. These round trips are the test that the hand-written
 * equality really compares board contents plus all five state fields; the reverse direction (FEN
 * text stability) catches a `toFen` that drops the en-passant square, mis-orders castling letters
 * or forgets a rank.
 */
class FenRoundTripTest {

    private val allTestPositions = listOf(
        "START" to FenGenerator.TestPositions.START,
        "KIWIPETE" to FenGenerator.TestPositions.KIWIPETE,
        "POSITION_3" to FenGenerator.TestPositions.POSITION_3,
        "POSITION_4" to FenGenerator.TestPositions.POSITION_4,
        "POSITION_5" to FenGenerator.TestPositions.POSITION_5,
        "POSITION_6" to FenGenerator.TestPositions.POSITION_6
    )

    @Test
    fun startPositionRoundTripsToAnEqualPosition() {
        val original = Position.initial()
        assertThat(Position.fromFen(FenGenerator.toFen(original))).isEqualTo(original)
    }

    @Test
    fun everyTestPositionRoundTripsToAnEqualPosition() {
        for ((name, fen) in allTestPositions) {
            val original = Position.fromFen(fen)
            assertWithMessage("$name reparse")
                .that(Position.fromFen(FenGenerator.toFen(original)))
                .isEqualTo(original)
        }
    }

    @Test
    fun toFenIsTextStableOnASecondRoundTrip() {
        for ((name, fen) in allTestPositions) {
            val once = FenGenerator.toFen(Position.fromFen(fen))
            assertWithMessage("$name fen text")
                .that(FenGenerator.toFen(Position.fromFen(once)))
                .isEqualTo(once)
        }
    }

    /** The canonical opening FEN must be exactly what the engine writes for [Position.initial]. */
    @Test
    fun initialPositionWritesTheStandardStartFen() {
        assertThat(FenGenerator.toFen(Position.initial())).isEqualTo(Board.START_FEN)
        assertThat(Board.START_FEN)
            .isEqualTo("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1")
    }

    @Test
    fun fromFenOfStartFenEqualsInitialPositionIncludingHashCode() {
        val fromFen = Position.fromFen(Board.START_FEN)
        assertThat(fromFen).isEqualTo(Position.initial())
        assertThat(fromFen.hashCode()).isEqualTo(Position.initial().hashCode())
    }

    /** [Position.equals] is hand-written precisely because IntArray compares by identity. */
    @Test
    fun equalPositionsAreEqualDespiteSeparateBoardArrays() {
        val a = Position.initial()
        val b = Position.initial()
        assertThat(a).isNotSameInstanceAs(b)
        assertThat(a.board).isNotSameInstanceAs(b.board)
        assertThat(a).isEqualTo(b)
    }

    @Test
    fun mutatingOneBoardDoesNotLeakIntoAnotherPosition() {
        val a = Position.initial()
        val mutated = Position(a.boardCopy().also { it[Square.A1] = Piece.EMPTY })
        assertThat(mutated).isNotEqualTo(a)
        assertThat(a[Square.A1]).isEqualTo(Piece.of(Color.WHITE, PieceType.ROOK))
    }

    @Test
    fun positionsDifferingInEachStateFieldAreNotEqual() {
        val start = Position.initial()
        assertThat(start.copy(sideToMove = Color.BLACK)).isNotEqualTo(start)
        assertThat(start.copy(castling = CastlingRights.NONE)).isNotEqualTo(start)
        assertThat(start.copy(enPassantTarget = Square.parse("e3"))).isNotEqualTo(start)
        assertThat(start.copy(halfmoveClock = 7)).isNotEqualTo(start)
        assertThat(start.copy(fullmoveNumber = 12)).isNotEqualTo(start)
        assertThat(
            start.copy(
                board = start.boardCopy()
                    .also { it[Square.parse("e4")] = Piece.of(Color.WHITE, PieceType.PAWN) }
            )
        ).isNotEqualTo(start)
    }

    /** A different arrangement must not compare equal even with identical state fields. */
    @Test
    fun rooksShiftedOneFileAreNeitherEqualNorSameHashCode() {
        val a = Position.fromFen("r4k1r/8/8/8/8/8/8/R3K3 w - - 0 1")
        val b = Position.fromFen("1r4k1/8/8/8/8/8/8/1R2K3 w - - 0 1")
        assertThat(a).isNotEqualTo(b)
        assertThat(a.hashCode()).isNotEqualTo(b.hashCode())
    }

    // ── Field-by-field decoding ──────────────────────────────────────────────────

    @Test
    fun parsesSideToMoveCastlingEnPassantAndBothClocks() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4K3 b Qq e6 17 42")
        assertThat(pos.sideToMove).isEqualTo(Color.BLACK)
        assertThat(pos.castling)
            .isEqualTo(
                CastlingRights(
                    whiteKingside = false,
                    whiteQueenside = true,
                    blackKingside = false,
                    blackQueenside = true
                )
            )
        assertThat(pos.enPassantTarget).isEqualTo(Square.parse("e6"))
        assertThat(pos.halfmoveClock).isEqualTo(17)
        assertThat(pos.fullmoveNumber).isEqualTo(42)
        assertThat(pos.toFen()).isEqualTo("4k3/8/8/8/8/8/8/4K3 b Qq e6 17 42")
    }

    /** Fields 3-6 may be omitted; they default to no rights, no ep target, 0 and 1. */
    @Test
    fun shortFensGetSensibleDefaults() {
        val pos = Position.fromFen("8/8/8/4k3/8/4K3/8/8")
        assertThat(pos.sideToMove).isEqualTo(Color.WHITE)
        assertThat(pos.castling).isEqualTo(CastlingRights.NONE)
        assertThat(pos.enPassantTarget).isEqualTo(Square.NONE)
        assertThat(pos.halfmoveClock).isEqualTo(0)
        assertThat(pos.fullmoveNumber).isEqualTo(1)

        assertThat(Position.fromFen("4k3/8/8/8/8/8/8/4K3 b").sideToMove).isEqualTo(Color.BLACK)
        // The side field only reads as Black for an exact 'b'.
        assertThat(Position.fromFen("4k3/8/8/8/8/8/8/4K3 w").sideToMove).isEqualTo(Color.WHITE)
    }

    @Test
    fun placementMapsRankEightToRowZeroWithNoReversal() {
        val pos = Position.fromFen(Board.START_FEN)
        assertThat(pos[Square.A8]).isEqualTo(Piece.of(Color.BLACK, PieceType.ROOK))
        assertThat(pos[Square.index(1, 0)]).isEqualTo(Piece.of(Color.BLACK, PieceType.PAWN))
        assertThat(pos[Square.index(2, 4)]).isEqualTo(Piece.EMPTY)
        assertThat(pos[Square.index(6, 4)]).isEqualTo(Piece.of(Color.WHITE, PieceType.PAWN))
        assertThat(pos[Square.index(7, 4)]).isEqualTo(Piece.of(Color.WHITE, PieceType.KING))
        assertThat(pos[Square.H1]).isEqualTo(Piece.of(Color.WHITE, PieceType.ROOK))
    }

    @Test
    fun enPassantSquareSurvivesTheRoundTrip() {
        // 1.e4 publishes e3 as the ep target; keep it and re-serialize.
        val origin = Square.parse("e2")
        val doubleStep = RuleEngine.legalMoves(Position.initial(), origin)
            .single { it.special == MoveSpecial.DOUBLE_PAWN }
        val after = RuleEngine.applyMove(Position.initial(), doubleStep)

        assertThat(after.enPassantTarget).isEqualTo(Square.parse("e3"))
        assertThat(after.toFen()).isEqualTo("rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1")
        assertThat(Position.fromFen(after.toFen())).isEqualTo(after)
    }

    @Test
    fun emptyCastlingFieldIsWrittenAsDashAndReadBackAsNoRights() {
        val pos = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w - - 0 1")
        assertThat(pos.castling.toFen()).isEqualTo("-")
        assertThat(pos.toFen()).isEqualTo("4k3/8/8/8/8/8/8/4K3 w - - 0 1")
        assertThat(CastlingRights.fromFen("-")).isEqualTo(CastlingRights.NONE)
    }

    @Test
    fun castlingRightsFenLettersRoundTripInCanonicalOrder() {
        for (field in listOf("K", "Q", "k", "q", "Kq", "Qk", "KQkq")) {
            val pos = Position.fromFen("4k3/8/8/8/8/8/8/4K3 w $field - 0 1")
            assertWithMessage("castling $field").that(pos.castling.toFen()).isEqualTo(field)
        }
    }

    @Test
    fun malformedFensAreRejected() {
        // Only seven ranks.
        expectRejected("4k3/8/8/8/8/8/8")
        // A rank that overflows eight files.
        expectRejected("9/8/8/8/8/8/8/8")
        // A character FEN does not define, smuggled into the halfmove field.
        expectRejected("4k3/8/8/8/8/8/8/4K3 w - - x 1")
    }

    private fun expectRejected(fen: String) {
        try {
            Position.fromFen(fen)
        } catch (expected: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException for FEN \"$fen\"")
    }
}
