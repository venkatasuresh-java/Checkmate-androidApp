package com.developersstop.checkmate.domain

import com.developersstop.checkmate.engine.Color

/**
 * Monotonic clock source, injectable so tests can control time.
 *
 * Production uses `SystemClock.elapsedRealtime()`, which keeps counting while the device sleeps
 * and is immune to the user changing their wall clock. `System.currentTimeMillis()` would be
 * wrong here: a manual adjustment or DST jump could hand a player hours.
 */
fun interface TimeSource {
    fun nowMillis(): Long
}

/** Wall-clock-independent device uptime. */
object SystemTimeSource : TimeSource {
    override fun nowMillis(): Long =
        android.os.SystemClock.elapsedRealtime()
}

/** Manually driven clock for unit tests. */
class FakeTimeSource(private var current: Long = 0L) : TimeSource {
    override fun nowMillis(): Long = current

    fun advance(millis: Long) {
        current += millis
    }

    fun setTo(millis: Long) {
        current = millis
    }
}

/**
 * The two-sided game clock.
 *
 * Replaces the reference's `setInterval(() => game.whiteTime--, 1000)` with elapsed-time
 * arithmetic, which fixes three things that model gets wrong:
 *
 * 1. **Backgrounding.** A paused Android activity receives no ticks, so an interval clock either
 *    freezes while the opponent waits or drains arbitrarily depending on lifecycle timing. Here
 *    remaining time is computed from [TimeSource.nowMillis] on demand: returning to the app after
 *    five minutes in the recents list subtracts exactly five minutes.
 * 2. **Drift.** Interval callbacks fire late; over a 10-minute match the error accumulates.
 * 3. **Persistence.** [snapshot] records banked time plus the running side, so a process death
 *    resumes honestly — see `ActiveGameSnapshot`.
 *
 * Unlimited time control is represented by [isUnlimited] being true, in which case no side is
 * ever running and every remaining-time query returns [UNLIMITED].
 */
