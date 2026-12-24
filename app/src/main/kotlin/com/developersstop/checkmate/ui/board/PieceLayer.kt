package com.developersstop.checkmate.ui.board

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersstop.checkmate.engine.Color as EngineColor
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.engine.PieceType
import com.developersstop.checkmate.ui.theme.AppColors

/**
 * Draws the pieces as Unicode glyphs ([Piece.glyph]) carrying the reference's `text-shadow`
 * treatment. There is no piece bitmap anywhere in this app — the glyphs *are* the art and their
 * colour comes from [AppColors], so one glyph pair works on all four board palettes.
 *
 * ```
 * .piece-white { color:#fff;  text-shadow: 0 1px 2px rgba(0,0,0,0.85), 0 0 1px #000; line-height:1 }
 * .piece-black { color:#161c18; text-shadow: 0 1px 0 rgba(255,255,255,0.25); line-height:1 }
 * ```
 *
 * Canvas has no shadow blur, so each shadow becomes an extra draw of the same glyph under the lit
 * one:
 * - white pieces: [AppColors.PieceWhiteShadow] struck 1dp low (`0 1px 2px`), then a tighter near-black
 *   pass at zero offset for the `0 0 1px #000` halo, then [AppColors.PieceWhite] on top.
 * - black pieces: [AppColors.PieceBlackHighlight] struck 1dp low, then [AppColors.PieceBlack].
 *
 * The colours already carry the CSS alphas (`PieceWhiteShadow = 0xD9…` = 0.85,
 * `PieceBlackHighlight = 0x40…` = 0.25), so no extra alpha is applied here.
 */
object PieceRendering {
    /** `.square { font-size: clamp(23px, 7.2vw, 34px) }` — the clamp's floor, in CSS px. */
    const val FontMinCssPx: Float = 23f

    /** The clamp's ceiling, in CSS px. */
    const val FontMaxCssPx: Float = 34f

    /**
     * `7.2vw` restated against the cell rather than the viewport. The reference sized off the
     * viewport because its squares were `1fr` of a `.board-frame` capped at `max-width: 368px`, so
     * a cell there was ~45 CSS px and 7.2vw landed near `cell × 0.72` at that width. Sizing off the
     * cell keeps glyphs proportional on phones the reference never had to fit, and the clamp bounds
     * still stop them growing on tablets or shrinking on small screens.
     */
    const val FontCellFraction: Float = 0.72f

    /** `text-shadow: 0 1px …` — the shadow pass' vertical offset. */
    val ShadowOffsetY = 1.dp

    /** `text-shadow: 0 0 1px #000` has no offset at all. */
    val ZeroOffset = 0.dp

    /** Tightest halo the white treatment stacks, `0 0 1px #000`, thinned to 35% so it does not muddy the glyph. */
    val WhiteHaloColor = Color.Black.copy(alpha = 0.35f)

    /** One `text-shadow` layer: its colour and its y offset (every CSS shadow here used x = 0). */
    data class Underlay(val color: Color, val offsetY: Dp)

    /** Fill colour for [code]; [AppColors.PieceBlack] for anything that is not a white piece. */
    fun fillColor(code: Int): Color =
        if (Piece.isWhite(code)) AppColors.PieceWhite else AppColors.PieceBlack

    /** Dominant shadow for [code]; [Color.Unspecified] for [Piece.EMPTY]. */
    fun shadowColor(code: Int): Color = when {
        Piece.isWhite(code) -> AppColors.PieceWhiteShadow
        Piece.isBlack(code) -> AppColors.PieceBlackHighlight
        else -> Color.Unspecified
    }

