package com.developersstop.checkmate

import com.developersstop.checkmate.domain.ChessClock
import com.developersstop.checkmate.domain.ClockSnapshot
import com.developersstop.checkmate.domain.FakeTimeSource
import com.developersstop.checkmate.domain.formatClock
import com.developersstop.checkmate.domain.flagFallWinner
import com.developersstop.checkmate.engine.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ChessClock behaviour, driven by [FakeTimeSource] so no real time passes during tests.
 */
class ChessClockTest {

    @Test
    fun `timed control starts both sides at the full allotment`() {
        val clock = ChessClock.forMinutes(5, FakeTimeSource())
        assertEquals(300_000L, clock.remainingMillis(Color.WHITE))
        assertEquals(300_000L, clock.remainingMillis(Color.BLACK))
        assertFalse(clock.isUnlimited)
    }

    @Test
    fun `running side burns time and the other does not`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(3, source)
        clock.startFor(Color.WHITE)

        source.advance(20_000)

        assertEquals(180_000L - 20_000L, clock.remainingMillis(Color.WHITE))
        assertEquals(180_000L, clock.remainingMillis(Color.BLACK))
    }

    @Test
    fun `pause banks the running side's elapsed time`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(2, source)
        clock.startFor(Color.BLACK)
        source.advance(45_000)
        clock.pause()

        // After pause, no further time accrues.
        source.advance(100_000)
        assertEquals(120_000L - 45_000L, clock.remainingMillis(Color.BLACK))
        assertFalse(clock.isRunning)
    }

    @Test
    fun `switching sides banks the previous mover's time`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(10, source)

        clock.startFor(Color.WHITE)
        source.advance(5_000)
        clock.startFor(Color.BLACK)
        source.advance(2_000)

        assertEquals(600_000L - 5_000L, clock.remainingMillis(Color.WHITE))
        assertEquals(600_000L - 2_000L, clock.remainingMillis(Color.BLACK))
    }

    @Test
    fun `flag falls when the running side reaches zero`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(1, source)
        clock.startFor(Color.WHITE)

        source.advance(59_999)
        assertFalse(clock.flagFell(Color.WHITE))

        source.advance(1)
        assertTrue(clock.flagFell(Color.WHITE))
        assertEquals(Color.WHITE, clock.flaggedSide())
    }

    @Test
    fun `unlimited control never flags and never runs`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(0, source)
        clock.startFor(Color.WHITE)
        source.advance(3_600_000L)

        assertTrue(clock.isUnlimited)
        assertNull(clock.flaggedSide())
        assertEquals(ChessClock.UNLIMITED, clock.remainingMillis(Color.WHITE))
        assertEquals(ChessClock.UNLIMITED, clock.remainingMillis(Color.BLACK))
    }

    @Test
    fun `snapshot and restore give both sides their time back - D2`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(4, source)
        clock.startFor(Color.WHITE)
        source.advance(60_000)

        val snapshot: ClockSnapshot = clock.snapshot()
        source.advance(30_000)
        clock.restore(snapshot)

        // Restore charges nothing for the gap since the snapshot.
        assertEquals(240_000L - 60_000L, clock.remainingMillis(Color.WHITE))
    }

    @Test
    fun `loadSaved charges the away-gap to the side that was running`() {
        val source = FakeTimeSource()
        val savedClock = ChessClock.forMinutes(2, source)
        savedClock.startFor(Color.BLACK)

        val savedAt = source.nowMillis()
        val snapshot = savedClock.snapshot()

        // The app is closed for 30 seconds while Black's clock runs.
        val reloadClock = ChessClock.forMinutes(2, startAt(savedAt + 30_000))
        reloadClock.loadSaved(snapshot, savedAt)

        assertEquals(120_000L - 30_000L, reloadClock.remainingMillis(Color.BLACK))
        // White untouched.
        assertEquals(120_000L, reloadClock.remainingMillis(Color.WHITE))
    }

    @Test
    fun `formatClock prints MMSS and caps at 9959`() {
        assertEquals("05:00", formatClock(300_000L))
        assertEquals("00:00", formatClock(0L))
        assertEquals("00:00", formatClock(-5_000L))
        assertEquals("99:59", formatClock(Long.MAX_VALUE / 2))
        assertEquals("∞", formatClock(ChessClock.UNLIMITED))
    }

    @Test
    fun `flag fall in a dead position is a draw - D3`() {
        // A bare king cannot mate, so the FIDE rule draws.
        assertNull(flagFallWinner(flagged = Color.WHITE, positionCanMateOpponent = false))
        // With mating force, the non-flagging side wins.
        assertEquals(Color.BLACK, flagFallWinner(flagged = Color.WHITE, positionCanMateOpponent = true))
    }

    @Test
    fun `remaining time never goes negative`() {
        val source = FakeTimeSource()
        val clock = ChessClock.forMinutes(1, source)
        clock.startFor(Color.WHITE)
        source.advance(10 * 60_000L)
        assertEquals(0L, clock.remainingMillis(Color.WHITE))
    }
}

/** Small helper so the loadSaved test can construct a FakeTimeSource at a given instant. */
private fun startAt(millis: Long): FakeTimeSource = FakeTimeSource(millis)
