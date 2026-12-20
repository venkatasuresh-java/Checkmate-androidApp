package com.developersstop.checkmate.ui.board

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.MoveSpecial
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.BoardPalette
import com.developersstop.checkmate.ui.theme.squareColor

/**
 * Every dimension the highlight rules use, transcribed from the reference CSS so each number appears
 * once. A fraction of a cell is a `const Float`; what the CSS wrote in px is a dp here, converted with
 * the caller's [Density].
 */
object OverlayMetrics {
    /** `.legal-dot { width: 26%; height: 26% }` */
    const val LegalDotFraction: Float = 0.26f

    /** `.legal-capture { inset: 8% }` — gap between the ring's outer edge and the cell edge. */
    const val LegalCaptureInsetFraction: Float = 0.08f

    /** `.square.in-check` — the `#ff5b5e 18%` plateau of the radial gradient. */
    const val CheckCoreStop: Float = 0.18f

    /** `.square.in-check` — the `#b91c22 92%` end of the ramp. */
    const val CheckEdgeStop: Float = 0.92f

    /** `.check-target-ring { width: 11px; height: 11px }` */
    val CheckRingDiameter = 11.dp

    /** `.check-target-ring { top: 3px; right: 3px }` — inset from the cell's top-right corner. */
    val CheckRingInset = 3.dp

    /** `.board-grid { border: 1.5px solid var(--border-subtle) }` */
    val BoardBorderWidth = AppShape.BoardBorderWidth
}

/** One highlight the reference drew as a class on a `.square` div, named after that class. */
enum class SquareOverlay {
    /** `.square.last-move` */ LastMove,

    /** `.square.selected` — used for `selectedSquare` *and* `pendingTargetSquare` */ Selected,

    /** `.square.in-check` — the radial gradient */ InCheck,

    /** `.check-target-ring` — the top-right marker, always paired with [InCheck] */ CheckTargetRing,

    /** `.legal-dot` — a legal destination that is empty */ LegalDot,

    /** `.legal-capture` — a legal destination that is occupied, or an en-passant square */ LegalCapture
}

/**
 * Which overlays apply to one square, in paint order. A pure function over exactly the inputs
 * `ChessBoard` receives, so `overlaysForSquare(36, board, …)` is assertable in plain JUnit with no
 * Compose, density or canvas.
 *
 * The order reproduces the reference's DOM order inside a `.square` (background, then `.in-check`,
 * then `.check-target-ring`, then the piece span, then `.legal-dot`/`.legal-capture`), with
 * `.last-move` under `.selected` because the latter carries `background … !important`.
 *
 * A legal hint is skipped when the destination is also the selected or pending square: the reference
 * only appended its hint `div` to squares it had not already marked `.selected`, and a 2.5dp accent
 * ring plus a capture ring on one cell reads as two conflicting states.
 */
fun overlaysForSquare(
    engineIndex: Int,
    board: IntArray,
    selectedSquare: Int?,
    pendingTargetSquare: Int?,
    lastMove: Move?,
    checkSquare: Int?,
    legalTargets: LegalTargetIndex,
    showLegalMoves: Boolean
): List<SquareOverlay> {
    val out = ArrayList<SquareOverlay>(4)
    if (lastMove != null && (lastMove.from == engineIndex || lastMove.to == engineIndex)) {
        out += SquareOverlay.LastMove
    }
    val isSelectedLike = engineIndex == selectedSquare || engineIndex == pendingTargetSquare
    if (isSelectedLike) out += SquareOverlay.Selected
    if (engineIndex == checkSquare) {
        out += SquareOverlay.InCheck
        out += SquareOverlay.CheckTargetRing
    }
    if (showLegalMoves && !isSelectedLike) {
        val target = legalTargets.representativeByIndex[engineIndex]
        if (target != null) out += legalHintKind(engineIndex, board, target)
    }
    return out
}

/**
 * `.legal-dot` vs `.legal-capture`, decided exactly as the reference decided it:
 * `piece || targetMove.special === 'enPassant' ? 'legal-capture' : 'legal-dot'`.
 *
 * En passant is the case where the destination square is empty yet a pawn is about to be removed from
 * the rank behind it, so the heavier ring is the honest hint. Occupancy is still tested even though a
 * freshly generated legal list implies it, so a stale [board] can never draw a quiet dot under a piece.
 */
fun legalHintKind(engineIndex: Int, board: IntArray, target: Move): SquareOverlay =
    if (board[engineIndex] != Piece.EMPTY || target.special == MoveSpecial.EN_PASSANT) {
        SquareOverlay.LegalCapture
    } else {
        SquareOverlay.LegalDot
    }

