package com.developersstop.checkmate.engine

/**
 * FEN (Forsyth-Edwards Notation) encode/decode.
 *
 * Kept in the engine so unit tests can load published positions (Kiwipete and friends) and
 * assert our move counts against known-good values. The reference had no FEN support at all;
 * this is the internal half of that decision — there is deliberately no FEN UI.
 *
 * Field layout: `placement activeColor castling epTarget halfmove fullmove`
 *
 * Row 0 of our board is rank 8, which is exactly the order FEN lists, so the placement field
 * maps straight onto `Square.index(row, col)` with no reversal.
 */
object FenGenerator {

    /** Six-field FEN for [pos]. */
    fun toFen(pos: Position): String {
        val sb = StringBuilder(80)
        for (row in 0..7) {
            var empty = 0
            for (col in 0..7) {
                val p = pos.board[Square.index(row, col)]
                if (p == Piece.EMPTY) {
                    empty++
                } else {
                    if (empty > 0) {
                        sb.append(empty)
                        empty = 0
                    }
                    val ch = Piece.typeOf(p).fenChar
                    sb.append(if (Piece.isWhite(p)) ch.uppercaseChar() else ch)
                }
            }
            if (empty > 0) sb.append(empty)
            if (row < 7) sb.append('/')
        }
        sb.append(' ').append(pos.sideToMove.fenChar)
        sb.append(' ').append(pos.castling.toFen())
        sb.append(' ')
        sb.append(if (pos.enPassantTarget == Square.NONE) "-" else Square.algebraic(pos.enPassantTarget))
        sb.append(' ').append(pos.halfmoveClock)
        sb.append(' ').append(pos.fullmoveNumber)
        return sb.toString()
    }

    /**
     * Parse a FEN string. Fields 4-6 may be omitted and default to `-`, `0`, `1`, which makes
     * short test FENs like `8/8/8/4k3/8/4K3/8/8 w - -` usable.
     *
     * @throws IllegalArgumentException when the placement field or a required field is malformed.
     */
    fun fromFen(fen: String): Position {
        val fields = fen.trim().split(Regex("\\s+"))
        require(fields.isNotEmpty()) { "Empty FEN" }

        val board = IntArray(Square.COUNT) { Piece.EMPTY }
        var row = 0
        var col = 0
        for (ch in fields[0]) {
            when {
                ch == '/' -> {
                    require(col == 8 || col == 0) { "FEN rank ended at column $col: $fen" }
                    row++
                    col = 0
                }
                ch.isDigit() -> col += ch.digitToInt()
                ch == 'k' || ch == 'q' || ch == 'r' || ch == 'b' || ch == 'n' || ch == 'p' -> {
                    require(row < 8 && col < 8) { "FEN placement overflow at rank $row: $fen" }
                    board[Square.index(row, col)] = Piece.of(Color.BLACK, PieceType.fromFen(ch))
                    col++
                }
                ch == 'K' || ch == 'Q' || ch == 'R' || ch == 'B' || ch == 'N' || ch == 'P' -> {
                    require(row < 8 && col < 8) { "FEN placement overflow at rank $row: $fen" }
                    board[Square.index(row, col)] = Piece.of(Color.WHITE, PieceType.fromFen(ch))
                    col++
                }
                else -> throw IllegalArgumentException("Unexpected FEN char '$ch' in $fen")
            }
        }
        require(row == 7 && col == 8) { "FEN placement must cover 8 ranks (ended at rank $row, file $col): $fen" }

        val side = if (fields.size > 1 && fields[1] == "b") Color.BLACK else Color.WHITE
        val castling = if (fields.size > 2) CastlingRights.fromFen(fields[2]) else CastlingRights.NONE
        val ep = if (fields.size > 3 && fields[3] != "-") {
            val parsed = Square.parse(fields[3])
            require(parsed != Square.NONE) { "Bad en-passant square '${fields[3]}' in $fen" }
            parsed
        } else Square.NONE
        val halfmove = if (fields.size > 4) parseIntField(fields[4], "halfmove", fen) else 0
        val fullmove = if (fields.size > 5) parseIntField(fields[5], "fullmove", fen) else 1

        return Position(board, side, castling, ep, halfmove, fullmove)
    }

    /** A clock field must be a non-negative integer; silently defaulting hides malformed FENs. */
    private fun parseIntField(raw: String, name: String, fen: String): Int {
        val value = raw.toIntOrNull()
        require(value != null && value >= 0) { "Bad $name field '$raw' in $fen" }
        return value
    }

    /** Positions used by the test suite. */
    object TestPositions {
        const val START = Board.START_FEN

        /** Castling / en-passant / pin torture test. Depth 1 = 48, depth 2 = 2039 nodes. */
        const val KIWIPETE = "r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1"

        /** Pins and en passant. Depth 1 = 14, depth 2 = 191, depth 3 = 2812, depth 4 = 43238. */
        const val POSITION_3 = "8/2p5/3p4/KP5r/1R3p1k/8/4P1P1/8 w - - 0 1"

        /** Promotion-heavy middlegame. Depth 1 = 6, depth 2 = 264, depth 3 = 9467. */
        const val POSITION_4 = "r3k2r/Pppp1ppp/1b3nbN/nP6/BBP1P3/q4N2/Pp1P2PP/R2Q1RK1 w kq - 0 1"

        /** Late middlegame. Depth 1 = 44, depth 2 = 1486, depth 3 = 62379. */
        const val POSITION_5 = "rnbq1k1r/pp1Pbppp/2p5/8/2B5/8/PPP1NnPP/RNBQK2R w KQ - 1 8"

        /** Deep counting position. Depth 1 = 46, depth 2 = 2079, depth 3 = 89890, depth 4 = 2103487. */
        const val POSITION_6 = "r4rk1/1pp1qppp/p1np1n2/2b1p1B1/2B1P1b1/P1NP1N2/1PP1QPPP/R4RK1 w - - 0 10"
    }
}
