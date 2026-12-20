package com.developersstop.checkmate.engine

/**
 * Which castling rights are still available.
 *
 * Immutable so a rights object can be stored inside a [Position] snapshot without copying
 * defensively — the reference used a mutable object plus manual field resets, which is a
 * common source of undo bugs.
 *
 * Mirrors the reference's `castling: { wK: true, wQ: true, bK: true, bQ: true }`.
 */
data class CastlingRights(
    val whiteKingside: Boolean = true,
    val whiteQueenside: Boolean = true,
    val blackKingside: Boolean = true,
    val blackQueenside: Boolean = true
) {
    /** True if [color] may still castle on [wing]. */
    operator fun contains(wing: CastleWing): Boolean = when (wing) {
        CastleWing.WHITE_KINGSIDE -> whiteKingside
        CastleWing.WHITE_QUEENSIDE -> whiteQueenside
        CastleWing.BLACK_KINGSIDE -> blackKingside
        CastleWing.BLACK_QUEENSIDE -> blackQueenside
    }

    fun allows(color: Color, wing: Wing): Boolean = when (color) {
        Color.WHITE -> if (wing == Wing.KINGSIDE) whiteKingside else whiteQueenside
        Color.BLACK -> if (wing == Wing.KINGSIDE) blackKingside else blackQueenside
    }

    /** Clear the single right named by [wing]. */
    fun revoked(wing: CastleWing): CastlingRights = when (wing) {
        CastleWing.WHITE_KINGSIDE -> copy(whiteKingside = false)
        CastleWing.WHITE_QUEENSIDE -> copy(whiteQueenside = false)
        CastleWing.BLACK_KINGSIDE -> copy(blackKingside = false)
        CastleWing.BLACK_QUEENSIDE -> copy(blackQueenside = false)
    }

    /** Clear both rights for one colour — used when that colour's king moves. */
    fun revokedFor(color: Color): CastlingRights = when (color) {
        Color.WHITE -> copy(whiteKingside = false, whiteQueenside = false)
        Color.BLACK -> copy(blackKingside = false, blackQueenside = false)
    }

    /** FEN field form, e.g. `KQkq`, or `-` when nothing remains. */
    fun toFen(): String {
        val sb = StringBuilder()
        if (whiteKingside) sb.append('K')
        if (whiteQueenside) sb.append('Q')
        if (blackKingside) sb.append('k')
        if (blackQueenside) sb.append('q')
        return if (sb.isEmpty()) "-" else sb.toString()
    }

    companion object {
        /** All four rights active, as at the start of a game. */
        val ALL = CastlingRights()

        /** No rights at all. */
        val NONE = CastlingRights(false, false, false, false)

        fun fromFen(field: String): CastlingRights {
            if (field == "-") return NONE
            return CastlingRights(
                whiteKingside = 'K' in field,
                whiteQueenside = 'Q' in field,
                blackKingside = 'k' in field,
                blackQueenside = 'q' in field
            )
        }
    }
}

/** Left or right side of the board, colour-agnostic. */
enum class Wing { KINGSIDE, QUEENSIDE }

/** One of the four individual castling rights. */
enum class CastleWing {
    WHITE_KINGSIDE,
    WHITE_QUEENSIDE,
    BLACK_KINGSIDE,
    BLACK_QUEENSIDE;

    companion object {
        fun of(color: Color, wing: Wing): CastleWing = when (color) {
            Color.WHITE -> if (wing == Wing.KINGSIDE) WHITE_KINGSIDE else WHITE_QUEENSIDE
            Color.BLACK -> if (wing == Wing.KINGSIDE) BLACK_KINGSIDE else BLACK_QUEENSIDE
        }
    }
}
