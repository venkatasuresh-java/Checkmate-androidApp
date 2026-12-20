package com.developersstop.checkmate.ui.board

import com.developersstop.checkmate.engine.Square

/**
 * Coordinate bridge between the grid the player *sees* and the grid the engine *stores*.
 * Pure Kotlin — no Compose, no dp, no [androidx.compose.ui.unit.Density] — so the flip tables and
 * the hit-test maths are unit-testable with plain JUnit.
 *
 * ## Engine grid (see [Square])
 * ```
 * index = row * 8 + col
 * row 0 = rank 8   …   row 7 = rank 1
 * col 0 = file a   …   col 7 = file h
 * ```
 * so index `0` = a8 … index `63` = h1, exactly what [com.developersstop.checkmate.engine.Position.board]
 * stores in its `IntArray`.
 *
 * ## Visual grid
 * `visualRow 0` is the top row as drawn and `visualCol 0` the left column as drawn — the order
 * Compose walks cells in, the order the coordinate rails are labelled in and the order the
 * accessibility nodes are exposed in.
 *
 * ## Flip arithmetic
 * ```
 * flipped = false  (rank 8 at the top, white's pieces at the bottom)
 *     visualRow 0 → engine row 0 (rank 8)     visualCol 0 → engine col 0 (file a)
 *     identity on both axes.
 *
 * flipped = true   (rank 1 at the top-left, i.e. visual cell (0,0) is engine index 63 = h1)
 *     visualRow 0 → engine row 7 (rank 1)     visualCol 0 → engine col 7 (file h)
 *     engineRow = 7 - visualRow   and   engineCol = 7 - visualCol
 * ```
 * Both axes flip together, which is what the reference's
 * `const r = game.flipped ? 7 - rowIdx : rowIdx; const c = game.flipped ? 7 - colIdx : colIdx`
 * did. A useful consequence: cell parity is flip-invariant, because
 * `engineRow + engineCol = 14 - (visualRow + visualCol)` and 14 is even — so a square's
 * light/dark colour never needs its own flip branch and stays
 * `(engineRow + engineCol) % 2 == 0` ([Square.isLight]).
 *
 * ## px convention
 * Every px value is a *physical* px supplied by the caller (already converted from dp with
 * `LocalDensity`). The board canvas is exactly `boardSizePx` on a side and holds 8 equal cells, so
 * `cell = boardSizePx / 8` ([cellSize]). The reference measured its cells inside a 1.5px border;
 * here the border is stroked *on top* of the cell area instead, so a cell is a clean eighth of the
 * canvas and nothing anywhere else needs compensating. Rails live outside the canvas entirely, so
 * a tap offset never has rail px subtracted from it.
 */
class BoardGeometry(val flipped: Boolean) {

    /** Engine row for a visual row: identity, or `7 - visualRow` when flipped. */
    fun engineRow(visualRow: Int): Int = flip(visualRow, flipped)

    /** Engine col for a visual col: identity, or `7 - visualCol` when flipped. */
    fun engineCol(visualCol: Int): Int = flip(visualCol, flipped)

    /** Visual row an engine square is drawn on. Inverse of [engineRow]. */
    fun visualRow(engineIndex: Int): Int = flip(Square.rowOf(engineIndex), flipped)

    /** Visual col an engine square is drawn on. Inverse of [engineCol]. */
    fun visualCol(engineIndex: Int): Int = flip(Square.colOf(engineIndex), flipped)

    /** Engine index of the cell drawn at (`visualRow`, `visualCol`). */
    fun engineIndex(visualRow: Int, visualCol: Int): Int =
        visualToEngine(visualRow, visualCol, flipped)

    /** Visual (`row`, `col`) of an engine square — [Pair] first is the row. */
    fun visualOf(engineIndex: Int): Pair<Int, Int> = engineToVisual(engineIndex, flipped)

    /** True when the cell is a light square (`.square.light`), i.e. `(engineRow + engineCol) % 2 == 0`. */
    fun isLight(visualRow: Int, visualCol: Int): Boolean =
        Square.isLight(engineRow(visualRow), engineCol(visualCol))

    /** Side of one cell in px. `boardSizePx` is the canvas side, rails excluded. */
    fun cellSizePx(boardSizePx: Float): Float = cellSize(boardSizePx)

