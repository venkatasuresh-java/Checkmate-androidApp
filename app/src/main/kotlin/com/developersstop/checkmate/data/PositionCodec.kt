package com.developersstop.checkmate.data

import com.developersstop.checkmate.engine.CastlingRights
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.MoveSpecial
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.engine.PieceType
import com.developersstop.checkmate.engine.Position
import com.developersstop.checkmate.engine.Square

/**
 * Compact text encoding for positions and moves, used by both Room rows and the saved-game blob.
 *
 * Why a codec exists at all: the reference persisted `snapshots` as nested JSON arrays of 64
 * strings, roughly four times the size needed and — more importantly — dropping castling rights
 * and the en-passant target. A resumed game could therefore be *drawn* but not legally continued.
 * This encoding stores complete positions so resume, review and replay are exact.
 *
 * ## Position format
 *
 * Fields are delimited by `:` with the board last, so nothing depends on field widths:
 *
 * ```
 *   w:KQkq:e4:3:27:rnbqkbnr/pppp.../RNBQKBNR
 *   ^  ^     ^  ^ ^  ^
 *   |  |     |  | |  board: 64 chars, '.' empty, otherwise a FEN letter
 *   |  |     |  | fullmove number
 *   |  |     |  halfmove clock
 *   |  |     en-passant square, "--" when there is none
 *   |  castling rights in FEN form ("-" when none)
 *   side to move, 'w' or 'b'
 * ```
 *
 * The board uses `/` between ranks purely to look like FEN when read in a debugger or a database
 * export; the parser does not rely on it, it only requires 64 non-`/` piece characters.
 *
 * A 60-move game encodes to about 5 KB. The reference's 30-game history cap therefore costs well
 * under 200 KB total, comfortably inside a single Room text column.
 *
 * Every decode is total: malformed input yields null or a truncated list rather than an exception,
 * because a corrupt row must not crash the history screen.
 */
object PositionCodec {

    private const val FIELD_SEPARATOR = ':'

    /** Joins ranks inside one position's board field *and* joins positions inside a game. */
    private const val GAME_SEPARATOR = '/'
    private const val NO_EN_PASSANT = "--"

    /** Separates encoded moves and encoded SAN labels. Neither can appear inside either value. */
    private const val MOVE_SEPARATOR = ";"

    // ── Positions ──────────────────────────────────────────────────────────────────

    /** Encode one position. */
    fun encode(pos: Position): String = buildString(96) {
        append(pos.sideToMove.fenChar)
        append(FIELD_SEPARATOR)
        append(pos.castling.toFen())
        append(FIELD_SEPARATOR)
        append(if (pos.enPassantTarget == Square.NONE) NO_EN_PASSANT else Square.algebraic(pos.enPassantTarget))
        append(FIELD_SEPARATOR)
        append(pos.halfmoveClock)
        append(FIELD_SEPARATOR)
        append(pos.fullmoveNumber)
        append(FIELD_SEPARATOR)
        append(boardToString(pos.board))
    }

    /** Decode one position, or null when the text is malformed. */
    fun decode(text: String?): Position? {
        if (text.isNullOrBlank()) return null

        // Six fields, the last of which may itself contain no separator, so limit the split count.
        val fields = text.split(FIELD_SEPARATOR, limit = 6)
        if (fields.size != 6) return null

        val side = when (fields[0]) {
            "w" -> Color.WHITE
            "b" -> Color.BLACK
            else -> return null
        }

        val epField = fields[2]
        val enPassant = if (epField == NO_EN_PASSANT) {
            Square.NONE
        } else {
            val parsed = Square.parse(epField)
            if (parsed == Square.NONE) return null
            parsed
        }

        val halfmove = fields[3].toIntOrNull() ?: return null
        val fullmove = fields[4].toIntOrNull() ?: return null

        val board = boardFromString(fields[5]) ?: return null

        return Position(
            board = board,
            sideToMove = side,
            castling = CastlingRights.fromFen(fields[1]),
            enPassantTarget = enPassant,
            halfmoveClock = halfmove.coerceAtLeast(0),
            fullmoveNumber = fullmove.coerceAtLeast(1)
        )
    }