    /**
     * The passes struck under [code]'s fill, in draw order, one per CSS `text-shadow` layer: white
     * pieces stack `0 1px 2px rgba(0,0,0,0.85)` then the offset-free `0 0 1px #000` halo; black
     * pieces have the single `0 1px 0 rgba(255,255,255,0.25)` lift. Empty for [Piece.EMPTY].
     */
    fun underlays(code: Int): List<Underlay> = when {
        Piece.isWhite(code) -> listOf(
            Underlay(AppColors.PieceWhiteShadow, ShadowOffsetY),
            Underlay(WhiteHaloColor, ZeroOffset)
        )
        Piece.isBlack(code) -> listOf(Underlay(AppColors.PieceBlackHighlight, ShadowOffsetY))
        else -> emptyList()
    }
}

/**
 * Glyph size for one cell, mirroring `clamp(23px, 7.2vw, 34px)`.
 *
 * `cellPx` is a physical px measurement, so the CSS-px clamp bounds are scaled by
 * [Density.density] before being applied, and the result is converted back to [sp] by dividing the
 * same factor out — which reproduces CSS px behaviour on a device regardless of screen density.
 * (Font scale is deliberately not compensated: text that grows with the user's font setting is the
 * desirable direction, matching how the app's `AppType.scaledSp` tokens behave.)
 *
 * @param cellPx side of one board cell in px.
 * @param density converts between px and dp/sp.
 */
fun pieceFontSize(cellPx: Float, density: Density): TextUnit {
    val minPx = PieceRendering.FontMinCssPx * density.density
    val maxPx = PieceRendering.FontMaxCssPx * density.density
    val targetPx = (cellPx * PieceRendering.FontCellFraction).coerceIn(minPx, maxPx)
    return (targetPx / density.density).sp
}

/**
 * Text style for the glyphs, built once per font size. `lineHeight = fontSize` is the CSS
 * `line-height: 1` the reference needed to centre a glyph in a flex box; without it Compose's
 * default leading adds leading above the glyph and every piece sits low in its cell.
 *
 * `FontFamily.SansSerif` is the Android resolution of the reference's system stack. Chess symbols
 * (U+2654–U+265F) are not present in every member of that stack and Compose falls back to a font
 * that has them, so no fallback list is declared here.
 */
@Composable
fun rememberPieceTextStyle(fontSize: TextUnit): TextStyle =
    remember(fontSize) {
        TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = fontSize,
            lineHeight = fontSize
        )
    }

/**
 * Measures every glyph the engine can produce once per [TextStyle], so the draw pass never re-layouts
 * inside a frame. The key set is fixed — the two colours × six [com.developersstop.checkmate.engine.PieceType]
 * values, i.e. exactly the codes [Piece.of] can return — so it cannot go stale when the board changes
 * and does not need the board array as a `remember` key.
 *
 * [density] must be the live `LocalDensity`: `TextMeasurer.measure` defaults to `Density(1f)`, and a
 * layout measured that way is drawn at one third of its intended size on a 3x screen even though the
 * [TextStyle] was authored in sp.
 *
 * @return code → [TextLayoutResult]; [Piece.EMPTY] is absent because it renders nothing.
 */
@Composable
fun rememberGlyphLayouts(measurer: TextMeasurer, style: TextStyle, density: Density): Map<Int, TextLayoutResult> =
    // Keyed on density's *values*, not the Density object: LocalDensity's instance is mutated in
    // place when the display metrics change, so an identity key would keep the old layouts.
    remember(measurer, style, density.density, density.fontScale) {
        val out = HashMap<Int, TextLayoutResult>(16)
        for (code in PieceCodes) {
            out[code] = measurer.measure(Piece.glyph(code), style, density = density)
        }
        out
    }

/**
 * The codes actually drawn are exactly those `Piece.of` can produce, so the layout map is keyed off
 * that fixed set. `EngineColor` is aliased because [Color] in this file means the Compose colour.
 */
private val PieceCodes: List<Int> = EngineColor.values().flatMap { color ->
    PieceType.values().map { type -> Piece.of(color, type) }
}

/** Half-turn in degrees for a piece turned to face the player sitting at the far edge. */
private const val UpsideDownDegrees: Float = 180f

