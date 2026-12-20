package com.developersstop.checkmate.engine

/**
 * The kind of move, used by [RuleEngine.applyMove] to perform its extra work (captured-pawn
 * removal, the castling rook hop, promotion replacement) and by the UI to pick icons.
 *
 * Names map 1:1 onto the reference's `special` field values (`'doublePawn'`, `'enPassant'`,
 * `'castleK'`, `'castleQ'`, `'promotion'`).
 */
enum class MoveSpecial {
    NONE,
    DOUBLE_PAWN,
    EN_PASSANT,
    CASTLE_KINGSIDE,
    CASTLE_QUEENSIDE,
    PROMOTION;

    /** Reference HTML string form, kept for debugging and any future import/export. */
    fun referenceName(): String = when (this) {
        NONE -> "null"
        DOUBLE_PAWN -> "doublePawn"
        EN_PASSANT -> "enPassant"
        CASTLE_KINGSIDE -> "castleK"
        CASTLE_QUEENSIDE -> "castleQ"
        PROMOTION -> "promotion"
    }
}

/**
 * A chess move. Immutable so Compose can diff move lists cheaply.
 *
 * The generator records [piece] and [captured] at generation time, which lets the UI
 * decide sound/haptics and captured-piece rows without re-reading the board.
 *
 * [promotion] only matters when [special] is [MoveSpecial.PROMOTION]; it defaults to
 * [Promotion.DEFAULT] (queen) to reproduce the reference's auto-queen behaviour when the
 * player is shown no picker.
 */
data class Move(
    val from: Int,
    val to: Int,
    val special: MoveSpecial = MoveSpecial.NONE,
    val piece: Int = Piece.EMPTY,
    val captured: Int = Piece.EMPTY,
    val promotion: PieceType = Promotion.DEFAULT
) {
    /** Any move that removes an enemy piece, including en passant. */
    val isCapture: Boolean get() = captured != Piece.EMPTY

    /**
     * Square holding the piece actually removed from the board.
     * Identical to [to] for ordinary captures; for en passant it is the captured pawn's
     * own square, which sits on the mover's rank and the destination file.
     */
    val capturedSquare: Int
        get() = if (special == MoveSpecial.EN_PASSANT) {
            Square.index(Square.rowOf(from), Square.colOf(to))
        } else to

    /**
     * En-passant target square created by this move, i.e. the square skipped by a
     * double pawn push. [Square.NONE] for every other move.
     */
    val createdEpTarget: Int
        get() = if (special == MoveSpecial.DOUBLE_PAWN) {
            Square.index((Square.rowOf(from) + Square.rowOf(to)) / 2, Square.colOf(from))
        } else Square.NONE

    /** Confirmation-bar label, matching the reference's `Move e2 → e4?`. */
    fun prettyLong(): String = "${Square.algebraic(from)} → ${Square.algebraic(to)}"

    /** Minimal UCIno move string, e.g. `e2e4`, `e7e8q`. */
    fun uci(): String = Square.algebraic(from) + Square.algebraic(to) +
        if (special == MoveSpecial.PROMOTION) promotion.fenChar.toString() else ""

    companion object {
        /** White king start / rook corners and their black mirrors. */
        const val WHITE_KING_FROM = 60
        const val WHITE_KINGSIDE_KING_TO = 62
        const val WHITE_KINGSIDE_ROOK_FROM = 63
        const val WHITE_KINGSIDE_ROOK_TO = 61
        const val WHITE_QUEENSIDE_KING_TO = 58
        const val WHITE_QUEENSIDE_ROOK_FROM = 56
        const val WHITE_QUEENSIDE_ROOK_TO = 59

        const val BLACK_KING_FROM = 4
        const val BLACK_KINGSIDE_KING_TO = 6
        const val BLACK_KINGSIDE_ROOK_FROM = 7
        const val BLACK_KINGSIDE_ROOK_TO = 5
        const val BLACK_QUEENSIDE_KING_TO = 2
        const val BLACK_QUEENSIDE_ROOK_FROM = 0
        const val BLACK_QUEENSIDE_ROOK_TO = 3
    }
}

/** The four promotion destinations offered by the reference's picker, in its display order. */
val PROMOTION_CHOICES = listOf(
    PieceType.QUEEN,
    PieceType.ROOK,
    PieceType.BISHOP,
    PieceType.KNIGHT
)
