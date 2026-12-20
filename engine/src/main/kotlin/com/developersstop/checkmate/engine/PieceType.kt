package com.developersstop.checkmate.engine

/** Piece kind. [value] is the material weight used for the advantage badge. */
enum class PieceType(val sanLetter: String, val value: Int, val fenChar: Char) {
    PAWN("", 1, 'p'),
    KNIGHT("N", 3, 'n'),
    BISHOP("B", 3, 'b'),
    ROOK("R", 5, 'r'),
    QUEEN("Q", 9, 'q'),
    KING("K", 0, 'k');

    companion object {
        private val BY_INDEX = values()

        fun of(index: Int): PieceType = BY_INDEX[index]

        fun fromFen(c: Char): PieceType = when (c.lowercaseChar()) {
            'p' -> PAWN
            'n' -> KNIGHT
            'b' -> BISHOP
            'r' -> ROOK
            'q' -> QUEEN
            'k' -> KING
            else -> throw IllegalArgumentException("Unknown FEN piece char: $c")
        }
    }
}
