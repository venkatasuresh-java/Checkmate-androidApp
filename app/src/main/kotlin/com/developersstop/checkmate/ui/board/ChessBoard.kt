package com.developersstop.checkmate.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.engine.Color as EngineColor
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.Square
import com.developersstop.checkmate.ui.adaptive.boardSideFor
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.BoardPalette
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * The chessboard: a square canvas with coordinate rails outside it, highlight overlays, piece glyphs
 * and an accessibility grid stacked on top of each other.
 *
 * Mirrors the reference's
 * ```
 * .board-frame { aspect-ratio: 1/1; grid-template-columns: 14px 1fr 14px; grid-template-rows: 14px 1fr 14px }
 * .board-grid  { border-radius: 4px; overflow: hidden; border: 1.5px solid var(--border-subtle) }
 * ```
 * as a [BoxWithConstraints] measuring the space the caller gave it: the board is the square left over
 * after the two 14dp rails on each axis are subtracted, locked 1:1 with `Modifier.size(boardSide)` so
 * the canvas, the hit tester and the rails all read the same number. Total width is therefore
 * `boardSize + 2 × coordRail`, as the frame's grid implies. The reference's `max-width: 368px` cap on
 * `.board-frame` is deliberately not reproduced: capping here would fight a screen that wants a wider
 * board, and sizing is the caller's decision (`Modifier.fillMaxWidth()` from the game screen).
 *
 * Layers, bottom to top, reproducing the reference's DOM order:
 * 1. [BoardCanvas] — square colours, `.last-move` / `.selected` / `.in-check` highlights, legal hints,
 *    the 1.5dp border.
 * 2. [PieceLayer] — Unicode glyphs with the `.piece-white` / `.piece-black` shadow treatment.
 * 3. [BoardAccessibilityGrid] — 64 transparent semantics nodes, one per square.
 * 4. [CoordinateRails] — the a–h / 8–1 labels in the four 14dp lanes around the board.
 *
 * Taps: `pointerInput(flipped, interactive)` + `detectTapGestures` on the board box, translated to an
 * engine index by [engineIndexForPixel] and delivered only while [interactive]. The semantics nodes
 * carry no pointer input, so touches fall through them to this detector while TalkBack can still
 * activate a square through its own action.
 *
 * @param board 64 engine piece codes, index 0 = a8 … 63 = h1 (row 0 = rank 8), exactly as
 *   `Position.board` stores them.
 * @param flipped true draws rank 1 / file h at the top-left — the reference's `flipBoard()` and its
 *   auto-flip-for-black behaviour.
 * @param selectedSquare the square the player has picked up, or null.
 * @param legalTargets legal moves from [selectedSquare]; destinations get a hint when
 *   [showLegalMoves] is set and a count in the accessibility pass.
 * @param lastMove its `from` and `to` squares get the `.last-move` tint, or null for none.
 * @param checkSquare the checked king's square, or null; painted with the `.in-check` radial gradient
 *   plus the `.check-target-ring` marker.
 * @param showLegalMoves the user's legal-move hint setting (`settings.legalMoves`).
 * @param pendingTargetSquare destination of a move awaiting confirmation. Drawn exactly like
 *   [selectedSquare] because the reference gave both `.square.selected`.
 * @param interactive gates taps and the accessibility click actions; false in review mode.
 * @param onSquareTap engine index of the tapped (or screen-reader-activated) square.
 */
