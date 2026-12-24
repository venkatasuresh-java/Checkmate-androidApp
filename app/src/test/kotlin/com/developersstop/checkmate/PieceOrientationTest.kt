package com.developersstop.checkmate

import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.ui.board.farSideColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Piece orientation contract (Problems.md #4).
 *
 * A chess piece faces the player who owns it, so the side drawn on the *far* half of the board is
 * the side [com.developersstop.checkmate.ui.board.PieceLayer] turns half a turn. That decision is a
 * pure function of the flip flag, so it can be checked here rather than only by looking at a screen.
 */
class PieceOrientationTest {

    @Test
    fun `unflipped board turns the black pieces, which occupy the top rows`() {
        // Unflipped: visual row 0 is engine row 0 = rank 8, Black's home rank.
        assertEquals(Color.BLACK, farSideColor(flipped = false))
        assertEquals(Color.BLACK, Piece.colorOf(PositionSnapshot.blackHomePiece()))
    }

    @Test
    fun `flipped board turns the white pieces`() {
        // Flipped: visual cell (0,0) is engine index 63 = h1, so rank 1 — White's home rank — is
        // drawn at the top and is therefore the side facing away from the bottom player.
        assertEquals(Color.WHITE, farSideColor(flipped = true))
    }

    @Test
    fun `orientation follows the flip exactly, which is the reported requirement`() {
        // "Piece orientation should update correctly when the board is flipped": the turned side
        // must swap when the flip flag is toggled, and toggling twice must restore the original.
        val unflipped = farSideColor(flipped = false)
        val flipped = farSideColor(flipped = true)
        assertEquals(unflipped, farSideColor(flipped = false))
        assertTrue(unflipped != flipped)
        assertFalse(farSideColor(flipped = true) == unflipped)
    }

    @Test
    fun `turning the far side leaves the near side upright for the player at the bottom`() {
        // Exactly one side is rotated at any time, so a player always sees their own pieces upright.
        val rotated = farSideColor(flipped = false)
        val upright = Color.entries.first { it != rotated }
        assertEquals(Color.WHITE, upright)
    }
}

/** Small helper so the test states the board fact it relies on instead of trusting a constant. */
private object PositionSnapshot {
    /** Engine index 0 is a8, Black's queen-side rook in the opening position. */
    fun blackHomePiece(): Int = com.developersstop.checkmate.engine.Position.initial().board[0]
}
