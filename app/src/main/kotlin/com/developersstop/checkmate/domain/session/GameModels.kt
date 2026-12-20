package com.developersstop.checkmate.domain.session

import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Move

/** Whether the session is playable, over, or being replayed. */
enum class MatchPhase {
    /** Moves may be played. */
    ACTIVE,

    /** Decided; the result modal is showing or has been dismissed. */
    FINISHED,

    /** Stepping through stored positions. Moves are rejected. */
    REVIEW
}

/** Final result classification, matching the reference's history `outcome` strings. */
enum class MatchOutcome(val label: String) {
    WHITE_WON("White Won"),
    BLACK_WON("Black Won"),
    DRAW("Draw");

    companion object {
        fun fromLabel(label: String?): MatchOutcome = when (label) {
            "White Won" -> WHITE_WON
            "Black Won" -> BLACK_WON
            "Draw" -> DRAW
            else -> DRAW
        }
    }
}

/** Why the match ended, matching the reference's history `reason` strings where they existed. */
enum class EndReason(val label: String) {
    CHECKMATE("Checkmate"),
    STALEMATE("Stalemate"),
    TIMEOUT("Timeout"),
    RESIGNATION("Resignation"),
    AGREEMENT("Agreement"),
    INSUFFICIENT_MATERIAL("Insufficient Material"),

    /** Added: the reference's Rules screen advertised this rule but never implemented it. */
    FIFTY_MOVE("50-Move Rule"),

    /** Added: likewise advertised and unimplemented in the reference. */
    THREEFOLD_REPETITION("3-Fold Repetition");

    companion object {
        fun fromLabel(label: String?): EndReason = entries.firstOrNull { it.label == label } ?: CHECKMATE
    }
}

/** A decided match, ready to write into history and to show in the modal. */
data class MatchResult(
    val outcome: MatchOutcome,
    val reason: EndReason,
    /** Human subtitle under the modal title, e.g. "Player 1 (White) wins by checkmate". */
    val subtitle: String,
    val moveCount: Int,
    /** Formatted remaining time for the winner, or "Unlimited". */
    val timeRemainingText: String,
    /** PGN result token: `1-0`, `0-1` or `1/2-1/2`. */
    val pgnResult: String
)

/**
 * One entry on the move list.
 *
 * [san] is precomputed at commit time rather than derived during composition, because SAN needs
 * the position *before* the move plus a scan for disambiguation rivals; recomputing that per frame
 * for a 100-move list would be wasteful.
 */
data class MoveRecord(
    val move: Move,
    val san: String,
    val side: Color,
    /** 1-based full-move number, so White and Black share a row. */
    val moveNumber: Int,
    /** Ply index, 0-based; equals the index into the position list minus one. */
    val ply: Int
)

/** One row of the two-column move list. */
data class MoveListRow(
    val moveNumber: Int,
    val whiteSan: String?,
    val blackSan: String?,
    val whitePly: Int?,
    val blackPly: Int?
)

/**
 * A move awaiting the player's confirm tap.
 *
 * Exists only while the "Move confirmation" setting is on, mirroring the reference's `pendingMove`.
 * The board highlights the destination and a bar offers Cancel/Confirm.
 */
data class PendingMove(val move: Move)

/** Where review mode should return when exited (decision D6). */
enum class ReviewEntry {
    /** From the game-over modal of the match just finished. */
    GAME_OVER_MODAL,

    /** From a history record. */
    HISTORY,

    /** From the in-game review controls. */
    GAME_SCREEN
}

/** Selection/legality state for the board. */
data class SelectionState(
    val selectedSquare: Int? = null,
    val legalTargets: List<Move> = emptyList()
)

/**
 * A saved Undo point.
 *
 * Includes the clock so Undo can restore time as well as the board — the reference's `undoMove`
 * rolled back the position but left the mover's spent seconds burned, which is decision D2's fix.
 */
data class UndoEntry(
    val position: com.developersstop.checkmate.engine.Position,
    val capturedByWhite: MutableList<Int>,
    val capturedByBlack: MutableList<Int>,
    val lastMove: Move?,
    val clock: com.developersstop.checkmate.domain.ClockSnapshot,
    /** How many move records existed at commit time, so Undo trims exactly that many. */
    val moveRecordCount: Int
)

/**
 * What a tap or a confirmed move did, so the ViewModel can choose sound, haptics and dialogs
 * without inspecting internal state.
 */
sealed interface TapOutcome {
    /** Rejected: not playable, under review, or an irrelevant square. */
    object Ignored : TapOutcome

    /** A piece is now selected and [legalTargets] should be drawn as dots or rings. */
    data class Selected(val square: Int, val legalTargets: List<Move>) : TapOutcome

    /** The selected piece was tapped again. */
    object Deselected : TapOutcome

    /** An empty or enemy-occupied square was tapped with no legal move there. */
    object ClearedSelection : TapOutcome

    /** Move confirmation is on and the move is waiting in the confirm bar. */
    data class AwaitingConfirmation(val move: Move) : TapOutcome

    /**
     * The move needs a promotion piece before it can be played. [choices] is the set of pieces
     * actually legal on that square, so the picker cannot offer an impossible option.
     */
    data class AwaitingPromotion(val move: Move, val choices: List<com.developersstop.checkmate.engine.PieceType>) : TapOutcome

    /** Move played cleanly. [captured] drives the capture sound and heavier haptic. */
    data class Played(val move: Move, val captured: Boolean) : TapOutcome

    /** Move played and it put the opponent's king under attack. */
    data class InCheck(val move: Move) : TapOutcome

    /** Promotion played after the picker resolved the piece. */
    data class Promoted(val move: Move, val captured: Boolean) : TapOutcome

    /** Checkmate. [winner] took the game. */
    data class Mated(val winner: Color, val move: Move) : TapOutcome

    /** Match drawn for [reason]. */
    data class Drew(val reason: EndReason, val move: Move?) : TapOutcome

    /** A clock hit zero. [winner] is the side still on time, null when the position could not mate. */
    data class TimedOut(val winner: Color?) : TapOutcome
}

/** Result of an Undo attempt. */
sealed interface UndoOutcome {
    object NotAvailable : UndoOutcome
    data class Restored(val sideToMove: Color, val moveCount: Int) : UndoOutcome
}
