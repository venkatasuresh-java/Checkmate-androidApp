package com.developersstop.checkmate.domain.metrics

import android.util.Log
import com.developersstop.checkmate.domain.TimeSource
import java.util.concurrent.ConcurrentHashMap

/**
 * Debug-only performance telemetry: startup, the lazy history list, and played-match length.
 *
 * Why this exists: nothing in `app/src/main` measured anything before, so "is startup slow" and "is
 * the history list slow" could only be argued from logcat noise like
 * `Skipped 216 frames! The application may be doing too much work on its main thread`. Three
 * numbers against a stable tag make a regression visible instead of inferred.
 *
 * Three design constraints:
 *
 * 1. **Nothing ships in release.** [debugOnly] comes from `BuildConfig.DEBUG` at the container, and
 *    every public method returns before touching [log] when it is false. Not rate-limited-then-logged
 *    — an early return, so a release build pays one boolean test.
 * 2. **One timebase, and it is not the frame clock's.** Every duration is the difference of two
 *    [android.os.SystemClock.elapsedRealtime] readings — the same source
 *    [com.developersstop.checkmate.domain.SystemTimeSource] already uses for the game clock. Callers
 *    therefore sample `elapsedRealtime()` *inside* the frame callback instead of returning
 *    `withFrameMillis`'s own argument: Choreographer's frame time is in the `System.nanoTime()`
 *    base, and subtracting a nano-based frame time from an `elapsedRealtime` mark produces a
 *    plausible-looking but meaningless number (typically billions of milliseconds, clamped to zero by
 *    the [coerceAtLeast] below — which would silently report "0 ms" for every measurement).
 *    Keeping one base is what makes the numbers comparable across runs.
 * 3. **No spam from scrolling.** Lazy-list reports are dropped when name and item count match the
 *    last one reported, because navigating Home → History → Review → back re-composes the same list
 *    and would otherwise emit an identical line per round-trip. A changed count always reports.
 *
 * [timeSource] and [log] are injectable so the arithmetic and the rate limit are unit-testable on
 * the JVM without Robolectric and without writing to a real device log.
 */
class PerfTelemetry(
    private val debugOnly: Boolean,
    private val timeSource: TimeSource = com.developersstop.checkmate.domain.SystemTimeSource,
    private val log: (String) -> Unit = { message -> Log.d(TAG, message) }
) {

    /** Last reported item count per list name. Absent means "never reported". */
    private val lastReportedCount = ConcurrentHashMap<String, Int>()

    /**
     * Logs the span from [Application][android.app.Application]` onCreate` to the first composed
     * frame of the app root.
     *
     * Deliberately measured from the container creation rather than from
     * [android.app.Activity.onCreate]: the container owns the lazily created database and DataStore,
     * and the first frame is what the splash hand-off actually waits for, so this is the span the
     * user perceives.
     *
     * @param appCreatedElapsedMillis the [timeSource] reading taken when the container was built.
     * @param firstFrameElapsedMillis the [timeSource] reading sampled inside the first frame of the
     *   app root (not the frame timestamp itself — see the timebase note above).
     */
    fun trackColdStart(appCreatedElapsedMillis: Long, firstFrameElapsedMillis: Long) {
        if (!debugOnly) return
        val duration = (firstFrameElapsedMillis - appCreatedElapsedMillis).coerceAtLeast(0L)
        log("cold-start ${duration}ms (appCreated -> first frame)")
    }

    /**
     * Logs one visit to a lazy list: how many items it is about to compose and how long the first
     * frame after composition took.
     *
     * @param name stable label for the list, e.g. `"history"`.
     * @param itemCount entries the list will compose, after filtering.
     * @param composedAtElapsedMillis the [timeSource] reading taken when the list started composing.
     * @param firstFrameElapsedMillis the [timeSource] reading sampled inside the first frame that
     *   drew it.
     */
    fun trackLazyList(
        name: String,
        itemCount: Int,
        composedAtElapsedMillis: Long,
        firstFrameElapsedMillis: Long
    ) {
        if (!debugOnly) return
        val duration = (firstFrameElapsedMillis - composedAtElapsedMillis).coerceAtLeast(0L)
        val previous = lastReportedCount.put(name, itemCount)
        if (previous == itemCount) {
            // Same list, same size: a navigation round-trip, not new information.
            log("lazy-list $name n=$itemCount firstFrameMs=$duration (unchanged, repeat)")
            return
        }
        log("lazy-list $name n=$itemCount firstFrameMs=$duration")
    }

    /**
     * Logs a finished match: how long it ran and how many plies it took.
     *
     * The gameplay-side baseline next to the UI numbers. [startedElapsedMillis] is the [timeSource]
     * reading when the session was adopted, so a backgrounded match is counted in real elapsed time
     * exactly as [com.developersstop.checkmate.domain.ChessClock] counts it.
     */
    fun trackMatchPlayed(
        startedElapsedMillis: Long,
        moves: Int,
        outcomeLabel: String,
        reasonLabel: String
    ) {
        if (!debugOnly) return
        val durationMillis = (timeSource.nowMillis() - startedElapsedMillis).coerceAtLeast(0L)
        val seconds = durationMillis / 1000.0
        val perMove = if (moves > 0) durationMillis / 1000.0 / moves else 0.0
        log(
            "match played %.1fs, %d moves, %.2fs/move, result=%s by %s"
                .format(seconds, moves, perMove, outcomeLabel, reasonLabel)
        )
    }

    /**
     * Drops the lazy-list rate-limit state so the next report for every list prints even when its
     * count has not changed. Called when the data behind a list changed meaningfully (clear history),
     * where a repeat-count line would hide the fact that the list is now empty.
     */
    fun resetLazyListReports() {
        lastReportedCount.clear()
    }

    private companion object {
        const val TAG = "checkmate.perf"
    }
}
