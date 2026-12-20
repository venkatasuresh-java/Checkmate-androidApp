package com.developersstop.checkmate.engine

/**
 * An immutable chess position: board, side to move, castling rights, en-passant target and
 * the two move counters needed for the 50-move rule and PGN output.
 *
 * Board layout matches the reference HTML exactly. The reference used `board[row][col]` with
 * row 0 = rank 8, and we flatten that to `board[row * 8 + col]`, so index 0 = a8 and
 * index 63 = h1. White pawns start on row 6 and move toward row 0 (`dir = -1`).
 *
 * [board] is treated as read-only by every function in this module. Because a `data class`
 * compares `IntArray` by identity, [equals] and [hashCode] are hand-written so two positions
 * with the same arrangement compare equal — needed for repetition detection and for Compose
 * to skip redundant recomposition.
 */
class Position(
    val board: IntArray,
    val sideToMove: Color = Color.WHITE,
    val castling: CastlingRights = CastlingRights.ALL,
    val enPassantTarget: Int = Square.NONE,
    /** Plies since the last pawn move or capture. 50-move rule fires at 100. */
    val halfmoveClock: Int = 0,
    /** Full-move number, incremented after Black's reply. Used by PGN. */
    val fullmoveNumber: Int = 1
) {
    init {
        require(board.size == Square.COUNT) { "Board must have ${Square.COUNT} slots, got ${board.size}" }
    }

    /** Piece code on [sq]; [Piece.EMPTY] when the square is empty. */
    operator fun get(sq: Int): Int = board[sq]

    fun pieceAt(row: Int, col: Int): Int = board[Square.index(row, col)]

    /** Position with [color] to move. Used to test the opponent's options without cloning boards. */
    fun withSideToMove(color: Color): Position =
        if (color == sideToMove) this else copy(sideToMove = color)

    /** Shallow copy of the board array, for callers that mutate a clone. */
    fun boardCopy(): IntArray = board.clone()

    /** Square of [color]'s king, or [Square.NONE] if absent (possible in test positions). */
    fun kingSquare(color: Color): Int {
        val wanted = Piece.of(color, PieceType.KING)
        for (i in 0 until Square.COUNT) if (board[i] == wanted) return i
        return Square.NONE
    }

    /** List of pieces still on the board, excluding kings. */
    fun nonKingPieces(): List<Int> {
        val out = ArrayList<Int>(24)
        for (i in 0 until Square.COUNT) {
            val p = board[i]
            if (p != Piece.EMPTY && Piece.typeOf(p) != PieceType.KING) out.add(p)
        }
        return out
    }

    /**
     * Canonical repetition key: piece placement, side to move, castling rights and the
     * en-passant square. Per FIDE, a position counts as "identical" only when the same player
     * can legally execute the same series of moves, so castling rights and ep rights must be
     * part of the key. The halfmove/fullmove clocks must NOT be included.
     */
    fun repetitionKey(): Int {
        var h = sideToMove.ordinal
        for (i in 0 until Square.COUNT) h = h * 31 + board[i]
        h = h * 31 + castlingBits()
        h = h * 31 + (enPassantTarget + 1)
        return h
    }

    private fun castlingBits(): Int {
        var b = 0
        if (castling.whiteKingside) b = b or 1
        if (castling.whiteQueenside) b = b or 2
        if (castling.blackKingside) b = b or 4
        if (castling.blackQueenside) b = b or 8
        return b
    }

    fun copy(
        board: IntArray = this.board,
        sideToMove: Color = this.sideToMove,
        castling: CastlingRights = this.castling,
        enPassantTarget: Int = this.enPassantTarget,
        halfmoveClock: Int = this.halfmoveClock,
        fullmoveNumber: Int = this.fullmoveNumber
    ): Position = Position(board, sideToMove, castling, enPassantTarget, halfmoveClock, fullmoveNumber)

    /** Standard FEN, six fields. */
    fun toFen(): String = FenGenerator.toFen(this)

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Position) return false
        return sideToMove == other.sideToMove &&
            enPassantTarget == other.enPassantTarget &&
            halfmoveClock == other.halfmoveClock &&
            fullmoveNumber == other.fullmoveNumber &&
            castling == other.castling &&
            board.contentEquals(other.board)
    }

    override fun hashCode(): Int {
        var result = castling.hashCode()
        result = 31 * result + sideToMove.hashCode()
        result = 31 * result + enPassantTarget
        result = 31 * result + halfmoveClock
        result = 31 * result + fullmoveNumber
        result = 31 * result + board.contentHashCode()
        return result
    }

    override fun toString(): String = toFen()

    companion object {
        /** The standard opening position, equivalent to the reference's `createInitialBoard()`. */
        fun initial(): Position = Position(Board.INITIAL.clone())

        /** Parse a FEN string. Missing trailing fields default sensibly. */
        fun fromFen(fen: String): Position = FenGenerator.fromFen(fen)

        /** Build a position from the reference's `arrayOf("wP","e4")`-style map. Test helper. */
        fun fromSquares(vararg placements: Pair<String, String>): Position {
            val board = IntArray(Square.COUNT) { Piece.EMPTY }
            for ((square, code) in placements) {
                board[Square.parse(square)] = Piece.fromCodeString(code)
            }
            return Position(board, castling = CastlingRights.NONE)
        }
    }
}

/** Board constants. */
object Board {
    /**
     * Initial arrangement, row-major with row 0 = rank 8:
     * `bR bN bB bQ bK bB bN bR` / black pawns / four empty rows / white pawns / `wR wN wB wQ wK wB wN wR`.
     */
    val INITIAL: IntArray = IntArray(Square.COUNT).apply {
        val backRank = intArrayOf(
            Piece.of(Color.BLACK, PieceType.ROOK),
            Piece.of(Color.BLACK, PieceType.KNIGHT),
            Piece.of(Color.BLACK, PieceType.BISHOP),
            Piece.of(Color.BLACK, PieceType.QUEEN),
            Piece.of(Color.BLACK, PieceType.KING),
            Piece.of(Color.BLACK, PieceType.BISHOP),
            Piece.of(Color.BLACK, PieceType.KNIGHT),
            Piece.of(Color.BLACK, PieceType.ROOK)
        )
        val pawnBlack = Piece.of(Color.BLACK, PieceType.PAWN)
        val pawnWhite = Piece.of(Color.WHITE, PieceType.PAWN)
        val whiteBack = IntArray(8) { col ->
            when (col) {
                0, 7 -> Piece.of(Color.WHITE, PieceType.ROOK)
                1, 6 -> Piece.of(Color.WHITE, PieceType.KNIGHT)
                2, 5 -> Piece.of(Color.WHITE, PieceType.BISHOP)
                3 -> Piece.of(Color.WHITE, PieceType.QUEEN)
                else -> Piece.of(Color.WHITE, PieceType.KING)
            }
        }
        backRank.copyInto(this, 0)
        for (c in 0..7) this[Square.index(1, c)] = pawnBlack
        for (c in 0..7) this[Square.index(6, c)] = pawnWhite
        whiteBack.copyInto(this, Square.index(7, 0))
    }

    const val START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1"
}
