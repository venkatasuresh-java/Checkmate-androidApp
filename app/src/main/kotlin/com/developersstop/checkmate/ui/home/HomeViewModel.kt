package com.developersstop.checkmate.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.developersstop.checkmate.AppContainer
import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.domain.cleanPlayerName
import com.developersstop.checkmate.domain.timePillLabel
import com.developersstop.checkmate.domain.formatClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Home screen state and behaviour — the port of the reference's home screen logic: player names,
 * time pills, the custom timer prompt, the resume card and "Start Match".
 *
 * The reference forgot player names between sessions; this one remembers them (they persist in
 * settings), which is part of making the placeholder bits real.
 */
class HomeViewModel(private val container: AppContainer) : ViewModel() {

    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        // Settings only. The resume card is deliberately NOT refreshed here: this collector stays
        // alive for the lifetime of the destination (Home is kept on the back stack under a match),
        // so a settings emission is the only thing that would refresh it — pausing a match and
        // coming back would show no card at all. refreshResume() runs on every visit instead.
        viewModelScope.launch {
            container.settingsStore.settings.collect { settings ->
                _state.value = _state.value.copy(
                    loading = false,
                    whiteName = settings.whiteName,
                    blackName = settings.blackName,
                    selectedMinutes = settings.defaultMinutes,
                    customMinutes = null
                )
            }
        }
    }

    /**
     * Re-read the saved match, so the resume card reflects a game that was paused or finished since
     * this ViewModel was created.
     *
     * Called by the Home destination every time it is entered (see
     * [com.developersstop.checkmate.navigation.CheckmateNavHost]) — the reference's fake
     * "White to move • 08:42 vs 09:15" card is replaced by the stored clock values, and disappears
     * entirely when there is nothing stored.
     */
    fun refreshResume() {
        viewModelScope.launch { _state.update { it.copy(resume = resumeSummary()) } }
    }

    private suspend fun resumeSummary(): ResumeSummary? {
        val saved = container.activeGameStore.load() ?: return null
        return ResumeSummary(
            whiteToMove = saved.positions.lastOrNull()
                ?.sideToMove == com.developersstop.checkmate.engine.Color.WHITE,
            clockText = if (saved.clock.unlimited) {
                null
            } else {
                val white = formatClock(saved.clock.whiteRemainingMillis)
                val black = formatClock(saved.clock.blackRemainingMillis)
                "$white vs $black"
            }
        )
    }

    /** White name field changed. Persisted on start, not per keystroke. */
    fun setWhiteName(raw: String) {
        _state.value = _state.value.copy(whiteName = raw)
    }

    /** Black name field changed. */
    fun setBlackName(raw: String) {
        _state.value = _state.value.copy(blackName = raw)
    }

    /**
     * Swap the two name fields, porting `swapPlayers`. The reference also rewrote the
     * "(White)"/"(Black)" suffixes so each player's label followed them across the swap.
     */
    fun swapPlayers() {
        val current = _state.value
        _state.value = current.copy(
            whiteName = current.blackName.replace("(Black)", "(White)"),
            blackName = current.whiteName.replace("(White)", "(Black)")
        )
    }

    /** One of the five preset pills: Unlimited, 3, 5, 10, 15. */
    fun selectPreset(minutes: Int) {
        _state.value = _state.value.copy(selectedMinutes = minutes, customMinutes = null)
    }

    /** Custom timer accepted from the number prompt; 1..180 minutes. */
    fun selectCustom(minutes: Int) {
        _state.value = _state.value.copy(customMinutes = minutes)
    }

    /**
     * Start the match.
     *
     * @return the minutes the match should use, after name cleaning. The caller navigates to the
     *   game screen and calls [GameViewModel.startMatch] with these values.
     */
    fun buildMatchConfig(): MatchConfig {
        val current = _state.value
        val white = cleanPlayerName(current.whiteName, "Player 1")
        val black = cleanPlayerName(current.blackName, "Player 2")
        val minutes = current.customMinutes ?: current.selectedMinutes

        // Names and the chosen time control persist, so the next visit starts where the player
        // left off.
        viewModelScope.launch {
            container.settingsStore.update {
                it.copy(whiteName = white, blackName = black, defaultMinutes = minutes)
            }
        }

        return MatchConfig(whiteName = white, blackName = black, minutes = minutes)
    }

    /** Delete the saved game, e.g. the player dismissed the resume card. */
    fun discardSavedGame() {
        viewModelScope.launch { container.activeGameStore.clear() }
        _state.value = _state.value.copy(resume = null)
    }
}

/** What the home screen needs to start a match. */
data class MatchConfig(
    val whiteName: String,
    val blackName: String,
    val minutes: Int
)

/** The resume card's content, or null when there is nothing to resume. */
data class ResumeSummary(
    val whiteToMove: Boolean,
    /** "08:42 vs 09:15", or null for an unlimited control. */
    val clockText: String?
)

/** Home screen state. */
data class HomeUiState(
    val loading: Boolean = true,
    val whiteName: String = "Player 1 (White)",
    val blackName: String = "Player 2 (Black)",
    val selectedMinutes: Int = 10,
    /** Set when the player accepted the custom timer prompt; overrides [selectedMinutes]. */
    val customMinutes: Int? = null,
    val resume: ResumeSummary? = null
) {
    /** Minutes the Start button will use. */
    val effectiveMinutes: Int get() = customMinutes ?: selectedMinutes

    /** Label under the custom timer button when a custom value is active. */
    fun customTimerLabel(): String? = customMinutes?.let { "$it min" }

    /** Preset pills in the reference's order and labels. */
    val presets: List<Int> get() = AppSettings.TIME_PRESETS

    fun presetLabel(minutes: Int): String = timePillLabel(minutes)
}
