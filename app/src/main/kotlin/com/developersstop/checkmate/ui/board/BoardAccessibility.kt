package com.developersstop.checkmate.ui.board

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.engine.Square

/**
 * What a single square wants TalkBack to say about it. A plain value object so the text rules are
 * unit-testable without Compose.
 */
data class SquareAccessibilityState(
    /** Holds the piece the player has picked up. */
    val isSelected: Boolean = false,

    /** Destination of a move awaiting confirmation (the confirm bar's square). */
    val isPending: Boolean = false,

    /** Part of the `from`/`to` of the move just played. */
    val isLastMove: Boolean = false,

    /** King square of the side in check. */
    val isInCheck: Boolean = false,

    /** How many legal moves from the selected piece land here. */
    val legalMoveCount: Int = 0
)

/**
 * Builds one square's announcement.
 *
 * An occupied square names the piece before the coordinate, because the piece is the news:
 * `"white pawn, e2"`, `"black king, g8, in check"`, `"white queen, d1, selected, 6 legal moves"`. An
 * empty square leads with the coordinate and gets `"empty"` after it, so a hint square still says
 * where it is: `"e4, empty"` or `"e4, empty, 3 legal moves"`.
 *
 * Colours and piece names come from the engine enums lowercased (`Color.WHITE` → "white",
 * `PieceType.KNIGHT` → "knight"), so a screen reader says the same words the board shows and no
 * glyph is announced — Unicode chess symbols are read as meaningless by most TalkBack voices.
 *
 * @param board engine piece codes, index 0 = a8 … 63 = h1.
 * @param engineIndex the square being described.
 */
fun squareContentDescription(
    board: IntArray,
    engineIndex: Int,
    state: SquareAccessibilityState
): String {
    val parts = ArrayList<String>(6)
    val code = board[engineIndex]
    if (code != Piece.EMPTY) {
        parts += Piece.colorOf(code).name.lowercase()
        parts += Piece.typeOf(code).name.lowercase()
        parts += Square.algebraic(engineIndex)
    } else {
        parts += Square.algebraic(engineIndex)
        parts += "empty"
    }
    if (state.isSelected) parts += "selected"
    if (state.isPending) parts += "awaiting confirmation"
    if (state.isInCheck) parts += "in check"
    if (state.isLastMove) parts += "last move"
    if (state.legalMoveCount > 0) parts += "${state.legalMoveCount} legal moves"
    return parts.joinToString(", ")
}

/** State for one square, resolved from the board's highlight inputs. */
fun squareAccessibilityState(
    engineIndex: Int,
    selectedSquare: Int?,
    pendingTargetSquare: Int?,
    lastMove: Move?,
    checkSquare: Int?,
    legalTargets: LegalTargetIndex
): SquareAccessibilityState = SquareAccessibilityState(
    isSelected = engineIndex == selectedSquare,
    isPending = engineIndex == pendingTargetSquare,
    isLastMove = lastMove != null && (lastMove.from == engineIndex || lastMove.to == engineIndex),
    isInCheck = engineIndex == checkSquare,
    legalMoveCount = legalTargets.moveCountAt(engineIndex)
)

/**
 * The accessibility layer of the board: 64 focusable nodes, one per visible square, each announcing
 * [squareContentDescription] and offering a TalkBack "double-tap to activate" action that calls
 * [onSquareTap] with that square's engine index.
 *
 * Visually transparent — it draws nothing. It is laid out with `Row`/`Column` weights rather than
 * canvas px, so node bounds track the drawn cells at any board size; the eight rows and columns are
 * walked in visual order (top-left to bottom-right), which means TalkBack's swipe order reads the
 * board the way it looks, including when flipped.
 *
 * The nodes sit above the canvas layers and deliberately carry no pointer input: taps still go to
 * [ChessBoard]'s own gesture detector, while screen-reader activation goes through the semantic
 * click action. `mergeDescendants = false` keeps each square its own node rather than letting a
 * surrounding clickable container swallow all 64 into one.
 *
 * @param geometry flip-aware mapping, so a node names the square it visually covers.
 * @param legalTargets result of [rememberLegalTargetIndex] for the selected piece.
 * @param interactive when false the click actions are omitted — matching [ChessBoard] ignoring taps
 *   — so a finished or review-only board cannot be activated; the nodes remain so the position can
 *   still be explored.
 */
@Composable
fun BoardAccessibilityGrid(
    board: IntArray,
    geometry: BoardGeometry,
    selectedSquare: Int?,
    pendingTargetSquare: Int?,
    lastMove: Move?,
    checkSquare: Int?,
    legalTargets: LegalTargetIndex,
    interactive: Boolean,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        for (visualRow in 0 until BoardGeometry.CellsPerSide) {
            Row(modifier = Modifier.weight(1f)) {
                for (visualCol in 0 until BoardGeometry.CellsPerSide) {
                    val engine = geometry.engineIndex(visualRow, visualCol)
                    val description = squareContentDescription(
                        board = board,
                        engineIndex = engine,
                        state = squareAccessibilityState(
                            engineIndex = engine,
                            selectedSquare = selectedSquare,
                            pendingTargetSquare = pendingTargetSquare,
                            lastMove = lastMove,
                            checkSquare = checkSquare,
                            legalTargets = legalTargets
                        )
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = false) {
                                contentDescription = description
                                if (interactive) {
                                    // The action lambda must return true: that is what tells
                                    // TalkBack the node handled it, instead of falling back to
                                    // synthesising a tap at the node's centre (which would fire
                                    // a second time through ChessBoard's gesture detector).
                                    onClick(label = "Move to ${Square.algebraic(engine)}") {
                                        onSquareTap(engine)
                                        true
                                    }
                                }
                            }
                    )
                }
            }
        }
    }
}
