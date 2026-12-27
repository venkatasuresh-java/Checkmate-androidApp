package com.developersstop.checkmate.ui.adaptive

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Window size classes for this app, plus the layout decisions each one unlocks.
 *
 * ## Why a local model and not `androidx.compose.material3.windowsizeclass`
 *
 * Every decision this app makes from the window is its own — where the board goes, how wide a card may
 * get, whether the two nav tabs sit under the content or beside it, how large the type is. None of them
 * is a Material scaffold choice, and the reference layout never used Material components. Encoding the
 * breakpoints once here keeps those decisions in one testable file (the pure functions below run under
 * plain JUnit — see AdaptiveLayoutTest) instead of spreading `widthDp > 600` literals through the
 * screens.
 *
 * ## The breakpoints
 *
 * They are the standard Material/window-size-class boundaries, so a device that Android itself calls a
 * medium window gets the medium layout here too:
 *
 * | Band | Width | Devices it actually catches |
 * |---|---|---|
 * | Compact | < 600.dp | phones in portrait, a split-screen half, Foldable Cover |
 * | Medium | 600..839.dp | phones in landscape, 7-8" tablets, folded-in-half foldables held open |
 * | Expanded | >= 840.dp | 10"+ tablets, unfolded foldables, desktop windows, dual-pane devices |
 *
 * Height is *not* part of the band, because a band answers "how much room across". The orientation
 * decisions — the board beside its controls rather than above them — are answered separately by
 * [WindowProfile.prefersSidePanel], which reads both axes. A 800x360 landscape phone is Medium width but
 * its problem is the shortage of height; the two questions must not be collapsed into one.
 */
enum class WidthBand { Compact, Medium, Expanded }

/**
 * The measured window, in dp, and the layout decisions derived from it.
 *
 * @param width window width in dp (the app's window, not the physical display — in split-screen this is
 *   the app's half, which is exactly what the layouts must fit).
 * @param height window height in dp.
 */
@Immutable
data class WindowProfile(val width: Dp, val height: Dp) {

    val widthBand: WidthBand = widthBandFor(width)

    /**
     * True when the window is wider than it is tall by a margin wide enough that stacking a board over
     * four bars wastes the horizontal space. 1.2 rather than 1.0 so a nearly-square window (a resized
     * desktop window, a foldable held at 45°) is judged by its band instead of flickering between the
     * two layouts while the user drags the window edge.
     */
    val isWideShape: Boolean = isWideShapeFor(width, height)

    /**
     * True when the board and its side controls should sit side by side.
     *
     * Two different situations, same answer:
     * - a window short relative to its width (landscape phone): the board was height-starved under the
     *   bars, and moving the bars to the side gives back their whole height;
     * - a window wide enough that a 300.dp control column leaves the board comfortably large (Medium
     *   and Expanded).
     *
     * A compact *portrait* window answers false — there, a control column would steal width from a board
     * that is already width-limited, and the existing vertical stack is the better layout.
     */
    val prefersSidePanel: Boolean = prefersSidePanelFor(width, height, widthBand)

    /** Type multiplier for this window's height. See [typeScaleFor]. */
    val typeScale: Float = typeScaleFor(height.value)

    companion object {
        /**
         * Builds a profile from a container size in physical px.
         *
         * The caller supplies the live view's measured px; every layout in this app is
         * authored in dp, so the conversion happens once, here, and no screen ever divides by a density
         * itself.
         */
        fun fromContainerPx(containerWidthPx: Int, containerHeightPx: Int, density: Density): WindowProfile {
            val safeDensity = if (density.density > 0f) density.density else 1f
            return WindowProfile(
                width = (containerWidthPx / safeDensity).dp,
                height = (containerHeightPx / safeDensity).dp,
            )
        }
    }
}

/**
 * The window's own measurements, available to every screen through `CheckmateTheme.window`.
 *
 * `staticCompositionLocalOf` because a resize is a rare, whole-tree event: when the window changes size
 * every screen genuinely needs to re-read it, and the layouts are keyed on the values anyway.
 */
val LocalWindowProfile: ProvidableCompositionLocal<WindowProfile> =
    staticCompositionLocalOf { WindowProfile(width = 411.dp, height = 914.dp) }

/**
 * The live window's profile.
 *
 * Reads `LocalView` rather than `LocalConfiguration`: LocalConfiguration reports the *display*, so in
 * split-screen, on a desktop window, or in a multi-window pairing it reports a room this app does not
 * actually have. LocalView.width/height report the app's own container, which is the box the layouts
 * must fit.
 *
 * The defaults above are the fallback, not a guess baked into a screen: `LocalWindowProfile`'s default
 * exists only for a composable rendered outside a theme (a bare `@Preview`), and it is a real phone size.
 */
