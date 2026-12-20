package com.developersstop.checkmate

import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.ui.history.HistoryUiState
import com.google.common.truth.Truth.assertThat
import org.junit.Test

/**
 * The history filter's visible state.
 *
 * The filter itself is a `MatchOutcome?` in [HistoryUiState] and has been in the ViewModel since the
 * first draft — but nothing rendered it, so a tap on the filter button changed the list while the
 * screen stayed identical. These tests pin the part that makes the filter legible: every state has a
 * label, the labels are distinguishable, and `loading` survives independently of the entry list.
 */
class HistoryFilterTest {

    @Test
    fun `every filter has its own label resource`() {
        val ids = listOf<MatchOutcome?>(null, MatchOutcome.WHITE_WON, MatchOutcome.BLACK_WON, MatchOutcome.DRAW)
            .map { HistoryUiState.filterLabelResFor(it) }

        // Distinct ids: if two outcomes resolved to the same string, the screen would claim a
        // Black-won filter was active while showing White-won games.
        assertThat(ids).hasSize(4)
        assertThat(ids.toSet()).hasSize(4)
    }

    @Test
    fun `the default state shows every outcome`() {
        val state = HistoryUiState()

        // Asserted through label rather than the enum directly: Truth's assertThat prefers its
        // Comparable overload for an enum, which a nullable MatchOutcome does not satisfy.
        assertThat(state.filter?.label).isNull()
        assertThat(state.filterLabelRes).isEqualTo(HistoryUiState.filterLabelResFor(null))
    }

    @Test
    fun `an active filter is reported as active`() {
        val state = HistoryUiState(filter = MatchOutcome.BLACK_WON)

        assertThat(state.filter?.label).isEqualTo(MatchOutcome.BLACK_WON.label)
        assertThat(state.filterLabelRes).isEqualTo(HistoryUiState.filterLabelResFor(MatchOutcome.BLACK_WON))
    }

    @Test
    fun `a new screen starts loading rather than empty`() {
        // This is the state that produced the bug: loading=true with an empty list rendered the
        // "No games yet" empty card for the ~1-2 s before Room's first emission, which read as an
        // empty database rather than a query in flight.
        val state = HistoryUiState()

        assertThat(state.loading).isTrue()
        assertThat(state.entries).isEmpty()
    }

    @Test
    fun `an empty result from a filter is distinguishable from no games at all`() {
        val noGamesAtAll = HistoryUiState(loading = false, entries = emptyList(), filter = null)
        val filteredToNothing = HistoryUiState(
            loading = false,
            entries = emptyList(),
            filter = MatchOutcome.DRAW
        )

        // Same list, different meaning — the screen must render "no Draw matches, show all" for the
        // second one, not the "play your first game" card.
        assertThat(noGamesAtAll.filter?.label).isNull()
        assertThat(filteredToNothing.filter?.label).isEqualTo(MatchOutcome.DRAW.label)
    }
}
