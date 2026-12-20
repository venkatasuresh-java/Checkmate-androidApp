package com.developersstop.checkmate.engine

/**
 * Answers "is this square attacked by that colour?" without generating moves.
 *
 * The reference implementation scanned all 64 squares, generated every pseudo-move for each
 * enemy piece (allocating a dummy state object per call) and tested whether any destination
 * matched. That is correct but roughly 64 move-generations per query, and it is called once
 * per candidate move during legality filtering — on a mid-range phone that is far too slow to
 * recompute highlight dots on every tap.
 *
 * This version works *outward from the target square*: two pawn squares, eight knight offsets,
 * eight king neighbours, and up to 8 short rays for sliders. No allocation, typically 20-40
 * array reads.
 *
 * Deliberate detail: en-passant captures are NOT considered an attack here. A pawn attacks the
 * two diagonal squares regardless of whether an enemy pawn is actually beside it, which is the
 * behaviour check detection needs. (The reference achieved this by passing `enPassant: null`.)
 */
object AttackMap {

    /** True when [sq] is attacked by any piece of colour [by]. */
    fun isAttacked(board: IntArray, sq: Int, by: Color): Boolean {
        val row = Square.rowOf(sq)
        val col = Square.colOf(sq)

        // ── Pawns ───────────────────────────────────────────────────────────────
        // A pawn of colour [by] attacks diagonally "forward" from its own square, so the
        // attacker sits one rank further back along its movement direction.
        // White moves toward row 0 (dir -1) => a white pawn attacking sq lives at row+1.
        val pawnRow = row - pawnDirection(by)
        if (Square.inBounds(pawnRow, col - 1) && isPawnOf(board[Square.index(pawnRow, col - 1)], by)) return true
        if (Square.inBounds(pawnRow, col + 1) && isPawnOf(board[Square.index(pawnRow, col + 1)], by)) return true

        // ── Knights ─────────────────────────────────────────────────────────────
        for (offset in Square.KNIGHT_OFFSETS) {
            val nr = row + offset.first
            val nc = col + offset.second
            if (Square.inBounds(nr, nc) && isKnightOf(board[Square.index(nr, nc)], by)) return true
        }

        // ── King ────────────────────────────────────────────────────────────────
        for (offset in Square.KING_OFFSETS) {
            val nr = row + offset.first
            val nc = col + offset.second
            if (Square.inBounds(nr, nc) && isKingOf(board[Square.index(nr, nc)], by)) return true
        }

        // ── Diagonal sliders (bishop / queen) ───────────────────────────────────
        for (offset in Square.BISHOP_DIRS) {
            if (scanRay(board, row, col, offset.first, offset.second, by, diagonal = true)) return true
        }

        // ── Straight sliders (rook / queen) ─────────────────────────────────────
        for (offset in Square.ROOK_DIRS) {
            if (scanRay(board, row, col, offset.first, offset.second, by, diagonal = false)) return true
        }

        return false
    }

    /** True when [sq] is attacked by either bishop-or-queen or rook-or-queen along a ray. */
    private fun scanRay(
        board: IntArray,
        row: Int,
        col: Int,
        dr: Int,
        dc: Int,
        by: Color,
        diagonal: Boolean
    ): Boolean {
        var r = row + dr
        var c = col + dc
        while (Square.inBounds(r, c)) {
            val p = board[Square.index(r, c)]
            if (p != Piece.EMPTY) {
                if (Piece.colorOf(p) != by) return false
                val t = Piece.typeOf(p)
                return if (diagonal) t == PieceType.BISHOP || t == PieceType.QUEEN
                else t == PieceType.ROOK || t == PieceType.QUEEN
            }
            r += dr
            c += dc
        }
        return false
    }

    /**
     * Row delta a pawn of [color] advances by. White travels toward row 0, so -1; Black +1.
     * Because an attacker sits one rank behind what it attacks, the pawn probe in [isAttacked]
     * uses `row - pawnDirection(...)` while [attacksSingle] uses `dr == pawnDirection(...)`.
     */
    private fun pawnDirection(color: Color): Int = if (color == Color.WHITE) -1 else 1