class ChessClock(
    whiteRemainingMillis: Long = UNLIMITED,
    blackRemainingMillis: Long = UNLIMITED,
    unlimited: Boolean = false,
    private val timeSource: TimeSource = SystemTimeSource
) {
    private var whiteBank = whiteRemainingMillis
    private var blackBank = blackRemainingMillis
    private var unlimitedMode = unlimited

    /** Side currently burning time, or null when paused, finished or unlimited. */
    private var runningSide: Color? = null
    private var runningSinceMillis: Long = 0L

    /** True when time control is Unlimited; flag fall is then impossible. */
    val isUnlimited: Boolean get() = unlimitedMode

    /** Remaining time for [color], deducting whatever the running side has spent so far. */
    fun remainingMillis(color: Color): Long {
        if (unlimitedMode) return UNLIMITED
        val bank = if (color == Color.WHITE) whiteBank else blackBank
        if (runningSide != color) return bank
        val spent = elapsedForRunningSide()
        return (bank - spent).coerceAtLeast(0L)
    }

    /** Start or resume counting for [color], banking the other side's elapsed time first. */
    fun startFor(color: Color) {
        if (unlimitedMode) return
        bank()
        runningSide = color
        runningSinceMillis = timeSource.nowMillis()
    }

    /** Fold the running side's elapsed time into its bank and stop counting. */
    fun pause() {
        if (unlimitedMode) return
        bank()
        runningSide = null
        runningSinceMillis = 0L
    }

    /** True when [color] has run out. Always false for unlimited play. */
    fun flagFell(color: Color): Boolean {
        if (unlimitedMode) return false
        return remainingMillis(color) <= 0L
    }

    /** The side that ran out, or null if both still have time. */
    fun flaggedSide(): Color? {
        if (unlimitedMode) return null
        if (remainingMillis(Color.WHITE) <= 0L) return Color.WHITE
        if (remainingMillis(Color.BLACK) <= 0L) return Color.BLACK
        return null
    }

    /** Whether a side is currently burning time. */
    val isRunning: Boolean get() = !unlimitedMode && runningSide != null

    /** The side currently burning time. */
    val activeSide: Color? get() = if (unlimitedMode) null else runningSide

    /**
     * Snapshot for Undo and for saving.
     *
     * Both clocks are read through [remainingMillis], so the running side's in-flight time is
     * folded in. Undo then restores both sides — the reference left the decremented side's clock
     * burned after an Undo, which is the D2 fix.
     */
    fun snapshot(): ClockSnapshot = ClockSnapshot(
        whiteRemainingMillis = remainingMillis(Color.WHITE),
        blackRemainingMillis = remainingMillis(Color.BLACK),
        runningSide = runningSide,
        unlimited = unlimitedMode
    )

    /**
     * Restore a [snapshot]. The restored side resumes from *now*, not from the instant the
     * snapshot was taken, so time spent outside the game (a dialog, a paused activity, an Undo
     * button hunt) is not charged to anyone.
     */
    fun restore(snapshot: ClockSnapshot) {
        unlimitedMode = snapshot.unlimited
        whiteBank = snapshot.whiteRemainingMillis
        blackBank = snapshot.blackRemainingMillis
        if (snapshot.unlimited) {
            runningSide = null
            runningSinceMillis = 0L
        } else {
            runningSide = snapshot.runningSide
            runningSinceMillis = timeSource.nowMillis()
        }
    }

    /**
     * Load a saved game's clocks.
     *
     * @param savedAtElapsedRealtime the value of the time source when the game was persisted.
     *   The gap between then and now is charged only to [ActiveGameSnapshot.runningSide], which
     *   is the honest interpretation of "the clock kept running while the app was closed".
     *   Passing null treats the game as saved while paused, so nothing is charged.
     */
    fun loadSaved(
        snapshot: ClockSnapshot,
        savedAtElapsedRealtime: Long?
    ) {
        restore(snapshot)
        if (unlimitedMode) return
        val at = savedAtElapsedRealtime ?: return
        val side = runningSide ?: return
        val gap = (timeSource.nowMillis() - at).coerceAtLeast(0L)
        if (side == Color.WHITE) {
            whiteBank = (whiteBank - gap).coerceAtLeast(0L)
        } else {
            blackBank = (blackBank - gap).coerceAtLeast(0L)
        }
        runningSinceMillis = timeSource.nowMillis()
    }

    private fun elapsedForRunningSide(): Long =
        (timeSource.nowMillis() - runningSinceMillis).coerceAtLeast(0L)

    /**
     * Fold the running side's elapsed time into its bank. Idempotent: it resets
     * [runningSinceMillis] to now, so a second call deducts nothing further.
     */
    private fun bank() {
        val side = runningSide ?: return
        val spent = elapsedForRunningSide()
        if (side == Color.WHITE) {
            whiteBank = (whiteBank - spent).coerceAtLeast(0L)
        } else {
            blackBank = (blackBank - spent).coerceAtLeast(0L)
        }
        runningSinceMillis = timeSource.nowMillis()
    }

    companion object {
        /** Sentinel meaning "no time limit". */
        const val UNLIMITED = Long.MAX_VALUE

        /** Build a clock from a time control in minutes; 0 minutes means unlimited. */
        fun forMinutes(minutes: Int, timeSource: TimeSource = SystemTimeSource): ChessClock =
            if (minutes == 0) {
                ChessClock(unlimited = true, timeSource = timeSource)
            } else {
                val ms = minutes * 60_000L
                ChessClock(
                    whiteRemainingMillis = ms,
                    blackRemainingMillis = ms,
                    unlimited = false,
                    timeSource = timeSource
                )
            }
    }
}

/** Serializable clock state for Undo entries and saved games. */
data class ClockSnapshot(
    val whiteRemainingMillis: Long,
    val blackRemainingMillis: Long,
    val runningSide: Color?,
    val unlimited: Boolean
)

/**
 * Format remaining time like the reference's `formatTime`: `MM:SS`, or `∞` for unlimited.
 *
 * Saturates at 99:59 so the fixed-width clock box never reflows on a 180-minute custom control,
 * and clamps negatives to `00:00` because a flagged clock is only zeroed after the fact.
 */
fun formatClock(remainingMillis: Long): String {
    if (remainingMillis == ChessClock.UNLIMITED) return "∞"
    val cappedSeconds = (remainingMillis.coerceAtLeast(0L) / 1000L).coerceAtMost(99L * 60 + 59)
    return "%02d:%02d".format(cappedSeconds / 60, cappedSeconds % 60)
}

/**
 * Decide a flag-fall result.
 *
 * The reference always awarded the game to the player still on the clock. FIDE rule C4 instead
 * declares a draw when the player who did not flag could not possibly deliver mate from the
 * position — bare kings, or king and bishop alone. That is the behaviour used here (decision D3,
 * "all four"), because otherwise a K-vs-K endgame ends in an arbitrary win for whoever hesitated
 * less.
 *
 * @param positionCanMateOpponent false when the non-flagging side has no mating force
 * @return the winning colour, or null for a draw
 */
fun flagFallWinner(flagged: Color, positionCanMateOpponent: Boolean): Color? =
    if (positionCanMateOpponent) flagged.opposite else null