@Composable
fun ChessBoard(
    board: IntArray,
    flipped: Boolean,
    selectedSquare: Int?,
    legalTargets: List<Move>,
    lastMove: Move?,
    checkSquare: Int?,
    showLegalMoves: Boolean,
    pendingTargetSquare: Int?,
    interactive: Boolean,
    onSquareTap: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette: BoardPalette = CheckmateTheme.palette
    val rail: Dp = CheckmateTheme.spacing.coordRail
    val density = LocalDensity.current
    val geometry = remember(flipped) { BoardGeometry(flipped) }
    val legalIndex = rememberLegalTargetIndex(legalTargets)

    BoxWithConstraints(modifier = modifier) {
        // Board side = frame minus the two rails per axis. `minOf` guards a host that is wider than
        // tall (and a bounded maxWidth with an unbounded maxHeight, which is what a Column gives);
        // both axes unbounded means there is no square to draw, so fall back to 0 rather than crash.
        //
        // The rule lives in [boardSideFor] rather than inline here for one reason: it is the number
        // that decides whether a square clears the 48dp touch target, and inline inside a
        // BoxWithConstraints it is only observable on a device. Extracted, the landscape window the
        // Firebase Robo run measured can be asserted in a host-side test instead.
        val window = CheckmateTheme.window
        val boardSide: Dp = boardSideFor(
            maxWidth = maxWidth,
            maxHeight = maxHeight,
            rail = rail,
            band = window.widthBand
        )
        val boardSidePx = with(density) { boardSide.toPx() }

        // The frame is sized explicitly rather than left to wrap its children: a Box whose only
        // children use matchParentSize() measures 0x0, which would collapse the board. Sizing it to
        // boardSide + 2 rails is what makes total width = boardSize + 2 × coordRail, exactly as the
        // reference's grid-template-columns implied, and the rails then derive their own px thickness
        // out of this box instead of being told it.
        Box(modifier = Modifier.size(boardSide + rail * 2)) {
            // The board itself — 1:1, clipped to the 4dp corner radius, border stroked from inside.
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(boardSide)
                    .clip(AppShape.Board)
                    .pointerInput(flipped, interactive) {
                        if (!interactive) return@pointerInput
                        detectTapGestures { position ->
                            // `size` is PointerScope's live px size of this box, so hit testing
                            // stays correct after a rotation or a resize without re-keying.
                            val engine = engineIndexForPixel(
                                x = position.x,
                                y = position.y,
                                boardSizePx = size.width.toFloat(),
                                flipped = geometry.flipped
                            )
                            if (engine != Square.NONE) onSquareTap(engine)
                        }
                    }
            ) {
                BoardCanvas(
                    board = board,
                    geometry = geometry,
                    palette = palette,
                    selectedSquare = selectedSquare,
                    pendingTargetSquare = pendingTargetSquare,
                    lastMove = lastMove,
                    checkSquare = checkSquare,
                    legalTargets = legalIndex,
                    showLegalMoves = showLegalMoves,
                    boardSizePx = boardSidePx,
                    modifier = Modifier.fillMaxSize()
                )
                PieceLayer(
                    board = board,
                    geometry = geometry,
                    boardSizePx = boardSidePx,
                    modifier = Modifier.fillMaxSize(),
                    // The side drawn on the far half of the board is turned half a turn so it faces
                    // the player seated there, the way pieces are turned on a real board for the
                    // opponent across from you. Position, hit testing and every overlay stay
                    // untouched — this is presentation only.
                    rotateSide = farSideColor(flipped)
                )
                BoardAccessibilityGrid(
                    board = board,
                    geometry = geometry,
                    selectedSquare = selectedSquare,
                    pendingTargetSquare = pendingTargetSquare,
                    lastMove = lastMove,
                    checkSquare = checkSquare,
                    legalTargets = legalIndex,
                    interactive = interactive,
                    onSquareTap = onSquareTap,
                    modifier = Modifier.fillMaxSize()
                )
            }
            // Rails sit outside the 1:1 board, in the frame's four 14dp lanes.
            CoordinateRails(
                geometry = geometry,
                boardSizePx = boardSidePx,
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

/**
 * The board's own [Canvas]: every cell's square colour plus the highlight overlays, in the paint order
 * [overlaysForSquare] defines, then the 1.5dp border. Pieces are drawn by [PieceLayer], stacked above
 * this, and the accessibility grid above that.
 *
 * Kept private so [ChessBoard] is the single public entry point and the only place that decides layer
 * order.
 *
 * @param boardSizePx side of this canvas in px; every cell is `boardSizePx / 8`.
 */
@Composable
private fun BoardCanvas(
    board: IntArray,
    geometry: BoardGeometry,
    palette: BoardPalette,
    selectedSquare: Int?,
    pendingTargetSquare: Int?,
    lastMove: Move?,
    checkSquare: Int?,
    legalTargets: LegalTargetIndex,
    showLegalMoves: Boolean,
    boardSizePx: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val borderPx = with(density) { OverlayMetrics.BoardBorderWidth.toPx() }
    Canvas(modifier = modifier) {
        val cellPx = cellSize(boardSizePx)
        for (visualRow in 0 until BoardGeometry.CellsPerSide) {
            for (visualCol in 0 until BoardGeometry.CellsPerSide) {
                val engine = geometry.engineIndex(visualRow, visualCol)
                val origin = Offset(visualCol * cellPx, visualRow * cellPx)
                squareFill(palette, Square.rowOf(engine), Square.colOf(engine), origin, cellPx)
                applyOverlays(
                    overlays = overlaysForSquare(
                        engineIndex = engine,
                        board = board,
                        selectedSquare = selectedSquare,
                        pendingTargetSquare = pendingTargetSquare,
                        lastMove = lastMove,
                        checkSquare = checkSquare,
                        legalTargets = legalTargets,
                        showLegalMoves = showLegalMoves
                    ),
                    origin = origin,
                    cellPx = cellPx,
                    density = density
                )
            }
        }
        boardBorder(boardSizePx, borderPx)
    }
}