/**
 * Destination-indexed views of `legalTargets`, built once per list so the overlay pass and the
 * accessibility pass share one structure instead of each rescanning the list per cell.
 *
 * @property representativeByIndex one move per destination — a promotion generates four moves into the
 *   same square and any one of them answers "is this a capture?", which is all a hint needs.
 * @property countByIndex how many moves land on each destination; a promotion square gets 4.
 * @property total size of the original list, i.e. the choices available from the selected square.
 */
data class LegalTargetIndex(
    val representativeByIndex: Map<Int, Move>,
    val countByIndex: Map<Int, Int>,
    val total: Int
) {
    /** Legal moves landing on [engineIndex]; 0 when it is not a destination. */
    fun moveCountAt(engineIndex: Int): Int = countByIndex[engineIndex] ?: 0

    companion object {
        val Empty = LegalTargetIndex(emptyMap(), emptyMap(), 0)
    }
}

/** Memoised [LegalTargetIndex]; [LegalTargetIndex.Empty] for an empty list. */
@Composable
fun rememberLegalTargetIndex(legalTargets: List<Move>): LegalTargetIndex =
    remember(legalTargets) {
        if (legalTargets.isEmpty()) return@remember LegalTargetIndex.Empty
        val representative = HashMap<Int, Move>(legalTargets.size * 2)
        val counts = HashMap<Int, Int>(legalTargets.size * 2)
        for (move in legalTargets) {
            if (!representative.containsKey(move.to)) representative[move.to] = move
            counts[move.to] = (counts[move.to] ?: 0) + 1
        }
        LegalTargetIndex(representative, counts, legalTargets.size)
    }

/*
 * The drawing half: one DrawScope helper per CSS selector, so a rule can also be reused by a preview
 * outside the board. Each takes the cell's top-left corner in canvas px plus the cell side in px, and
 * every stroke is pulled half its own width inside that box — what CSS `inset` and
 * `box-shadow: inset` mean — so nothing bleeds into a neighbour and no per-cell clip is needed.
 */

/** `.square.light` / `.square.dark`: [BoardPalette.squareColor], i.e. `(engineRow + engineCol) % 2`. */
fun DrawScope.squareFill(palette: BoardPalette, engineRow: Int, engineCol: Int, origin: Offset, cellPx: Float) {
    drawRect(color = palette.squareColor(engineRow, engineCol), topLeft = origin, size = Size(cellPx, cellPx))
}

/** `.square.last-move { background-color: rgba(16,201,107,0.25) }` */
fun DrawScope.lastMoveFill(origin: Offset, cellPx: Float) {
    drawRect(color = AppColors.LastMoveTint, topLeft = origin, size = Size(cellPx, cellPx))
}

/**
 * `.square.selected { background: … !important; box-shadow: inset 0 0 0 2.5px var(--accent) }` —
 * [AppColors.SelectedTint] fill plus a 2.5dp [AppColors.Accent] border lying inside the cell.
 */
fun DrawScope.selectedOverlay(origin: Offset, cellPx: Float, density: Density) {
    drawRect(color = AppColors.SelectedTint, topLeft = origin, size = Size(cellPx, cellPx))
    val ringPx = with(density) { AppShape.SelectedRingWidth.toPx() }
    drawRect(
        color = AppColors.Accent,
        topLeft = origin + Offset(ringPx / 2f, ringPx / 2f),
        size = Size(cellPx - ringPx, cellPx - ringPx),
        style = Stroke(width = ringPx)
    )
}

/**
 * `.square.in-check { background: radial-gradient(circle, #ff5b5e 18%, #b91c22 92%) }`. A CSS `circle`
 * gradient reaches the farthest corner, so the cell's corners land on the ramp's last colour: lay a
 * flat [AppColors.CheckEdge] square first, then paint the inscribed disc with a radial brush stopped at
 * [OverlayMetrics.CheckCoreStop] and [OverlayMetrics.CheckEdgeStop]. Both fills stay inside the cell.
 */