    private fun isPawnOf(code: Int, color: Color): Boolean =
        code != Piece.EMPTY && Piece.typeOf(code) == PieceType.PAWN && Piece.colorOf(code) == color

    private fun isKnightOf(code: Int, color: Color): Boolean =
        code != Piece.EMPTY && Piece.typeOf(code) == PieceType.KNIGHT && Piece.colorOf(code) == color

    private fun isKingOf(code: Int, color: Color): Boolean =
        code != Piece.EMPTY && Piece.typeOf(code) == PieceType.KING && Piece.colorOf(code) == color

    /** Convenience: is [color]'s king currently in check in [pos]? */
    fun isInCheck(pos: Position, color: Color): Boolean {
        val king = pos.kingSquare(color)
        if (king == Square.NONE) return false
        return isAttacked(pos.board, king, color.opposite)
    }

    /** Squares of [color]'s pieces that attack [sq]. Used to draw "who is checking me". */
    fun attackersOf(board: IntArray, sq: Int, by: Color): List<Int> {
        val out = ArrayList<Int>(4)
        for (i in 0 until Square.COUNT) {
            val p = board[i]
            if (p == Piece.EMPTY || Piece.colorOf(p) != by) continue
            if (attacksSingle(board, i, sq, by)) out.add(i)
        }
        return out
    }

    /** Slow, per-piece check used only by [attackersOf]; correctness over speed here. */
    private fun attacksSingle(board: IntArray, from: Int, target: Int, by: Color): Boolean {
        val p = board[from]
        if (p == Piece.EMPTY || Piece.colorOf(p) != by) return false
        val fr = Square.rowOf(from)
        val fc = Square.colOf(from)
        val tr = Square.rowOf(target)
        val tc = Square.colOf(target)
        val dr = tr - fr
        val dc = tc - fc
        return when (Piece.typeOf(p)) {
            PieceType.PAWN -> dr == pawnDirection(by) && dc in listOf(-1, 1)
            PieceType.KNIGHT -> (kotlin.math.abs(dr) == 2 && kotlin.math.abs(dc) == 1) ||
                (kotlin.math.abs(dr) == 1 && kotlin.math.abs(dc) == 2)
            PieceType.KING -> kotlin.math.abs(dr) <= 1 && kotlin.math.abs(dc) <= 1 && !(dr == 0 && dc == 0)
            PieceType.BISHOP -> isDiagonal(fr, fc, tr, tc) && pathClear(board, fr, fc, dr, dc, tr, tc)
            PieceType.ROOK -> isOrthogonal(fr, fc, tr, tc) && pathClear(board, fr, fc, dr, dc, tr, tc)
            PieceType.QUEEN -> (isDiagonal(fr, fc, tr, tc) || isOrthogonal(fr, fc, tr, tc)) &&
                pathClear(board, fr, fc, dr, dc, tr, tc)
        }
    }

    private fun isDiagonal(fr: Int, fc: Int, tr: Int, tc: Int) = kotlin.math.abs(tr - fr) == kotlin.math.abs(tc - fc) && fr != tr
    private fun isOrthogonal(fr: Int, fc: Int, tr: Int, tc: Int) = (fr == tr || fc == tc) && !(fr == tr && fc == tc)

    private fun pathClear(board: IntArray, fr: Int, fc: Int, dr: Int, dc: Int, tr: Int, tc: Int): Boolean {
        val stepR = if (dr == 0) 0 else dr / kotlin.math.abs(dr)
        val stepC = if (dc == 0) 0 else dc / kotlin.math.abs(dc)
        var r = fr + stepR
        var c = fc + stepC
        while (r != tr || c != tc) {
            if (board[Square.index(r, c)] != Piece.EMPTY) return false
            r += stepR
            c += stepC
        }
        return true
    }
}
