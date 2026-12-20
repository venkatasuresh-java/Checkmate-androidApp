package com.developersstop.checkmate.engine

/**
 * The rules layer: legality filtering, move application and terminal-position detection.
 *
 * Port of the reference pipeline `getPseudoMoves` -> `applyMoveToBoard` -> `isInCheck` ->
 * `getLegalMoves`, with the attack test replaced by [AttackMap]'s reverse lookup.
 *
 * Result-resolution order matches the reference's `executeMove` tail:
 * no legal moves + in check = checkmate; no legal moves + not in check = stalemate;
 * then insufficient material. The 50-move and threefold checks the reference advertised but
 * never implemented are added here (decisions D3/D4).
 */
object RuleEngine {

    /** Why a game continues or ends. */
    sealed interface GameOutcome {
        /** Play continues. [inCheck] is true when the side to move is attacked. */
        data class Ongoing(val inCheck: Boolean, val legalMoveCount: Int) : GameOutcome

        /** Side to move is mated; [winner] took the game. */
        data class Checkmate(val winner: Color) : GameOutcome

        /** Side to move has no legal move but is not in check. */
        object Stalemate : GameOutcome

        /** No force on either side can mate. */
        object InsufficientMaterial : GameOutcome

        /** 100 plies without a pawn move or capture. */
        object FiftyMoveRule : GameOutcome

        /** Same position available for the third time; [count] is that number. */
        data class ThreefoldRepetition(val count: Int) : GameOutcome
    }

    /**
     * Fully legal moves for the side to move on [sq].
     * Empty when the square is empty, belongs to the other colour, or is pinned/helpless.
     */
    fun legalMoves(pos: Position, sq: Int): List<Move> {
        val code = pos.board[sq]
        if (code == Piece.EMPTY || Piece.colorOf(code) != pos.sideToMove) return emptyList()

        val pseudo = MoveGenerator.pseudoLegalMoves(pos, sq)
        if (pseudo.isEmpty()) return pseudo
        return filterLegal(pos, pseudo)
    }

    /** All fully legal moves for the side to move. */
    fun legalMoves(pos: Position): List<Move> =
        filterLegal(pos, MoveGenerator.pseudoLegalMovesSide(pos))

    /**
     * True as soon as [color] has one legal move.
     *
     * The reference scanned every square and built every move list before answering. This
     * returns on the first success, which matters because it is called after every move to
     * decide mate/stalemate — usually the answer is found in the first handful of pieces.
     */
    fun hasAnyLegalMove(pos: Position, color: Color): Boolean {
        val board = pos.board
        val probe = pos.withSideToMove(color)
        for (sq in 0 until Square.COUNT) {
            val code = board[sq]
            if (code == Piece.EMPTY || Piece.colorOf(code) != color) continue
            if (filterLegal(probe, MoveGenerator.pseudoLegalMoves(probe, sq)).isNotEmpty()) return true
        }
        return false
    }

    /** Legal moves for [color] regardless of whose turn it nominally is. */
    fun legalMovesFor(pos: Position, color: Color): List<Move> {
        val probe = pos.withSideToMove(color)
        return filterLegal(probe, MoveGenerator.pseudoLegalMovesSide(probe))
    }

    /** Is [color]'s king attacked? */
    fun isInCheck(pos: Position, color: Color): Boolean = AttackMap.isInCheck(pos, color)

    /** King square when in check, otherwise [Square.NONE]. Used for the red board highlight. */
    fun checkSquare(pos: Position, color: Color): Int {
        if (!AttackMap.isInCheck(pos, color)) return Square.NONE
        return pos.kingSquare(color)
    }

    /**
     * Apply [move] and return the resulting position. Does not validate legality; the caller
     * obtained the move from [legalMoves].
     *
     * Handles: en-passant removal of the pawn beside the mover, the castling rook hop,
     * promotion replacement, castling-rights revocation on king/rook moves *and* on corner
     * rook captures, en-passant target publication, and both move counters.
     */
    fun applyMove(pos: Position, move: Move): Position {
        val board = pos.board.clone()
        val mover = pos.sideToMove
        val piece = if (move.piece != Piece.EMPTY) move.piece else board[move.from]

        // A double-step rook move is generated for castling by some test helpers; for real play
        // only the king move is listed, so clear the origin and write the destination.
        board[move.from] = Piece.EMPTY
        board[move.to] = piece

        when (move.special) {
            MoveSpecial.EN_PASSANT -> board[move.capturedSquare] = Piece.EMPTY

            MoveSpecial.CASTLE_KINGSIDE, MoveSpecial.CASTLE_QUEENSIDE -> {
                val (rookFrom, rookTo) = MoveGenerator.castlingRookSquares(move)
                    ?: (Square.NONE to Square.NONE)
                if (rookFrom != Square.NONE) {
                    board[rookTo] = board[rookFrom]
                    board[rookFrom] = Piece.EMPTY
                }
            }

            MoveSpecial.PROMOTION -> board[move.to] = Piece.of(mover, move.promotion)
            else -> Unit
        }

        var rights = pos.castling
        // King moving forfeits both of its own rights.
        if (Piece.typeOf(piece) == PieceType.KING) rights = rights.revokedFor(mover)
        // A rook leaving or arriving at a corner forfeits that specific right. Arrivals matter:
        // a capture on a8/h8/h1/a1 destroys the defending rook's castling right too.
        rights = revokeForSquare(rights, move.from)
        rights = revokeForSquare(rights, move.to)

        val epTarget = move.createdEpTarget

        val halfmove = when {
            Piece.typeOf(piece) == PieceType.PAWN -> 0
            move.captured != Piece.EMPTY -> 0
            else -> pos.halfmoveClock + 1
        }

        val fullmove = if (mover == Color.BLACK) pos.fullmoveNumber + 1 else pos.fullmoveNumber

        return Position(
            board = board,
            sideToMove = mover.opposite,
            castling = rights,
            enPassantTarget = epTarget,
            halfmoveClock = halfmove,
            fullmoveNumber = fullmove
        )
    }

