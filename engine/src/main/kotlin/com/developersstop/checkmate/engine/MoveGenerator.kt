package com.developersstop.checkmate.engine

/**
 * Generates pseudo-legal moves: every move that respects piece movement rules and the player's
 * own occupancy, but which may still leave the mover's king in check. [RuleEngine] filters those.
 *
 * Structure follows the reference's `getPseudoMoves` so the port can be audited rule-by-rule.
 *
 * Two deliberate, documented differences from the reference:
 *
 * 1. **Promotions expand to four moves** (Q/R/B/N). The reference generated one
 *    `special: 'promotion'` move and asked the UI which piece to use afterwards. Generating all
 *    four here is what makes the move count match standard chess (and what makes perft work).
 *    The UI still shows a picker; it just filters this list.
 *
 * 2. **Castling emits a single king move**, not a king move plus a stray rook move. The rook's
 *    hop is derived from [Move.special] inside [RuleEngine.applyMove]. Emitting the rook move
 *    separately would let the player "castling-rook" into an empty square.
 */
object MoveGenerator {

    /** Pseudo-legal moves for the piece on [sq], if it belongs to the side to move. */
    fun pseudoLegalMoves(pos: Position, sq: Int): List<Move> {
        val code = pos.board[sq]
        if (code == Piece.EMPTY) return emptyList()
        if (Piece.colorOf(code) != pos.sideToMove) return emptyList()

        val out = ArrayList<Move>(16)
        generateInto(pos, sq, code, out)
        return out
    }

    /** Generation into a caller-owned list, so perft can reuse one buffer per node. */
    fun generateInto(pos: Position, sq: Int, code: Int, out: MutableList<Move>) {
        val color = Piece.colorOf(code)
        val enemy = color.opposite
        when (Piece.typeOf(code)) {
            PieceType.PAWN -> pawnMoves(pos, sq, color, enemy, out)
            PieceType.KNIGHT -> stepMoves(pos, sq, color, enemy, Square.KNIGHT_OFFSETS, out)
            PieceType.BISHOP -> slideMoves(pos, sq, color, enemy, Square.BISHOP_DIRS, out)
            PieceType.ROOK -> slideMoves(pos, sq, color, enemy, Square.ROOK_DIRS, out)
            PieceType.QUEEN -> {
                slideMoves(pos, sq, color, enemy, Square.BISHOP_DIRS, out)
                slideMoves(pos, sq, color, enemy, Square.ROOK_DIRS, out)
            }
            PieceType.KING -> {
                stepMoves(pos, sq, color, enemy, Square.KING_OFFSETS, out)
                castleMoves(pos, sq, color, out)
            }
        }
    }

    /** All pseudo-legal moves for the side to move. */
    fun pseudoLegalMovesSide(pos: Position): List<Move> {
        val out = ArrayList<Move>(64)
        val board = pos.board
        for (sq in 0 until Square.COUNT) {
            val code = board[sq]
            if (code != Piece.EMPTY && Piece.colorOf(code) == pos.sideToMove) {
                generateInto(pos, sq, code, out)
            }
        }
        return out
    }

    /**
     * Pseudo-legal moves for an arbitrary colour, used when probing the opponent's resources
     * (e.g. "can either side still make a move that matters?"). Delegates to the shared
     * generator by presenting a position with [color] nominally to move.
     */
    fun pseudoLegalMovesSide(pos: Position, color: Color): List<Move> {
        if (color == pos.sideToMove) return pseudoLegalMovesSide(pos)
        return pseudoLegalMovesSide(pos.withSideToMove(color))
    }

    // ── Pawns ──────────────────────────────────────────────────────────────────────

    private fun pawnMoves(
        pos: Position, sq: Int, color: Color, enemy: Color, out: MutableList<Move>
    ) {
        val board = pos.board
        val dir = if (color == Color.WHITE) -1 else 1
        val startRow = if (color == Color.WHITE) 6 else 1
        val promoRow = if (color == Color.WHITE) 0 else 7
        val row = Square.rowOf(sq)
        val col = Square.colOf(sq)
        val piece = board[sq]
        val nextRow = row + dir

        // Single push, then optional double push from the home rank.
        if (Square.inBounds(nextRow, col)) {
            val oneStep = Square.index(nextRow, col)
            if (board[oneStep] == Piece.EMPTY) {
                if (nextRow == promoRow) addPromotions(sq, oneStep, piece, Piece.EMPTY, out)
                else out.add(Move(sq, oneStep, MoveSpecial.NONE, piece))

                val twoStepRow = row + dir * 2
                if (row == startRow && board[Square.index(twoStepRow, col)] == Piece.EMPTY) {
                    out.add(Move(sq, Square.index(twoStepRow, col), MoveSpecial.DOUBLE_PAWN, piece))
                }
            }
        }

        // Diagonal captures, then en passant on the same two target squares.
        for (dc in intArrayOf(-1, 1)) {
            val nc = col + dc
            if (!Square.inBounds(nextRow, nc)) continue
            val target = Square.index(nextRow, nc)
            val occupant = board[target]
            if (occupant != Piece.EMPTY && Piece.colorOf(occupant) == enemy) {
                if (nextRow == promoRow) addPromotions(sq, target, piece, occupant, out)
                else out.add(Move(sq, target, MoveSpecial.NONE, piece, occupant))
            } else if (occupant == Piece.EMPTY && target == pos.enPassantTarget) {
                // The captured pawn sits beside the mover, on the destination file.
                val capturedPawn = board[Square.index(row, nc)]
                if (capturedPawn != Piece.EMPTY && Piece.colorOf(capturedPawn) == enemy) {
                    out.add(Move(sq, target, MoveSpecial.EN_PASSANT, piece, capturedPawn))
                }
            }
        }
    }