/**
 * Which colour's glyphs are drawn turned half a turn for a board drawn with [flipped].
 *
 * The side drawn on the far half of the board faces the player seated there, the way pieces are
 * turned on a real board for the opponent across from you. Unflipped, rank 8 is the top row and
 * that side is Black; flipped, rank 1 is the top row and the far side is White. Kept as a pure
 * function so the flip/orientation contract is unit-testable without Compose.
 */
fun farSideColor(flipped: Boolean): EngineColor = if (flipped) EngineColor.WHITE else EngineColor.BLACK

/**
 * One [Canvas] stacked above the board's overlay canvas that draws every occupied cell's glyph.
 *
 * Per-cell layout is the reference's `display:flex; align-items:center; justify-content:center`:
 * the glyph box is centred on `TextLayoutResult.size` inside the cell, so a piece sits where the
 * `<span>` did. An empty cell is skipped rather than drawn as an empty string, which is [Piece.glyph]
 * of [Piece.EMPTY] and would cost a layout for no output.
 *
 * Orientation: a chess piece faces the player who owns it. On a shared screen the player at the
 * bottom sees their own pieces upright and the opponent's pieces turned half a turn, exactly as the
 * pieces are turned on a real board for the player across from you. The rotation is keyed on the
 * piece's *colour*, not its position, so a piece that has marched into enemy territory still faces
 * its own player. [rotateSide] names the side to turn; null draws every glyph upright.
 *
 * @param board engine piece codes, index 0 = a8 … 63 = h1.
 * @param geometry flip-aware visual ↔ engine mapping.
 * @param boardSizePx side of this canvas in px; each cell is `boardSizePx / 8`.
 * @param rotateSide the colour whose glyphs are drawn rotated 180°, or null to draw all upright.
 */
@Composable
fun PieceLayer(
    board: IntArray,
    geometry: BoardGeometry,
    boardSizePx: Float,
    modifier: Modifier = Modifier,
    rotateSide: EngineColor? = null
) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val cellPx = cellSize(boardSizePx)
    val style = rememberPieceTextStyle(pieceFontSize(cellPx, density))
    val layouts = rememberGlyphLayouts(measurer, style, density)

    Canvas(modifier = modifier) {
        for (visualRow in 0 until BoardGeometry.CellsPerSide) {
            for (visualCol in 0 until BoardGeometry.CellsPerSide) {
                val engine = geometry.engineIndex(visualRow, visualCol)
                val code = board[engine]
                if (code == Piece.EMPTY) continue
                val layout = layouts[code] ?: continue

                val center = Offset(visualCol * cellPx, visualRow * cellPx) +
                    Offset(cellPx / 2f, cellPx / 2f)
                val topLeft = center - Offset(layout.size.width / 2f, layout.size.height / 2f)

                if (rotateSide != null && Piece.colorOf(code) == rotateSide) {
                    // Turned about the cell's centre so the glyph stays in its square.
                    rotate(UpsideDownDegrees, center) {
                        drawGlyph(layout, topLeft, code, density)
                    }
                } else {
                    drawGlyph(layout, topLeft, code, density)
                }
            }
        }
    }
}

/**
 * One glyph, struck with the reference's shadow passes then its fill, at [topLeft].
 *
 * Extracted because the rotated and unrotated branches need identical output: a turned piece must
 * still carry its `0 1px` lift, only rotated with it.
 */
private fun DrawScope.drawGlyph(
    layout: TextLayoutResult,
    topLeft: Offset,
    code: Int,
    density: Density
) {
    for (underlay in PieceRendering.underlays(code)) {
        val dy = with(density) { underlay.offsetY.toPx() }
        drawText(layout, topLeft = topLeft + Offset(0f, dy), color = underlay.color)
    }
    drawText(layout, topLeft = topLeft, color = PieceRendering.fillColor(code))
}