    /**
     * Classify [pos] given that the game history in [repetition] is available.
     *
     * @param repetition counts of each position key seen so far, including the current one.
     *   Pass an empty map to skip repetition testing (the reference had no repetition rule, so
     *   review mode and tests can ignore it).
     */
    fun outcome(pos: Position, repetition: Map<Int, Int> = emptyMap()): GameOutcome {
        val legal = legalMoves(pos)
        val inCheck = isInCheck(pos, pos.sideToMove)

        if (legal.isEmpty()) {
            return if (inCheck) GameOutcome.Checkmate(pos.sideToMove.opposite) else GameOutcome.Stalemate
        }
        if (isInsufficientMaterial(pos)) return GameOutcome.InsufficientMaterial
        if (pos.halfmoveClock >= 100) return GameOutcome.FiftyMoveRule

        val seen = repetition[pos.repetitionKey()] ?: 0
        if (seen >= 3) return GameOutcome.ThreefoldRepetition(seen)

        return GameOutcome.Ongoing(inCheck = inCheck, legalMoveCount = legal.size)
    }

    /**
     * Material-only draw test, using the strict FIDE wording: no legal series of moves by
     * either side — even the most cooperative — can produce a legal mate position.
     *
     * Drawn: K vs K, K+B vs K, K+N vs K, and any bishop set confined to one colour complex
     * (so K+B vs K+B same-colour, and K+B+B-same-colour vs K).
     *
     * Deliberately NOT drawn, which is where the reference (decision D4) and casual engines
     * differ: K+2N vs K, K+B vs K+N, and opposite-colour-bishop endings. Mate is possible there
     * with the loser's help, so play continues. Any pawn, rook or queen keeps the game alive.
     */
    fun isInsufficientMaterial(pos: Position): Boolean {
        val board = pos.board
        var knights = 0
        var bishopSquareColours = 0
        var others = 0
        var totalBishops = 0

        for (i in 0 until Square.COUNT) {
            val p = board[i]
            if (p == Piece.EMPTY) continue
            when (Piece.typeOf(p)) {
                PieceType.KING -> Unit
                PieceType.PAWN, PieceType.ROOK, PieceType.QUEEN -> others++
                PieceType.KNIGHT -> knights++
                PieceType.BISHOP -> {
                    totalBishops++
                    // Light squares have even row+col; every bishop must land on one complex
                    // for the position to be dead. Bit 1 = a light bishop, bit 2 = a dark one.
                    bishopSquareColours =
                        if (Square.isLight(Square.rowOf(i), Square.colOf(i)))
                            bishopSquareColours or 1
                        else
                            bishopSquareColours or 2
                }
            }
        }

        if (others > 0) return false

        return when {
            totalBishops == 0 && knights == 0 -> true                 // K vs K
            totalBishops == 1 && knights == 0 -> true                 // K+B vs K (+ any knights)
            totalBishops >= 2 && knights == 0 ->
                bishopSquareColours == 1 || bishopSquareColours == 2  // all bishops one complex
            totalBishops == 0 && knights == 1 -> true                 // K+N vs K
            else -> false
        }
    }

    /** Count a side's pieces excluding kings, for the material/advantage display. */
    fun materialBalance(pos: Position): Int {
        var balance = 0
        for (i in 0 until Square.COUNT) {
            val p = pos.board[i]
            if (p == Piece.EMPTY) continue
            val type = Piece.typeOf(p)
            if (type == PieceType.KING) continue
            balance += if (Piece.isWhite(p)) type.value else -type.value
        }
        return balance
    }

    /** Drop the castling right associated with a corner square, if that corner is involved. */
    private fun revokeForSquare(rights: CastlingRights, sq: Int): CastlingRights {
        val wing = when (sq) {
            Square.H1 -> CastleWing.WHITE_KINGSIDE
            Square.A1 -> CastleWing.WHITE_QUEENSIDE
            Square.H8 -> CastleWing.BLACK_KINGSIDE
            Square.A8 -> CastleWing.BLACK_QUEENSIDE
            else -> return rights
        }
        return rights.revoked(wing)
    }

    /** Keep only moves that do not leave the mover's own king attacked. */
    private fun filterLegal(pos: Position, pseudo: List<Move>): List<Move> {
        if (pseudo.isEmpty()) return pseudo
        val mover = pos.sideToMove
        val out = ArrayList<Move>(pseudo.size)
        for (move in pseudo) {
            val next = applyMove(pos, move)
            if (!AttackMap.isInCheck(next, mover)) out.add(move)
        }
        return out
    }
}