    private fun addPromotions(
        from: Int, to: Int, piece: Int, captured: Int, out: MutableList<Move>
    ) {
        for (type in PROMOTION_CHOICES) {
            out.add(Move(from, to, MoveSpecial.PROMOTION, piece, captured, type))
        }
    }

    // ── Leaping pieces (knight, king) ──────────────────────────────────────────────

    private fun stepMoves(
        pos: Position, sq: Int, color: Color, enemy: Color,
        offsets: Array<Pair<Int, Int>>, out: MutableList<Move>
    ) {
        val board = pos.board
        val row = Square.rowOf(sq)
        val col = Square.colOf(sq)
        val piece = board[sq]
        for (offset in offsets) {
            val nr = row + offset.first
            val nc = col + offset.second
            if (!Square.inBounds(nr, nc)) continue
            val target = Square.index(nr, nc)
            val occupant = board[target]
            when {
                occupant == Piece.EMPTY -> out.add(Move(sq, target, MoveSpecial.NONE, piece))
                Piece.colorOf(occupant) == enemy -> out.add(Move(sq, target, MoveSpecial.NONE, piece, occupant))
            }
        }
    }

    // ── Sliding pieces (bishop, rook, queen) ───────────────────────────────────────

    private fun slideMoves(
        pos: Position, sq: Int, color: Color, enemy: Color,
        dirs: Array<Pair<Int, Int>>, out: MutableList<Move>
    ) {
        val board = pos.board
        val row = Square.rowOf(sq)
        val col = Square.colOf(sq)
        val piece = board[sq]
        for (dir in dirs) {
            var r = row + dir.first
            var c = col + dir.second
            while (Square.inBounds(r, c)) {
                val target = Square.index(r, c)
                val occupant = board[target]
                if (occupant == Piece.EMPTY) {
                    out.add(Move(sq, target, MoveSpecial.NONE, piece))
                } else {
                    if (Piece.colorOf(occupant) == enemy) {
                        out.add(Move(sq, target, MoveSpecial.NONE, piece, occupant))
                    }
                    break
                }
                r += dir.first
                c += dir.second
            }
        }
    }

    // ── Castling ───────────────────────────────────────────────────────────────────

    private fun castleMoves(pos: Position, sq: Int, color: Color, out: MutableList<Move>) {
        val board = pos.board
        val homeRow = if (color == Color.WHITE) 7 else 0
        val kingSq = Square.index(homeRow, 4)
        // Only the king on its home square may castle, and only if it is not already in check.
        if (sq != kingSq) return
        val enemy = color.opposite
        if (AttackMap.isAttacked(board, kingSq, enemy)) return

        val rookType = PieceType.ROOK

        // Kingside: f-file and g-file empty, f and g not attacked, rook present on the h-file.
        if (pos.castling.allows(color, Wing.KINGSIDE)) {
            val fSq = Square.index(homeRow, 5)
            val gSq = Square.index(homeRow, 6)
            val rookSq = Square.index(homeRow, 7)
            if (board[fSq] == Piece.EMPTY && board[gSq] == Piece.EMPTY &&
                board[rookSq] == Piece.of(color, rookType) &&
                !AttackMap.isAttacked(board, fSq, enemy) &&
                !AttackMap.isAttacked(board, gSq, enemy)
            ) {
                out.add(
                    Move(
                        kingSq,
                        if (color == Color.WHITE) Move.WHITE_KINGSIDE_KING_TO else Move.BLACK_KINGSIDE_KING_TO,
                        MoveSpecial.CASTLE_KINGSIDE,
                        board[kingSq]
                    )
                )
            }
        }

        // Queenside: b-, c- and d-files empty; king passes through d only (b is not crossed).
        if (pos.castling.allows(color, Wing.QUEENSIDE)) {
            val bSq = Square.index(homeRow, 1)
            val cSq = Square.index(homeRow, 2)
            val dSq = Square.index(homeRow, 3)
            val rookSq = Square.index(homeRow, 0)
            if (board[bSq] == Piece.EMPTY && board[cSq] == Piece.EMPTY && board[dSq] == Piece.EMPTY &&
                board[rookSq] == Piece.of(color, rookType) &&
                !AttackMap.isAttacked(board, cSq, enemy) &&
                !AttackMap.isAttacked(board, dSq, enemy)
            ) {
                out.add(
                    Move(
                        kingSq,
                        if (color == Color.WHITE) Move.WHITE_QUEENSIDE_KING_TO else Move.BLACK_QUEENSIDE_KING_TO,
                        MoveSpecial.CASTLE_QUEENSIDE,
                        board[kingSq]
                    )
                )
            }
        }
    }

    /**
     * Rook origin/destination squares paired with a castling move, used by [RuleEngine.applyMove]
     * and by the board animation code.
     */
    fun castlingRookSquares(move: Move): Pair<Int, Int>? {
        val color = Piece.colorOf(move.piece)
        val homeRow = if (color == Color.WHITE) 7 else 0
        return when (move.special) {
            MoveSpecial.CASTLE_KINGSIDE ->
                Square.index(homeRow, 7) to Square.index(homeRow, 5)
            MoveSpecial.CASTLE_QUEENSIDE ->
                Square.index(homeRow, 0) to Square.index(homeRow, 3)
            else -> null
        }
    }
}