    /** 64 characters plus `/` every 8, FEN-shaped for human reading. */
    private fun boardToString(board: IntArray): String = buildString(72) {
        for (row in 0 until 8) {
            if (row > 0) append('/')
            for (col in 0 until 8) {
                val piece = board[Square.index(row, col)]
                if (piece == Piece.EMPTY) {
                    append('.')
                } else {
                    val letter = Piece.typeOf(piece).fenChar
                    append(if (Piece.isWhite(piece)) letter.uppercaseChar() else letter)
                }
            }
        }
    }

    /** Inverse of [boardToString]; null when the text is not exactly 64 piece characters. */
    private fun boardFromString(text: String): IntArray? {
        if (text.length != Square.COUNT + 7) return null

        val board = IntArray(Square.COUNT) { Piece.EMPTY }
        var index = 0
        for (ch in text) {
            if (ch == '/') continue
            if (index >= Square.COUNT) return null
            if (ch == '.') {
                index++
                continue
            }
            val type = try {
                PieceType.fromFen(ch)
            } catch (_: IllegalArgumentException) {
                return null
            }
            board[index] = Piece.of(if (ch.isUpperCase()) Color.WHITE else Color.BLACK, type)
            index++
        }
        return if (index == Square.COUNT) board else null
    }

    // ── Whole games ────────────────────────────────────────────────────────────────

    /** Encode a game's position list. */
    fun encodePositions(positions: List<Position>): String =
        positions.joinToString(separator = GAME_SEPARATOR.toString()) { encode(it) }

    /**
     * Decode a game's position list.
     *
     * A position contains `/` itself (between ranks), so splitting naively on `/` would shatter it.
     * Instead the encoded string is split on `/` only where the following text begins a new
     * position header, detected as `w:` or `b:` at the head of a segment.
     */
    fun decodePositions(text: String?): List<Position> {
        if (text.isNullOrBlank()) return emptyList()

        val out = ArrayList<Position>(16)
        var searchFrom = 0
        while (searchFrom < text.length) {
            // A position always starts with "w:" or "b:". The next one starts at the first such
            // marker after the current position's closing board, which ends at the next
            // "w:"/"b:" occurrence that is preceded by '/' or string start.
            val start = nextPositionStart(text, searchFrom)
            if (start < 0) break
            val nextStart = nextPositionStart(text, start + 1)
            val raw = if (nextStart < 0) {
                text.substring(start)
            } else {
                // Drop the single '/' that joins the two positions.
                text.substring(start, nextStart - 1)
            }
            val decoded = decode(raw)
            if (decoded == null) break
            out.add(decoded)
            searchFrom = if (nextStart < 0) text.length else nextStart
        }
        return out
    }

    /**
     * Index of the next `w:` or `b:` that begins a position header — i.e. one at the very start of
     * the string or immediately after a `/` that joins two positions.
     *
     * A `/` inside a board is followed by a rank, which can legitimately start with a pawn letter,
     * so the leading-boundary test is what keeps this from mistaking a rank for a new header.
     */
    private fun nextPositionStart(text: String, from: Int): Int {
        var i = from
        while (i < text.length) {
            val boundary = i == 0 || text[i - 1] == '/'
            if (boundary && (text[i] == 'w' || text[i] == 'b') && i + 1 < text.length && text[i + 1] == FIELD_SEPARATOR) {
                return i
            }
            i++
        }
        return -1
    }

    // ── Moves ──────────────────────────────────────────────────────────────────────

