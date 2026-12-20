package com.developersstop.checkmate

import com.developersstop.checkmate.domain.FakeTimeSource
import com.developersstop.checkmate.domain.metrics.PerfTelemetry
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * Performance telemetry: the arithmetic, the release silence and the lazy-list rate limit.
 *
 * These are the three properties that make the numbers trustworthy, and all three are invisible at
 * the call site: a mixed timebase would report a plausible-looking number, a missing debug gate would
 * log in release, and an unthrottled list report would flood logcat on every scroll. Each is asserted
 * against an injected [FakeTimeSource] and a captured log sink, so no device and no Robolectric are
 * involved.
 */
class PerfTelemetryTest {

    private val time = FakeTimeSource(current = 1_000L)
    private val lines = mutableListOf<String>()
    private val telemetry = PerfTelemetry(debugOnly = true, timeSource = time, log = lines::add)

    @Test
    fun `cold start reports the elapsed span`() {
        telemetry.trackColdStart(appCreatedElapsedMillis = 1_000L, firstFrameElapsedMillis = 1_620L)

        assertThat(lines).hasSize(1)
        assertThat(lines.single()).contains("cold-start 620ms")
    }

    @Test
    fun `cold start clamps a backwards clock instead of reporting a negative`() {
        // Guard against the failure mode the single-timebase rule exists to prevent: subtracting a
        // nano-based frame timestamp from an elapsedRealtime mark yields a huge negative value.
        telemetry.trackColdStart(appCreatedElapsedMillis = 9_000L, firstFrameElapsedMillis = 1_000L)

        assertThat(lines.single()).contains("cold-start 0ms")
    }

    @Test
    fun `telemetry is silent when debugOnly is false`() {
        val release = PerfTelemetry(debugOnly = false, timeSource = time, log = lines::add)

        release.trackColdStart(1_000L, 2_000L)
        release.trackLazyList("history", 4, 1_000L, 1_200L)
        release.trackMatchPlayed(startedElapsedMillis = 0L, moves = 20, outcomeLabel = "White won", reasonLabel = "Checkmate")

        assertThat(lines).isEmpty()
    }

    @Test
    fun `lazy list reports its count and first frame duration`() {
        telemetry.trackLazyList(
            name = "history",
            itemCount = 5,
            composedAtElapsedMillis = 2_000L,
            firstFrameElapsedMillis = 2_048L
        )

        assertThat(lines.single()).contains("lazy-list history n=5 firstFrameMs=48")
    }

    @Test
    fun `a repeat of the same list and count is marked as a repeat`() {
        telemetry.trackLazyList("history", 5, 2_000L, 2_048L)
        telemetry.trackLazyList("history", 5, 5_000L, 5_030L)

        assertThat(lines).hasSize(2)
        assertThat(lines[0]).doesNotContain("repeat")
        assertThat(lines[1]).contains("unchanged, repeat")
    }

    @Test
    fun `a changed count is reported as new even for the same list`() {
        telemetry.trackLazyList("history", 5, 2_000L, 2_048L)
        telemetry.trackLazyList("history", 6, 3_000L, 3_048L)

        assertThat(lines[1]).contains("n=6")
        assertThat(lines[1]).doesNotContain("repeat")
    }

    @Test
    fun `different lists do not share rate-limit state`() {
        telemetry.trackLazyList("history", 5, 2_000L, 2_048L)
        telemetry.trackLazyList("moves", 5, 2_000L, 2_048L)

        assertThat(lines[1]).contains("lazy-list moves n=5")
        assertThat(lines[1]).doesNotContain("repeat")
    }

    @Test
    fun `reset lets a cleared list report again`() {
        telemetry.trackLazyList("history", 0, 2_000L, 2_048L)
        telemetry.resetLazyListReports()
        telemetry.trackLazyList("history", 0, 4_000L, 4_010L)

        assertThat(lines[1]).doesNotContain("repeat")
    }

    @Test
    fun `match length is measured from the time source`() {
        time.setTo(10_000L)
        telemetry.trackMatchPlayed(
            startedElapsedMillis = 4_000L,
            moves = 12,
            outcomeLabel = "White won",
            reasonLabel = "Checkmate"
        )

        val line = lines.single()
        assertThat(line).contains("6.0s")
        assertThat(line).contains("12 moves")
        assertThat(line).contains("0.50s/move")
        assertThat(line).contains("result=White won by Checkmate")
    }

    @Test
    fun `a zero-move match reports no per-move average rather than dividing by zero`() {
        time.setTo(5_000L)
        telemetry.trackMatchPlayed(
            startedElapsedMillis = 5_000L,
            moves = 0,
            outcomeLabel = "Draw",
            reasonLabel = "Agreement"
        )

        assertThat(lines.single()).contains("0 moves")
        assertThat(lines.single()).contains("0.00s/move")
    }
}
