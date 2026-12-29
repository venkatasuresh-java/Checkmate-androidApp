
package com.developersstop.checkmate

import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.domain.cleanPlayerName
import com.developersstop.checkmate.domain.timeControlLabel
import com.developersstop.checkmate.ui.theme.BoardPalette
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings model, name cleaning and time-control labels. */
class AppSettingsTest {

    @Test
    fun `cleanPlayerName strips side suffixes`() {
        assertEquals("Alice", cleanPlayerName("Alice (White)", "P1"))
        assertEquals("Bob", cleanPlayerName("Bob (Black)", "P2"))
        assertEquals("Mixed", cleanPlayerName("Mixed (white)", "P1"))
    }

    @Test
    fun `cleanPlayerName falls back when the result is empty`() {
        assertEquals("Player 1", cleanPlayerName("(White)", "Player 1"))
        assertEquals("P2", cleanPlayerName("   ", "P2"))
    }

    @Test
    fun `time preset ladder cycles like the reference`() {
        assertEquals(3, AppSettings.nextPreset(0))
        assertEquals(5, AppSettings.nextPreset(3))
        assertEquals(10, AppSettings.nextPreset(5))
        assertEquals(15, AppSettings.nextPreset(10))
        assertEquals(0, AppSettings.nextPreset(15))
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
        assertEquals(
            BoardPalette.Forest.lightSquare,
            palettes.getValue("forest").lightSquare
        )
        assertEquals(
            BoardPalette.Forest.darkSquare,
            palettes.getValue("forest").darkSquare
        )
    }

    @Test
    fun `landscape mode is disabled by default`() {
        assertFalse(AppSettings().landscapeMode)
    }

    @Test
    fun `landscape mode can be enabled`() {
        val settings = AppSettings().copy(landscapeMode = true)

        assertTrue(settings.landscapeMode)
    }

    @Test
    fun `landscape mode can be disabled`() {
        val settings = AppSettings(landscapeMode = true)
            .copy(landscapeMode = false)

        assertFalse(settings.landscapeMode)
    }

    @Test
    fun `changing landscape mode preserves other settings`() {
        val original = AppSettings(
            sound = false,
            haptics = false,
            autoFlip = true,
            defaultMinutes = 5
        )

        val updated = original.copy(landscapeMode = true)

        assertTrue(updated.landscapeMode)
        assertEquals(original.sound, updated.sound)
        assertEquals(original.haptics, updated.haptics)
        assertEquals(original.autoFlip, updated.autoFlip)
        assertEquals(original.defaultMinutes, updated.defaultMinutes)
    }
}
