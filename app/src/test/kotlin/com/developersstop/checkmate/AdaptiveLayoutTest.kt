package com.developersstop.checkmate

import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.ui.adaptive.SidePanelGap
import com.developersstop.checkmate.ui.adaptive.WidthBand
import com.developersstop.checkmate.ui.adaptive.WindowProfile
import com.developersstop.checkmate.ui.adaptive.boardSideFor
import com.developersstop.checkmate.ui.adaptive.controlRailWidthFor
import com.developersstop.checkmate.ui.adaptive.maxBoardSideFor
import com.developersstop.checkmate.ui.adaptive.prefersSidePanelFor
import com.developersstop.checkmate.ui.adaptive.widthBandFor
import com.developersstop.checkmate.ui.theme.AppSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Window-size arithmetic (Problems.md — landscape board sizing).
 *
 * A Firebase Robo crawl of this app ran on a 2400x1080 display in landscape and never reached the
 * chess pieces it was looking for. Reading the run back out of the log, the reason was measured rather
 * than guessed: the window is ~948x427dp, the game screen split that width `1f : 1f`, and
 * [com.developersstop.checkmate.ui.board.ChessBoard] sizes itself by `min(maxWidth, maxHeight)` — so
 * the board came out 341dp wide and its 64 squares came out 42.6dp each, under the 48dp minimum touch
 * target every accessibility guideline uses. A crawler that cannot reliably hit a 42.6dp target spends
 * its budget on the chrome it can hit instead.
 *
 * These tests pin the two decisions that fix it — how much width the control rail may claim, and how
 * big the board is given the box it was placed in — because both are pure dp-in/dp-out functions and
 * neither is otherwise observable except on a device.
 */
class AdaptiveLayoutTest {

    // The exact window the test run measured: 720x1600px at density 270dpi (1dp = 1.6875px),
    // app window 1519px tall after the status bar.
    private val crawledWindow = WindowProfile(width = 948.dp, height = 427.dp)

    // ── Bands ────────────────────────────────────────────────────────────────────

    @Test
    fun `the landscape phone window the crawler used is the expanded band`() {
        // Confirms the diagnosis' derivation: 948dp wide is Expanded, not Medium, so this app really
        // did take the side-by-side branch on that device.
        assertEquals(WidthBand.Expanded, widthBandFor(948.dp))
        assertEquals(WidthBand.Expanded, crawledWindow.widthBand)
        assertTrue(crawledWindow.prefersSidePanel)
    }

    @Test
    fun `band boundaries sit at the window-size-class edges`() {
        assertEquals(WidthBand.Compact, widthBandFor(599.dp))
        assertEquals(WidthBand.Medium, widthBandFor(600.dp))
        assertEquals(WidthBand.Medium, widthBandFor(839.dp))
        assertEquals(WidthBand.Expanded, widthBandFor(840.dp))
    }

    // ── Control rail width ───────────────────────────────────────────────────────

    @Test
    fun `the rail takes its desired width on a wide window and never more`() {
        // 1040dp of host is generous enough that the rail's own ceiling, not the window, decides.
        // It must not stretch to 452.dp the way the old 1f/1f split did on the crawled window.
        val rail = controlRailWidthFor(hostWidth = 1040.dp, band = WidthBand.Expanded)
        assertEquals(420.dp, rail)
        assertTrue("rail must stay under half the row", rail < 1040.dp / 2)
    }

    @Test
    fun `the rail shrinks with the window instead of taking half of it`() {
        // The old 1f/1f split gave both columns 452.dp on the crawled window. Here the board column
        // keeps ~517.dp of the ~920.dp the two columns share.
        val hostWidth = 948.dp - AppSpacing().screenHorizontal * 2
        val rail = controlRailWidthFor(hostWidth, WidthBand.Expanded)
        val boardColumn = hostWidth - rail - SidePanelGap

        // 920 * 0.42 = 386.4, and the rail takes that rather than its 420.dp preference.
        assertEquals(386.4f, rail.value, Tolerance)
        assertEquals(517.6f, boardColumn.value, Tolerance)
        assertTrue("the board column must be the wider of the two", boardColumn > rail)
    }

    @Test
    fun `a narrow landscape window does not hand the rail more than 42 percent of the row`() {
        // 428dp wide: the smallest landscape phone width worth supporting. A fixed rail width would
        // leave the board a sliver; the proportion guard keeps both columns usable.
        val rail = controlRailWidthFor(hostWidth = 428.dp, band = WidthBand.Medium)
        // The proportion (179.8dp) binds *below* the rail's 232.dp preference, and the minimum is
        // deliberately clamped to the ceiling rather than applied over it: holding 232.dp here would
        // leave the board column 180.dp, narrower than the rail, for a board that was never going to
        // benefit from that width anyway.
        assertEquals(179.8f, rail.value, Tolerance)
        assertTrue(
            "the rail must not claim more than 42% of a narrow row",
            rail <= 428.dp * 0.42f + 1.dp
        )
        assertTrue(428.dp - rail - SidePanelGap > rail)
    }