fun DrawScope.checkGradient(origin: Offset, cellPx: Float) {
    val center = origin + Offset(cellPx / 2f, cellPx / 2f)
    val radius = cellPx / 2f
    drawRect(color = AppColors.CheckEdge, topLeft = origin, size = Size(cellPx, cellPx))
    drawCircle(
        // Brush.radialGradient accepts either vararg `Pair<Float, Color>` stops or a plain
        // `List<Color>`; the CSS stops are exact percentages, so they go in as stops. `center` is the
        // cell's centre Offset and `radius` is already px (cellPx / 2f), which is what the overload
        // requires.
        brush = Brush.radialGradient(
            0f to AppColors.CheckCore,
            OverlayMetrics.CheckCoreStop to AppColors.CheckCore,
            OverlayMetrics.CheckEdgeStop to AppColors.CheckEdge,
            1f to AppColors.CheckEdge,
            center = center,
            radius = radius
        ),
        radius = radius,
        center = center
    )
}

/**
 * `.check-target-ring` — an 11dp disc 3dp in from the cell's top-right corner, filled
 * [AppColors.CheckRingFill] and outlined in [AppColors.CheckRingStroke] with the CSS `border: 1.5px`.
 * The stroke path sits half a stroke inside the disc's edge, so the ring's outer diameter is 11dp
 * exactly and it stays within the cell.
 */
fun DrawScope.checkTargetRing(origin: Offset, cellPx: Float, density: Density) {
    val insetPx = with(density) { OverlayMetrics.CheckRingInset.toPx() }
    val strokePx = with(density) { OverlayMetrics.BoardBorderWidth.toPx() }
    val outerRadius = with(density) { OverlayMetrics.CheckRingDiameter.toPx() } / 2f
    val pathRadius = (outerRadius - strokePx / 2f).coerceAtLeast(0f)
    val center = origin + Offset(cellPx - insetPx - outerRadius, insetPx + outerRadius)
    drawCircle(color = AppColors.CheckRingFill, radius = pathRadius, center = center)
    drawCircle(color = AppColors.CheckRingStroke, radius = pathRadius, center = center, style = Stroke(width = strokePx))
}

/** `.legal-dot` — a circle 26% of the cell side, dead centre. */
fun DrawScope.legalDot(origin: Offset, cellPx: Float) {
    drawCircle(
        color = AppColors.LegalDot,
        radius = cellPx * OverlayMetrics.LegalDotFraction / 2f,
        center = origin + Offset(cellPx / 2f, cellPx / 2f)
    )
}

/**
 * `.legal-capture { inset: 8%; border: 2.5px solid rgba(12,22,16,0.42) }` — an open ring around a
 * capturable piece or an en-passant square. `inset` sizes the border box, so the ring's outer radius is
 * `cell/2 − inset` and the stroke path is pulled half its own width inward from there.
 */
fun DrawScope.legalCaptureRing(origin: Offset, cellPx: Float, density: Density) {
    val insetPx = cellPx * OverlayMetrics.LegalCaptureInsetFraction
    val strokePx = with(density) { AppShape.CaptureRingWidth.toPx() }
    drawCircle(
        color = AppColors.LegalCaptureRing,
        radius = (cellPx / 2f - insetPx - strokePx / 2f).coerceAtLeast(0f),
        center = origin + Offset(cellPx / 2f, cellPx / 2f),
        style = Stroke(width = strokePx)
    )
}

/** Paints one cell's [SquareOverlay] list in the order [overlaysForSquare] produced it. */
fun DrawScope.applyOverlays(overlays: List<SquareOverlay>, origin: Offset, cellPx: Float, density: Density) {
    for (overlay in overlays) {
        when (overlay) {
            SquareOverlay.LastMove -> lastMoveFill(origin, cellPx)
            SquareOverlay.Selected -> selectedOverlay(origin, cellPx, density)
            SquareOverlay.InCheck -> checkGradient(origin, cellPx)
            SquareOverlay.CheckTargetRing -> checkTargetRing(origin, cellPx, density)
            SquareOverlay.LegalDot -> legalDot(origin, cellPx)
            SquareOverlay.LegalCapture -> legalCaptureRing(origin, cellPx, density)
        }
    }
}

/**
 * `.board-grid { border: 1.5px solid var(--border-subtle) }`, stroked once across the whole canvas and
 * inset by half the stroke so the clip does not cut the border in half. The rounded corners come from
 * `Modifier.clip(AppShape.Board)` on the board box, mirroring `border-radius: 4px; overflow: hidden`.
 */
fun DrawScope.boardBorder(boardSizePx: Float, strokePx: Float) {
    drawRect(
        color = AppColors.BorderSubtle,
        topLeft = Offset(strokePx / 2f, strokePx / 2f),
        size = Size(boardSizePx - strokePx, boardSizePx - strokePx),
        style = Stroke(width = strokePx)
    )
}
