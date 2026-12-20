package com.developersstop.checkmate.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.developersstop.checkmate.AppContainer
import com.developersstop.checkmate.R
import com.developersstop.checkmate.data.repository.HistoryEntry
import com.developersstop.checkmate.data.repository.HistoryStats
import com.developersstop.checkmate.domain.session.MatchOutcome
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * History screen state — the port of the reference's `renderHistory` plus its filter cycle.
 *
 * The reference seeded 24 fake games on first launch so the screen never looked empty. This build
 * deliberately ships an empty list with an empty-state card instead, because the numbers must come
 * from games actually played (the "all features real" decision).
 *
 * One subscription is live at a time: the entries [Job] is cancelled and re-launched whenever the
 * filter changes, rather than stacking a new collector per click (an earlier draft of this file did
 * exactly that — every "filter" tap would have leaked one infinite collector).
 */
class HistoryViewModel(private val container: AppContainer) : ViewModel() {

    /**
     * All writes go through [MutableStateFlow.update] rather than `_state.value = _state.value.copy(...)`.
     *
     * `value = value.copy(...)` is a read-modify-write, and this ViewModel has three collectors on
     * different queries — settings, the stats count, and the entries list — that all write this state.
     * On a cold database those queries complete within milliseconds of each other, so a stats emission
     * that read the state before the entries emission published its list would write back
     * `entries = [], loading = true` on top of it: the rows are in the database, but the screen is
     * stuck on the loading placeholder until something else re-triggers the query. `update` compares
     * and retries, so no collector can clobber another collector's field.
     */
    private val _state = MutableStateFlow(HistoryUiState())
    val state: StateFlow<HistoryUiState> = _state.asStateFlow()

    /** Filter cycle order, exactly the reference's `cycleHistoryFilter` sequence. */
    private val filterOrder =
        listOf<MatchOutcome?>(null, MatchOutcome.WHITE_WON, MatchOutcome.BLACK_WON, MatchOutcome.DRAW)

    private var entriesJob: Job? = null

    init {
        viewModelScope.launch {
            container.settingsStore.settings.collect { settings ->
                _state.update { current -> current.copy(bookmarkedRules = settings.rulesBookmarked) }
            }
        }

        // Refresh the stats strip whenever a game is recorded. The entries flow below updates the
        // list itself; the counts are a separate query so the strip also reflects filter changes.
        viewModelScope.launch {
            container.historyRepository.observeEntries().collect {
                _state.update { current -> current.copy(stats = container.historyRepository.stats()) }
            }
        }

        startEntriesCollection(null)
    }

    /** Advance the filter chip through all → White → Black → Draw → all. */
    fun cycleFilter() {
        val current = _state.value.filter
        val next = filterOrder[(filterOrder.indexOf(current) + 1) % filterOrder.size]
        _state.update { current -> current.copy(filter = next) }
        startEntriesCollection(next)
    }

    /**
     * Drop the filter outright.
     *
     * The cycle alone requires up to three taps to get back to "all" from a filter, which is poor
     * recovery when the screen is showing "no matches"; the empty state and the filter line both offer
     * this instead.
     */
    fun clearFilter() {
        if (_state.value.filter == null) return
        _state.update { current -> current.copy(filter = null) }
        startEntriesCollection(null)
    }

    private fun startEntriesCollection(filter: MatchOutcome?) {
        entriesJob?.cancel()
        entriesJob = viewModelScope.launch {
            if (filter == null) {
                container.historyRepository.observeEntries().collect { entries ->
                    _state.update { current -> current.copy(loading = false, entries = entries) }
                }
            } else {
                container.historyRepository.observeEntriesFor(filter).collect { entries ->
                    _state.update { current -> current.copy(loading = false, entries = entries) }
                }
            }
        }
    }

    /** Clear all records, matching the reference's footer link and settings row. */
    fun clearHistory() {
        viewModelScope.launch {
            container.historyRepository.clearAll()
            // The counters key their rate limit on item count; a cleared table must reset that, or the
            // empty list would be reported as "unchanged, repeat" against the previous count.
            container.perfTelemetry.resetLazyListReports()
            _state.update { current -> current.copy(entries = emptyList(), stats = HistoryStats(0, 0, 0, 0)) }
        }
    }

    /**
     * Load one stored game for the review screen. Returns null when the id is unknown or the row
     * is unreadable — the screen shows its "no data" frame either way.
     */
    suspend fun loadForReplay(gameId: Long): com.developersstop.checkmate.data.repository.ReplayableGame? =
        container.historyRepository.loadForReplay(gameId)
}

/** History screen state. */
data class HistoryUiState(
    val loading: Boolean = true,
    val entries: List<HistoryEntry> = emptyList(),
    val stats: HistoryStats = HistoryStats(0, 0, 0, 0),
    /** null shows every outcome; otherwise only that outcome's rows. */
    val filter: MatchOutcome? = null,
    val bookmarkedRules: Boolean = false
) {
    /**
     * String resource for the active filter's label.
     *
     * A resource id rather than a String: the label is UI copy and must live in strings.xml beside the
     * filter line that prints it, and an id can be asserted in a plain JVM unit test without Compose.
     * Use [filterLabelResFor] to resolve the id for a filter that is not this state's own.
     */
    val filterLabelRes: Int get() = filterLabelResFor(filter)

    companion object {
        /** Resource label for any filter, including the null "all" state. */
        fun filterLabelResFor(filter: MatchOutcome?): Int = when (filter) {
            null -> R.string.filter_all
            MatchOutcome.WHITE_WON -> R.string.filter_white_won
            MatchOutcome.BLACK_WON -> R.string.filter_black_won
            MatchOutcome.DRAW -> R.string.filter_draw
        }
    }
}