    /**
     * Maps a tap position inside the board canvas to an engine square, or [Square.NONE] when the
     * position is outside it.
     *
     * `x`/`y` are relative to the canvas top-left. Out-of-canvas positions — negative, at or beyond
     * the far edge, or `NaN`/`Infinite` from a synthetic event — return [Square.NONE] so the caller
     * ignores them instead of wrapping onto another row.
     *
     * @param boardSizePx canvas side in px, the same number the canvas was drawn at.
     */
    fun engineIndexAt(x: Float, y: Float, boardSizePx: Float): Int =
        engineIndexForPixel(x, y, boardSizePx, flipped)

    /**
     * File letter shown above/below visual column [visualCol]: `a`..`h` unflipped, `h`..`a`
     * flipped, so a label always names the square under it.
     *
     * The reference's rails were static markup (`<span>a</span>…<span>h</span>`), which is a bug
     * once `flipBoard()` ran: with the board flipped its top-left square is h1 while the top rail
     * still read `a`. Deriving the rails from the cell mapping fixes that and leaves unflipped
     * output identical to the reference's.
     */
    fun fileLabel(visualCol: Int): String = Square.fileChar(engineIndex(0, visualCol)).toString()

    /**
     * Rank digit shown left/right of visual row [visualRow]: `8`..`1` unflipped, `1`..`8` flipped.
     * Same rule as [fileLabel]; delegates to [Square.rankNumber].
     */
    fun rankLabel(visualRow: Int): String = Square.rankNumber(engineIndex(visualRow, 0)).toString()

    companion object {
        /** Cells per side of the board: `Square.COUNT / 8` = 8. */
        const val CellsPerSide: Int = Square.COUNT / 8

        /** Highest engine row/col index, the `7` in `7 - visual`. */
        const val LastIndex: Int = CellsPerSide - 1
    }
}

/**
 * The one line of flip arithmetic every other function in this file is built from: identity when
 * unflipped, `7 - value` when flipped. Out-of-range input is returned untouched so the callers that
 * clamp (notably [engineIndexForPixel]) can decide what out-of-range means.
 */
private fun flip(value: Int, flipped: Boolean): Int =
    if (flipped) BoardGeometry.LastIndex - value else value

/**
 * Engine index of the visually drawn cell at (`visualRow`, `visualCol`).
 *
 * @return the engine index, or [Square.NONE] when either coordinate is off the 8×8 grid.
 */
fun visualToEngine(visualRow: Int, visualCol: Int, flipped: Boolean): Int {
    if (visualRow !in 0..BoardGeometry.LastIndex || visualCol !in 0..BoardGeometry.LastIndex) {
        return Square.NONE
    }
    return Square.index(flip(visualRow, flipped), flip(visualCol, flipped))
}

/**
 * Visual cell an engine square is drawn in, as (`row`, `col`), top-left origin.
 *
 * Self-inverse like [visualToEngine]: feeding the returned row/col back into [visualToEngine]
 * recovers [engineIndex]. Out-of-range indices come back as (`-1`, `-1`) rather than throwing, so a
 * caller can pass [Square.NONE] straight through.
 */
fun engineToVisual(engineIndex: Int, flipped: Boolean): Pair<Int, Int> {
    if (engineIndex < 0 || engineIndex >= Square.COUNT) return -1 to -1
    return flip(Square.rowOf(engineIndex), flipped) to flip(Square.colOf(engineIndex), flipped)
}

/**
 * Side length of one board cell in px.
 *
 * @param totalPx side of the board canvas (rails excluded, border included).
 */
fun cellSize(totalPx: Float): Float = totalPx / BoardGeometry.CellsPerSide

/**
 * Engine square under the pixel (`x`, `y`) of a board canvas, or [Square.NONE] when the pixel is
 * not on a square at all.
 *
 * This is the tap handler's whole job: divide by the cell size to get the visual cell, flip it into
 * engine space, and reject anything off the canvas instead of letting it wrap to another row.
 *
 * @param boardSizePx canvas side in px; `cellSize(boardSizePx)` is applied to it.
 * @return [Square.NONE] for negative, beyond-the-edge or non-finite coordinates, and for a
 *   non-positive [boardSizePx].
 */
fun engineIndexForPixel(x: Float, y: Float, boardSizePx: Float, flipped: Boolean): Int {
    if (boardSizePx <= 0f || !x.isFinite() || !y.isFinite()) return Square.NONE
    if (x < 0f || y < 0f || x >= boardSizePx || y >= boardSizePx) return Square.NONE
    val cellPx = cellSize(boardSizePx)
    return visualToEngine((y / cellPx).toInt(), (x / cellPx).toInt(), flipped)
}
