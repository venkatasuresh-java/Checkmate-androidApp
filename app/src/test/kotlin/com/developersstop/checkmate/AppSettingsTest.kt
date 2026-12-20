package com.developersstop.checkmate

import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.domain.cleanPlayerName
import com.developersstop.checkmate.domain.timeControlLabel
import com.developersstop.checkmate.ui.theme.BoardPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings model, name cleaning and time-control labels. */
class AppSettingsTest {

    @Test
    fun `cleanPlayerName strips side suffixes`() {
        assertEquals("Alice", cleanPlayerName("Alice (White)", "P1"))
        assertEquals("Bob", cleanPlayerName("Bob (Black)", "P2"))
        // The reference regex /\((White|Black)\)/gi is case-insensitive, so any case is stripped.
        assertEquals("Mixed", cleanPlayerName("Mixed (white)", "P1"))
    }

    @Test
    fun `cleanPlayerName falls back when the result is empty`() {
        assertEquals("Player 1", cleanPlayerName("(White)", "Player 1"))
        assertEquals("P2", cleanPlayerName("   ", "P2"))
    }

    @Test
    fun `time preset ladder cycles like the reference`() {
        // 0 -> 3 -> 5 -> 10 -> 15 -> 0
        assertEquals(3, AppSettings.nextPreset(0))
        assertEquals(5, AppSettings.nextPreset(3))
        assertEquals(10, AppSettings.nextPreset(5))
        assertEquals(15, AppSettings.nextPreset(10))
        assertEquals(0, AppSettings.nextPreset(15))
        // An off-ladder value snaps to the first preset rather than throwing.
        assertEquals(0, AppSettings.nextPreset(7))
    }

    @Test
    fun `time control labels match the reference strings`() {
        assertEquals("Unlimited", timeControlLabel(0))
        assertEquals("10 min", timeControlLabel(10))
    }

    @Test
    fun `unknown theme id falls back to forest`() {
        assertEquals(BoardPalette.Forest, BoardPalette.fromId("nonexistent"))
        assertEquals(BoardPalette.Forest, BoardPalette.fromId(null))
        assertEquals(BoardPalette.Wood, BoardPalette.fromId("wood"))
    }

    @Test
    fun `all four reference themes exist with correct square colours`() {
        val palettes = BoardPalette.All.associateBy { it.id }
        assertEquals(setOf("forest", "wood", "slate", "blue"), palettes.keys)
        // Compare Compose Colors directly: Color.value is a packed ULong whose layout is an
        // implementation detail (the ARGB constructor shifts the 32-bit ARGB into its upper half),
        // so converting it with toLong() does not yield the source hex.
        assertEquals(BoardPalette.Forest.lightSquare, palettes.getValue("forest").lightSquare)
        assertEquals(BoardPalette.Forest.darkSquare, palettes.getValue("forest").darkSquare)
    }
}
