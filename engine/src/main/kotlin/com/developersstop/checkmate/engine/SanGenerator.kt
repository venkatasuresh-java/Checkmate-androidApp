package com.developersstop.checkmate.engine

/**
 * Standard Algebraic Notation for a move in a given position, plus PGN assembly.
 *
 * The reference HTML had no notation at all — it only ever printed `Move e2 → e4` in the
 * confirmation bar. This backs the SAN move list and PGN export (decision: extras = SAN+PGN).
 *
 * Output forms: `e4`, `Nf3`, `exd5`, `Nbd2`, `Rbd1`, `Qh4#`, `O-O`, `e8=Q`, `gxf8=N`.
 *
 * [san] must be called with the position *before* the move is played, and [move] must be a
 * legal move from that position (taken from [RuleEngine.legalMoves]) — the disambiguation and
 * check/mate suffixes both depend on that.
 */
object SanGenerator {

    /** Full SAN for [move] played in [pos]. */
    fun san(pos: Position, move: Move): String {
        val base = when (move.special) {
            MoveSpecial.CASTLE_KINGSIDE -> "O-O"
            MoveSpecial.CASTLE_QUEENSIDE -> "O-O-O"
            else -> body(pos, move)
        }
        return base + checkOrMateSuffix(pos, move)
    }

    /** SAN without the `+`/`#` suffix, for compact move lists. */
    fun sanPlain(pos: Position, move: Move): String = san(pos, move).trimEnd('+', '#')

    private fun body(pos: Position, move: Move): String {
        val piece = if (move.piece != Piece.EMPTY) move.piece else pos.board[move.from]
        val type = Piece.typeOf(piece)
        val dest = Square.algebraic(move.to)
        val isCapture = move.captured != Piece.EMPTY

        if (type == PieceType.PAWN) {
            val pawnFile = Square.fileChar(move.from)
            val prefix = if (isCapture) "$pawnFile" else ""
            val capture = if (isCapture) "x" else ""
            val promo = if (move.special == MoveSpecial.PROMOTION) "=${move.promotion.sanLetter}" else ""
            return "$prefix$capture$dest$promo"
        }

        val disambig = disambiguation(pos, move, piece, type)
        val capture = if (isCapture) "x" else ""
        return "${type.sanLetter}$disambig$capture$dest"
    }

    /**
     * Minimal legal disambiguation, per FIDE/SAN rules.
     *
     * Among the side's *other* pieces of the same type that can legally reach the same
     * destination: if none share our file we disambiguate by file; else if none share our rank
     * we disambiguate by rank; else we need the full square. Empty when unambiguous.
     */
    private fun disambiguation(
        pos: Position,
        move: Move,
        piece: Int,
        type: PieceType
    ): String {
        val rivals = pos.board.indices.filter { sq ->
            sq != move.from &&
                pos.board[sq] == piece &&
                RuleEngine.legalMoves(pos, sq).any { it.to == move.to }
        }
        if (rivals.isEmpty()) return ""

        val ourFile = Square.colOf(move.from)
        val ourRank = Square.rowOf(move.from)
        val shareFile = rivals.any { Square.colOf(it) == ourFile }
        val shareRank = rivals.any { Square.rowOf(it) == ourRank }

        return when {
            !shareFile -> Square.fileChar(move.from).toString()
            !shareRank -> Square.rankNumber(move.from).toString()
            else -> Square.algebraic(move.from)
        }
    }

    /** `#` when the move mates, `+` when it merely checks. */
    private fun checkOrMateSuffix(pos: Position, move: Move): String {
        val next = RuleEngine.applyMove(pos, move)
        val adversary = next.sideToMove
        if (!RuleEngine.isInCheck(next, adversary)) return ""
        return if (RuleEngine.hasAnyLegalMove(next, adversary)) "+" else "#"
    }

    /**
     * PGN movetext for a whole game.
     *
     * @param start the opening position (all later positions are derived from it).
     * @param moves the legal moves in play order.
     * @param result trailing PGN result token: `1-0`, `0-1` or `1/2-1/2`.
     *
     * Move numbers restart logic is standard: White's move prints `N.`, Black's prints `N...`
     * only when the game began with Black to move; otherwise Black's reply shares the number.
     */
    fun pgn(
        start: Position,
        moves: List<Move>,
        result: String = "*"
    ): String {
        if (moves.isEmpty()) return "1. $result"

        val sb = StringBuilder()
        var pos = start
        var moveNumber = pos.fullmoveNumber
        var whiteToMove = pos.sideToMove == Color.WHITE

        for (move in moves) {
            if (whiteToMove) {
                if (sb.isNotEmpty()) sb.append(' ')
                sb.append(moveNumber).append(". ")
            } else if (sb.isEmpty()) {
                // Game started with Black to move: PGN writes "N. .." before the black move.
                sb.append(moveNumber).append(". .. ")
            } else {
                sb.append(' ')
            }
            sb.append(san(pos, move))
            pos = RuleEngine.applyMove(pos, move)
            if (!whiteToMove) moveNumber++
            whiteToMove = !whiteToMove
        }

        return sb.toString().replace(Regex("\\s+"), " ").trim() + " " + result
    }

    /**
     * PGN with the standard header tags the reference's history screen implies:
     * event/date/players/result, followed by the movetext.
     */
    fun pgnWithHeaders(
        start: Position,
        moves: List<Move>,
        whiteName: String,
        blackName: String,
        result: String,
        utcDate: String,
        timeControl: String,
        termination: String
    ): String {
        val sb = StringBuilder()
        sb.append("[Event \"Local 2 player match\"]\n")
        sb.append("[Site \"?\"]\n")
        sb.append("[Date \"").append(utcDate).append("\"]\n")
        sb.append("[White \"").append(escape(whiteName)).append("\"]\n")
        sb.append("[Black \"").append(escape(blackName)).append("\"]\n")
        sb.append("[Result \"").append(result).append("\"]\n")
        sb.append("[TimeControl \"").append(escape(timeControl)).append("\"]\n")
        sb.append("[Termination \"").append(escape(termination)).append("\"]\n")
        sb.append('\n')
        sb.append(pgn(start, moves, result))
        sb.append('\n')
        return sb.toString()
    }

    private fun escape(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"")
}