    /**
     * Encode a move list as `;`-separated six-character tokens.
     *
     * Squares are two lowercase hex digits of the index. Worked example: `e2` is index 52 = `34`,
     * `e4` is index 36 = `24`, `Nf3` from `g1` is index 62 = `3e` to index 45 = `2d`, and
     * White's kingside castling is `e1` index 60 = `3c` to `g1` index 62 = `3e` with
     * `CASTLE_KINGSIDE` at ordinal 3:
     *
     * ```
     *   342400;3e2d00;3c3e30
     *   ^^ ^^ ^ ^
     *   |  |  | promotion PieceType ordinal (PAWN 0 .. KING 5)
     *   |  |  MoveSpecial ordinal (NONE 0, DOUBLE_PAWN 1, EN_PASSANT 2,
     *   |  |                CASTLE_KINGSIDE 3, CASTLE_QUEENSIDE 4, PROMOTION 5)
     *   |  destination index in hex
     *   origin index in hex
     * ```
     *
     * The moving piece and the captured piece are not stored: both are recoverable by reading the
     * position the move is applied to, and history rows always have that position available.
     * SAN lives in its own column, see [encodeSans], because it can contain `x`, `+`, `#`, `=` and
     * `-`, which would complicate a fixed-width numeric field for no benefit.
     */
    fun encodeMoves(moves: List<Move>): String =
        moves.joinToString(separator = MOVE_SEPARATOR) { move ->
            val fromHex = move.from.toString(16).padStart(2, '0')
            val toHex = move.to.toString(16).padStart(2, '0')
            "$fromHex$toHex${move.special.ordinal}${move.promotion.ordinal}"
        }

    /** Decode a move list produced by [encodeMoves]. Silently skips unreadable tokens. */
    fun decodeMoves(text: String?): List<Move> {
        if (text.isNullOrBlank()) return emptyList()

        val out = ArrayList<Move>(16)
        val tokens: List<String> = text.split(MOVE_SEPARATOR)
        for (token: String in tokens) {
            if (token.length != 6) continue

            val from: Int = token.substring(0, 2).toIntOrNull(radix = 16) ?: continue
            val to: Int = token.substring(2, 4).toIntOrNull(radix = 16) ?: continue
            val specialIndex: Int = token[4].digitToIntOrNull() ?: continue
            val promotionIndex: Int = token[5].digitToIntOrNull() ?: continue

            if (from !in 0 until Square.COUNT || to !in 0 until Square.COUNT) continue

            out.add(
                Move(
                    from = from,
                    to = to,
                    special = MoveSpecial.entries.getOrNull(specialIndex) ?: MoveSpecial.NONE,
                    promotion = PieceType.entries.getOrNull(promotionIndex) ?: PieceType.QUEEN
                )
            )
        }
        return out
    }

    /**
     * Encode the SAN labels as a `;`-separated string.
     *
     * SAN cannot contain `;`, so this needs no escaping. Labels are stored rather than
     * regenerated on read because notation depends on the position *before* each move plus a scan
     * for disambiguation rivals — recomputing that for a 120-ply replay is pure waste when the
     * answer is already known.
     */
    fun encodeSans(sans: List<String>): String = sans.joinToString(separator = MOVE_SEPARATOR)

    /** Decode SAN labels produced by [encodeSans]. */
    fun decodeSans(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        return text.split(MOVE_SEPARATOR)
    }

    /**
     * Zip positions, moves and SAN labels into per-ply records for replay.
     *
     * Lengths are taken from the shortest input: a row written by an older version, or one truncated
     * by a storage failure, must degrade to a shorter replay rather than throw.
     */
    fun combine(
        positions: List<Position>,
        moves: List<Move>,
        sans: List<String>
    ): List<ReplayPly> {
        val plyCount = minOf(positions.size, moves.size, sans.size)
        val out = ArrayList<ReplayPly>(plyCount)
        for (index in 0 until plyCount) {
            out.add(ReplayPly(position = positions[index], move = moves[index], san = sans[index]))
        }
        return out
    }

    /** One ply of a stored game: the position at that point, the move that produced it, its label. */
    data class ReplayPly(
        val position: Position,
        val move: Move,
        val san: String
    )
}