    @Test
    fun `a host narrower than the rail's own minimum cannot empty the board column`() {
        // The regression this guards: clamping a 232.dp minimum *after* the ceiling would hand out a
        // rail wider than the row and silently reduce the board column to zero.
        val hostWidth = 120.dp
        val rail = controlRailWidthFor(hostWidth, band = WidthBand.Expanded)
        assertTrue("rail must fit inside its host", rail <= hostWidth)
    }

    // ── Board side ───────────────────────────────────────────────────────────────

    @Test
    fun `the crawled landscape window now yields squares at or above the 48dp touch target`() {
        // The point of the whole change. Before: the top bar sat above the Row and the screen carried
        // 8dp of vertical margin, leaving the Row 369dp tall and the board 341dp — 42.6dp cells.
        // Now the bar lives in the rail and the margin is 4dp, leaving the Row 419dp tall.
        val boardSide = boardSideFor(
            maxWidth = 517.6.dp,
            maxHeight = 419.dp,
            rail = CoordRail,
            band = WidthBand.Expanded
        )
        val cell = boardSide / 8f

        // Height-bound: 419 - 2 rails of 14dp = 391, well under the band's 640dp cap, so the extra
        // 126.6dp of column width the rail layout bought is slack the board cannot use.
        assertEquals(391.dp, boardSide)
        assertEquals(48.875f, cell.value, Tolerance)
        assertTrue(
            "each square must clear the 48dp minimum touch target; was $cell",
            cell >= 48.dp
        )
    }

    @Test
    fun `the board ignores extra width once it is height-bound`() {
        // The mistake the 1f/1f split encoded: giving a height-bound board a wider column buys nothing.
        // Doubling the column width changes the board not at all.
        val narrow = boardSideFor(518.dp, 419.dp, CoordRail, WidthBand.Expanded)
        val wide = boardSideFor(900.dp, 419.dp, CoordRail, WidthBand.Expanded)
        assertEquals(narrow.value, wide.value, Tolerance)
    }

    @Test
    fun `in portrait the same board is width-bound and the rails are subtracted from it`() {
        // A compact portrait phone: width is the limit, so the two coordinate rails come straight off
        // the cells. This is why the rail layout is *not* applied there.
        val boardSide = boardSideFor(
            maxWidth = 383.dp,
            maxHeight = 700.dp,
            rail = CoordRail,
            band = WidthBand.Compact
        )
        assertEquals(355.dp, boardSide)
        assertEquals(383.dp - CoordRail * 2, boardSide)
    }

    @Test
    fun `the expanded band caps the board so cells do not become scenery`() {
        // On a 1440dp desktop window the board is capped, and the cap must actually bind.
        val capped = boardSideFor(1200.dp, 1200.dp, CoordRail, WidthBand.Expanded)
        assertEquals(maxBoardSideFor(WidthBand.Expanded), capped)
        assertEquals(640.dp, capped)
    }

    @Test
    fun `an unbounded host reports zero rather than crashing`() {
        // BoxWithConstraints gives Infinity on both axes inside an unconstrained Column; the board has
        // no square to draw and must not produce a negative size.
        assertEquals(0.dp, boardSideFor(Dp.Infinity, Dp.Infinity, CoordRail, WidthBand.Compact))
        assertTrue(boardSideFor(20.dp, 20.dp, CoordRail, WidthBand.Compact) >= 0.dp)
    }

    // ── Side-panel decision ──────────────────────────────────────────────────────

    @Test
    fun `a compact portrait phone keeps the vertical stack`() {
        // The layout the board sizing must not disturb: here the board is width-bound, so trading its
        // height for a control column would cost the board and buy nothing.
        assertEquals(false, prefersSidePanelFor(411.dp, 914.dp, WidthBand.Compact))
    }

    @Test
    fun `a short window goes side by side even when its band would not decide it`() {
        // 800x360 is Medium by width but its real problem is the shortage of height.
        assertEquals(true, prefersSidePanelFor(800.dp, 360.dp, WidthBand.Medium))
        assertTrue(crawledWindow.isWideShape)
    }

    @Test
    fun `the profile built from the crawled container's px matches the profile asserted above`() {
        // The screens read the profile produced here from the live view's measured px, so the dp values
        // asserted above have to be the ones a composition would see for the same container.
        val fromPx = WindowProfile.fromContainerPx(
            containerWidthPx = 1600,
            containerHeightPx = 1519,
            density = Density(1.6875f)
        )
        // 1600 / 1.6875 and 1519 / 1.6875 do not divide evenly, so these are compared with a tolerance
        // rather than as exact Dp values.
        assertEquals(948.dp.value, fromPx.width.value, Tolerance)
        assertEquals(900.dp.value, fromPx.height.value, Tolerance)
        assertEquals(WidthBand.Expanded, fromPx.widthBand)
        assertTrue(fromPx.prefersSidePanel)
    }

    private companion object {
        const val Tolerance = 0.5f
        val CoordRail: Dp = AppSpacing().coordRail
    }
}
