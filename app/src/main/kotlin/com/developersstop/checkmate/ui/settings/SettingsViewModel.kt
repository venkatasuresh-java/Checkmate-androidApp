
package com.developersstop.checkmate.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.developersstop.checkmate.AppContainer
import com.developersstop.checkmate.data.repository.HistoryRepository
import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.ui.theme.BoardPalette
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Settings screen state.
 *
 * Collects the settings flow once and mirrors it into a [StateFlow] so the screen has a single
 * source of truth, then writes back through the store. [publish] also pushes the latest value into
 * [AppContainer], which is what lets the sound and haptics engines answer "is this enabled?" from
 * a synchronous callback in the middle of playing a move.
 */
class SettingsViewModel(
    private val container: AppContainer
) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState(loading = true))
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            container.settingsStore.settings.collect { settings ->
                container.publishSettings(settings)
                _state.value = SettingsUiState(
                    loading = false,
                    settings = settings,
                    hapticsSupported = container.hapticsSupported
                )
            }
        }
    }

    fun setAutoFlip(enabled: Boolean) = update { it.copy(autoFlip = enabled) }

    fun setMoveConfirm(enabled: Boolean) = update { it.copy(moveConfirm = enabled) }

    fun setShowLegalMoves(enabled: Boolean) = update { it.copy(showLegalMoves = enabled) }

    fun setSound(enabled: Boolean) = update { it.copy(sound = enabled) }

    /** Ignored on a device with no vibrator; the screen greys the row out instead. */
    fun setHaptics(enabled: Boolean) {
        if (!container.hapticsSupported) return
        update { it.copy(haptics = enabled) }
    }

    fun setBoardTheme(palette: BoardPalette) = update { it.copy(boardThemeId = palette.id) }

    /** Enable or disable automatic screen rotation between portrait and landscape. */
    fun setLandscapeMode(enabled: Boolean) = update { it.copy(landscapeMode = enabled) }

    /**
     * Cycle the default time control through the reference's ladder 0 → 3 → 5 → 10 → 15, which is
     * what `cycleDefaultTime` did in the web build.
     */
    fun cycleDefaultTime() = update { current ->
        current.copy(defaultMinutes = AppSettings.nextPreset(current.defaultMinutes))
    }

    fun toggleRulesBookmark() = update { it.copy(rulesBookmarked = !it.rulesBookmarked) }

    /**
     * Select the rules-screen filter pill. Not persisted: the reference always opened the rules
     * screen on Basics, and re-opening on the last category would be surprising.
     */
    fun selectRuleCategory(category: com.developersstop.checkmate.ui.rules.RuleContent.Category) {
        _state.value = _state.value.copy(selectedRuleCategory = category)
    }

    /** Wipe match history and statistics, matching the reference's "Reset Statistics" row. */
    fun resetStatistics() {
        viewModelScope.launch {
            container.historyRepository.clearAll()
            _state.value = _state.value.copy(resetMessage = "Match history cleared")
        }
    }

    fun consumeResetMessage() {
        _state.value = _state.value.copy(resetMessage = null)
    }

    private fun update(transform: (AppSettings) -> AppSettings) {
        viewModelScope.launch {
            container.settingsStore.update(transform)
        }
    }
}

/** Everything the settings screen renders. */
data class SettingsUiState(
    val loading: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val hapticsSupported: Boolean = true,

    /** Transient confirmation shown after Reset Statistics; the screen clears it. */
    val resetMessage: String? = null,

    /** Rules screen filter; held here because the bookmark lives in the same store. */
    val selectedRuleCategory: com.developersstop.checkmate.ui.rules.RuleContent.Category =
        com.developersstop.checkmate.ui.rules.RuleContent.Category.BASICS
) {
    val palette: BoardPalette get() = settings.boardPalette

    /** Board palettes offered by the chip row, in the reference's order. */
    val themeChoices: List<BoardPalette> get() = BoardPalette.All
}