@Composable
fun rememberWindowProfile(): WindowProfile {
    val view = LocalView.current
    val density = LocalDensity.current
    return remember(view.width, view.height, density.density) {
        WindowProfile.fromContainerPx(
            containerWidthPx = view.width,
            containerHeightPx = view.height,
            density = density,
        )
    }
}

// ── Pure decision functions ──────────────────────────────────────────────────────
//
// Everything the composables decide is decided here, in dp in and boolean out, so each rule can be
// asserted without a composition. See app/src/test/.../AdaptiveLayoutTest.kt.

/** Width band from a window width. See the table on [WidthBand]. */
fun widthBandFor(width: Dp): WidthBand = when {
    width < MediumWidth -> WidthBand.Compact
    width < ExpandedWidth -> WidthBand.Medium
    else -> WidthBand.Expanded
}

/** True when width exceeds height by [WideShapeRatio] or more. */
fun isWideShapeFor(width: Dp, height: Dp): Boolean =
    height > 0.dp && width >= (height * WideShapeRatio)

/**
 * Board-beside-controls, as opposed to board-above-controls.
 *
 * The `band != Compact` arm and the `isWideShape` arm are the two cases described on
 * [WindowProfile.prefersSidePanel]; a compact portrait phone is in neither.
 */
fun prefersSidePanelFor(width: Dp, height: Dp, band: WidthBand): Boolean =
    band != WidthBand.Compact || isWideShapeFor(width, height)

/**
 * Type multiplier for a window of the given height in dp.
 *
 * The reference sized its text with `clamp(min, Ndvh, max)` — CSS dynamic viewport height units — so one
 * stylesheet served a 320dp-tall phone and a 900dp-tall tablet without a second type scale. Its anchor
 * was a roughly 640dp-tall viewport, which is where this app's [com.developersstop.checkmate.ui.theme.AppType]
 * tokens sit (they are documented as the clamps' midpoints). Dividing the window height by that anchor
 * recovers the reference's intent with one number, and the clamp keeps it from running away in either
 * direction:
 *
 * - a 360dp-tall landscape phone gets 0.75 (its floor), because a 360dp window cannot carry a 640dp
 *   type scale;
 * - a 1280dp-tall tablet gets 1.2 (its ceiling), because type stops reading as "scaled to the window"
 *   well before it reads as "the size of the room".
 *
 * Font scale is deliberately not compensated out: text that also grows with the user's accessibility
 * setting is the desirable direction, and it is the same choice the reference's own clamp made.
 */
fun typeScaleFor(heightDp: Float): Float =
    (heightDp / ReferenceHeightDp).coerceIn(TypeScaleMin, TypeScaleMax)

/** Spacing multiplier for a band. */
fun spacingScaleFor(band: WidthBand): Float = when (band) {
    WidthBand.Compact -> 1f
    WidthBand.Medium -> 1.15f
    WidthBand.Expanded -> 1.3f
}

/** Widest a single-column body (a settings card, a home card, a rules paragraph column) may get. */
fun maxContentWidthFor(band: WidthBand): Dp = when (band) {
    WidthBand.Compact -> 600.dp
    WidthBand.Medium -> 720.dp
    WidthBand.Expanded -> 880.dp
}

/**
 * Largest the board's own canvas may get.
 *
 * Compact and Medium report [Dp.Infinity]: there the board is already capped by the space around it, and a
 * second cap would only shrink it. Expanded reports 640.dp because on a 1440dp-wide desktop window the
 * board's cells stop being a thing a player reads at a glance and start being a thing they have to scan
 * across — 640.dp is 8 cells of 80.dp, at which point the glyphs have reached their clamp ceiling
 * ([com.developersstop.checkmate.ui.board.PieceRendering.FontMaxCssPx]) and growing the canvas buys
 * nothing but whitespace. The slack is not wasted: it is where the control column sits.
 */
fun maxBoardSideFor(band: WidthBand): Dp = when (band) {
    WidthBand.Compact -> Dp.Infinity
    WidthBand.Medium -> 560.dp
    WidthBand.Expanded -> 640.dp
}

private const val ReferenceHeightDp = 640f
private const val TypeScaleMin = 0.75f
private const val TypeScaleMax = 1.2f
private const val WideShapeRatio = 1.2f

/** Standard medium window width. */
val MediumWidth: Dp = 600.dp

/** Standard expanded window width. */
val ExpandedWidth: Dp = 840.dp
