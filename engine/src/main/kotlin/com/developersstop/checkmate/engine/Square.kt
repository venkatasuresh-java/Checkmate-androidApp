package com.developersstop.checkmate.engine

/**
 * Square indexing — deliberately row-major to port the reference HTML line-for-line.
 *
 * ```
 * index = row * 8 + col
 * row 0 = rank 8 (top)      row 7 = rank 1 (bottom)
 * col 0 = file a (left)     col 7 = file h (right)
 * ```
 * So index `0` = a8 … index `63` = h1. White starts on rows 6–7 and steps `row - 1`.
 * The reference used `board[r][c]`, i.e. the identical orientation.
 */
object Square {
    const val COUNT = 64
    const val NONE = -1

    fun index(row: Int, col: Int): Int = row * 8 + col

    fun rowOf(index: Int): Int = index ushr 3

    fun colOf(index: Int): Int = index and 7

    fun inBounds(row: Int, col: Int): Boolean = row in 0..7 && col in 0..7

    /** 'a'..'h' */
    fun fileChar(index: Int): Char = 'a' + colOf(index)

    /** 1..8 */
    fun rankNumber(index: Int): Int = 8 - rowOf(index)

    /** e.g. `index 36` -> `"e4"`, matching the reference's `toAlgebraic`. */
    fun algebraic(index: Int): String = "${fileChar(index)}${rankNumber(index)}"

    /** Parses `"e4"` -> index. Returns [NONE] when malformed. */
    fun parse(label: String): Int {
        if (label.length != 2) return NONE
        val col = label[0] - 'a'
        val rank = label[1] - '0'
        if (col !in 0..7 || rank !in 1..8) return NONE
        return index(8 - rank, col)
    }

    // ── Direction tables (row delta, col delta) ────────────────────────────────

    val KNIGHT_OFFSETS = arrayOf(
        -2 to -1, -2 to 1, -1 to -2, -1 to 2,
        1 to -2, 1 to 2, 2 to -1, 2 to 1
    )

    val KING_OFFSETS = arrayOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1, 0 to 1,
        1 to -1, 1 to 0, 1 to 1
    )

    /** Diagonals — bishop & queen. */
    val BISHOP_DIRS = arrayOf(-1 to -1, -1 to 1, 1 to -1, 1 to 1)

    /** Orthogonals — rook & queen. */
    val ROOK_DIRS = arrayOf(-1 to 0, 1 to 0, 0 to -1, 0 to 1)

    val ALL_RAYS = arrayOf(
        -1 to -1, -1 to 0, -1 to 1,
        0 to -1, 0 to 1,
        1 to -1, 1 to 0, 1 to 1
    )

    fun isLight(row: Int, col: Int): Boolean = (row + col) % 2 == 0

    // Corner squares, for castling-rights bookkeeping.
    const val A1 = 56
    const val H1 = 63
    const val A8 = 0
    const val H8 = 7
}
