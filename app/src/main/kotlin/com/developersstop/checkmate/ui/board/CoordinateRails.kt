package com.developersstop.checkmate.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppType

/**
 * Rank and file labels around the board: the reference's `.edge-col-top`, `.edge-col-bot`,
 * `.edge-row-left` and `.edge-row-right`.
 *
 * The frame it reproduces is
 * ```
 * .board-frame { aspect-ratio: 1/1; grid-template-columns: 14px 1fr 14px; grid-template-rows: 14px 1fr 14px }
 * ```
 * i.e. four fixed 14dp lanes ([com.developersstop.checkmate.ui.theme.AppSpacing.coordRail]) hugging a
 * square board. [ChessBoard] reserves those lanes and hands the resulting board side in as
 * [boardSizePx]; this layer is sized to the whole frame (board **plus** rails) and derives the rail
 * thickness back out of its own measured width — `railPx = (width − boardSizePx) / 2` — so the
 * labels cannot drift away from the columns and rows they name: one measurement drives both.
 *
 * Labels come from [BoardGeometry.fileLabel] / [BoardGeometry.rankLabel], the same flip-aware
 * mapping the cells use, so the order reverses on both axes when [BoardGeometry.flipped] is true.
 * The reference hard-coded `a b c d e f g h` and `8 7 6 5 4 3 2 1` in its markup and left them
 * untouched in `flipBoard()`, so a flipped board had `a` printed above the h1 square; unflipped
 * output here is identical to the reference, and flipped output finally matches the board.
 *
 * Type and colour are the reference's `.edge-* { font-size: 9.5px; font-weight: 600; color:
 * var(--text-muted) }`, i.e. [AppType.BoardCoord] and [AppColors.TextMuted].
 *
 * Drawn as text on a [Canvas] rather than as `Text` composables for two reasons: a Canvas carries no
 * semantics, so TalkBack is not asked to read 32 single characters on top of the 64 square nodes the
 * accessibility grid already provides; and the labels land on positions computed from the same cell
 * geometry as the board itself, which a `Row`/`Column` weight chain would only agree with by luck.
 *
 * @param geometry flip-aware mapping the board itself is drawn with.
 * @param boardSizePx side of the board canvas in px, as [ChessBoard] computed it.
 * @param modifier sizes this layer to the whole frame (board **plus** rails).
 */
@Composable
fun CoordinateRails(geometry: BoardGeometry, boardSizePx: Float, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val style = AppType.BoardCoord

    // Eight file letters and eight rank digits, measured once per flip rather than per frame. The
    // live [Density] is passed explicitly: TextMeasurer.measure defaults to Density(1f), which would
    // place these labels at one third of their intended size on a 3x screen.
    val fileLabels: List<TextLayoutResult> = remember(geometry.flipped, measurer, style, density) {
        (0 until BoardGeometry.CellsPerSide).map {
            measurer.measure(geometry.fileLabel(it), style, density = density)
        }
    }
    val rankLabels: List<TextLayoutResult> = remember(geometry.flipped, measurer, style, density) {
        (0 until BoardGeometry.CellsPerSide).map {
            measurer.measure(geometry.rankLabel(it), style, density = density)
        }
    }

    Canvas(modifier = modifier) {
        // Board side was fixed by the caller; the rails are whatever is left over on each side, so
        // they cannot drift out of the lane ChessBoard reserved. The frame is square, but each axis
        // is derived on its own so a non-square host still centres its own labels.
        val railX = ((size.width - boardSizePx) / 2f).coerceAtLeast(0f)
        val railY = ((size.height - boardSizePx) / 2f).coerceAtLeast(0f)
        val cellPx = cellSize(boardSizePx)
        val boardLeft = railX
        val boardRight = railX + boardSizePx
        val boardTop = railY
        val boardBottom = railY + boardSizePx

        // Top and bottom file rails: one letter, centred in its lane, under/over the same column.
        for (visualCol in 0 until BoardGeometry.CellsPerSide) {
            val layout = fileLabels[visualCol]
            val centerX = boardLeft + (visualCol + 0.5f) * cellPx
            val x = centerX - layout.size.width / 2f
            drawText(layout, color = AppColors.TextMuted, topLeft = Offset(x, (railY - layout.size.height) / 2f))
            drawText(
                layout,
                color = AppColors.TextMuted,
                topLeft = Offset(x, boardBottom + (railY - layout.size.height) / 2f)
            )
        }

        // Left and right rank rails: one digit, centred in its lane, beside the same row.
        for (visualRow in 0 until BoardGeometry.CellsPerSide) {
            val layout = rankLabels[visualRow]
            val centerY = boardTop + (visualRow + 0.5f) * cellPx
            val y = centerY - layout.size.height / 2f
            drawText(layout, color = AppColors.TextMuted, topLeft = Offset((railX - layout.size.width) / 2f, y))
            drawText(
                layout,
                color = AppColors.TextMuted,
                topLeft = Offset(boardRight + (railX - layout.size.width) / 2f, y)
            )
        }
    }
}
