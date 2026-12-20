package com.developersstop.checkmate.engine

/**
 * Board slots are stored as compact [IntArray] codes so move generation stays allocation-free.
 *
 * Encoding (bit 3 selects colour, low bits select type):
 * ```
 *   0            = EMPTY
 *   1..7         = white PAWN..KING
 *   9..15        = black PAWN..KING
 * ```
 * This mirrors the reference HTML's `"wP"` / `"bN"` strings 1:1 — see [Piece.toString].
 */
object Piece {
    const val EMPTY = 0

    private const val BLACK_BIT = 8

    fun of(color: Color, type: PieceType): Int =
        (if (color == Color.BLACK) BLACK_BIT else 0) + type.ordinal + 1

    fun isEmpty(code: Int): Boolean = code == EMPTY

    fun colorOf(code: Int): Color =
        if (code and BLACK_BIT != 0) Color.BLACK else Color.WHITE

    fun typeOf(code: Int): PieceType = PieceType.of((code - 1) and 7)

    fun isWhite(code: Int): Boolean = code != EMPTY && code < 8

    fun isBlack(code: Int): Boolean = code != EMPTY && code >= 9

    /** True when [code] belongs to [color]. False for EMPTY. */
    fun belongsTo(code: Int, color: Color): Boolean =
        code != EMPTY && colorOf(code) == color

    /** The reference's `PIECE_UNICODE` table. */
    fun glyph(code: Int): String = when (code) {
        EMPTY -> ""
        else -> when (typeOf(code)) {
            PieceType.PAWN -> if (isWhite(code)) "♙" else "♟"
            PieceType.KNIGHT -> if (isWhite(code)) "♘" else "♞"
            PieceType.BISHOP -> if (isWhite(code)) "♗" else "♝"
            PieceType.ROOK -> if (isWhite(code)) "♖" else "♜"
            PieceType.QUEEN -> if (isWhite(code)) "♕" else "♛"
            PieceType.KING -> if (isWhite(code)) "♔" else "♚"
        }
    }

    /** Debug/legacy form matching the HTML representation, e.g. `"wP"`, `"bK"`. */
    fun toCodeString(code: Int): String = when (code) {
        EMPTY -> ""
        else -> "${colorOf(code).fenChar}${typeOf(code).fenChar.uppercaseChar()}"
    }

    fun fromCodeString(s: String): Int {
        require(s.length == 2) { "Expected 2 chars like 'wP', got '$s'" }
        return of(Color.fromPrefix(s[0]), PieceType.fromFen(s[1]))
    }

    /** FEN char: uppercase for white, lowercase for black. */
    fun toFenChar(code: Int): String =
        if (code == EMPTY) "" else {
            val c = typeOf(code).fenChar
            if (isWhite(code)) c.uppercaseChar().toString() else c.toString()
        }
}
