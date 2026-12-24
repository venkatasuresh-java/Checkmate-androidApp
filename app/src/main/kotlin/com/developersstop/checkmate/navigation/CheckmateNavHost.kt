package com.developersstop.checkmate.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import com.developersstop.checkmate.AppContainer
import com.developersstop.checkmate.domain.session.ReviewEntry
import com.developersstop.checkmate.ui.game.GameScreen
import com.developersstop.checkmate.ui.game.GameViewModel
import com.developersstop.checkmate.ui.history.HistoryScreen
import com.developersstop.checkmate.ui.history.HistoryViewModel
import com.developersstop.checkmate.ui.history.ReviewScreen
import com.developersstop.checkmate.ui.home.HomeScreen
import com.developersstop.checkmate.ui.home.HomeViewModel
import com.developersstop.checkmate.ui.rules.RulesScreen
import com.developersstop.checkmate.ui.settings.SettingsScreen
import com.developersstop.checkmate.ui.settings.SettingsViewModel

/**
 * Navigation graph — the port of the reference's `navigate(screenId)` switch.
 *
 * The web app kept one global `game` object and re-rendered whichever screen was active. Here the
 * graph owns five destinations plus a per-record review route. The bottom bar is part of
 * [MainActivity]'s scaffold, not the graph, because the reference showed it on every screen except
 * during a live match — so the scaffold's controller is passed in here rather than a second one
 * being created. Two controllers meant the bottom bar navigated a NavController that had no graph
 * set ("Cannot navigate to history. Navigation graph has not been set") and the chrome logic could
 * never read the live-match route.
 *
 * [gameViewModel] is likewise created once by [MainActivity] and passed in: the session is adopted
 * on Home through [GameViewModel.startMatch] and played on the Game destination, so both must see
 * the same instance.
 */
@Composable
fun CheckmateNavHost(
    navController: NavHostController,
    container: AppContainer,
    gameViewModel: GameViewModel,
    snackbarHostState: SnackbarHostState
) {
    NavHost(navController = navController, startDestination = Routes.HOME) {

        composable(Routes.HOME) {
            val homeViewModel: HomeViewModel = viewModel(factory = viewModelFactory { HomeViewModel(container) })

            // Home is kept on the back stack under a match, and its ViewModel is retained for that
            // entry, so it must re-read the saved game on each visit: pausing a match (which writes
            // the autosave) or finishing one (which clears it) has to be reflected by the resume
            // card, and settings emissions alone never arrive.
            LaunchedEffect(Unit) {
                homeViewModel.refreshResume()
            }

            // Re-collect settings each time Home is visited so the Start button reflects any
            // default-time or name changes made in Settings since the last visit.
            val settings by container.settingsStore.settings.collectAsState(
                initial = container.currentSettings
            )

            HomeScreen(
                viewModel = homeViewModel,
                onStartMatch = {
                    val config = homeViewModel.buildMatchConfig()
                    gameViewModel.startMatch(
                        whiteName = config.whiteName,
                        blackName = config.blackName,
                        minutes = config.minutes,
                        settings = settings
                    )
                    navController.navigate(Routes.GAME) {
                        // No stacking Home under Game: back from a match should not re-enter Setup.
                        popUpTo(Routes.HOME) { inclusive = false }
                    }
                },
                onResumeMatch = {
                    navController.navigate(Routes.GAME)
                },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) }
            )
        }

        composable(Routes.GAME) {
            // Resume first visit to this destination; a session adopted by Start Match is already
            // present, in which case resumeSavedMatch finds the just-saved snapshot — which would
            // restart it. So only load when there is no session yet.
            LaunchedEffect(Unit) {
                gameViewModel.resumeIfNoSession()
            }

            // The ViewModel outlives this destination (it is Activity scoped), so the clocks have to
            // be banked on the way out: leaving for Settings or History would otherwise keep
            // counting down a board nobody is looking at.
            DisposableEffect(Unit) {
                gameViewModel.onResumeBoard()
                onDispose { gameViewModel.onPauseBoard() }
            }

            GameScreen(
                viewModel = gameViewModel,
                snackbarHostState = snackbarHostState,
                onPauseAndExit = {
                    gameViewModel.pauseAndSave()
                    navController.popBackStack(Routes.HOME, inclusive = false)
                },
                onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                onReviewEntered = { entry ->
                    // Decision D6 handled inside the screen's exit path; nothing to navigate to
                    // here because in-match review happens on the same screen.
                },
                onNewGame = {
                    // Restart in place: same players, same time control, opening position, fresh
                    // clocks, empty move list. GameViewModel.restartMatch builds a new session and
                    // adopt() closes the result modal, so the player stays on the board. The
                    // decided match is already in history; the outgoing session is replaced rather
                    // than merely cleared, which is what kept the finished game from being handed
                    // back to the next visit.
                    gameViewModel.restartMatch()
                },
                onExitReview = { entry ->
                    when (entry) {
                        ReviewEntry.HISTORY ->
                            navController.popBackStack(Routes.HISTORY, inclusive = false)
                        // D6: review from the result modal returns to the result modal, not to a
                        // bare board the player has already seen.
                        ReviewEntry.GAME_OVER_MODAL -> gameViewModel.showResultModal()
                        ReviewEntry.GAME_SCREEN -> Unit
                    }
                }
            )
        }

        composable(Routes.HISTORY) {
            val historyViewModel: HistoryViewModel =
                viewModel(factory = viewModelFactory { HistoryViewModel(container) })

            HistoryScreen(
                viewModel = historyViewModel,
                perfTelemetry = container.perfTelemetry,
                onBack = { navController.popBackStack() },
                onReview = { recordId ->
                    navController.navigate(Routes.review(recordId))
                }
            )
        }

        composable(Routes.REVIEW) { backStackEntry ->
            val recordId = backStackEntry.arguments?.getString("recordId")?.toLongOrNull() ?: 0L

            // Reuse the History destination's ViewModel whenever History is on the back stack.
            //
            // Building a second instance here meant that opening a replay started all three of
            // History's collectors (settings, stats, entries) to serve a single call —
            // loadForReplay(gameId) — and that the record list was re-queried on the way back.
            // getBackStackEntry reaches the History entry's own ViewModelStore, which already holds
            // the instance that screen created: a NavBackStackEntry is a ViewModelStoreOwner, so this
            // is the same mechanism MainActivity uses to keep one Activity-scoped GameViewModel.
            // getBackStackEntry throws when the route is absent, which is the deep-link case (and the
            // reason this is not an unconditional call); then the review entry owns its own instance.
            val historyEntry = runCatching { navController.getBackStackEntry(Routes.HISTORY) }.getOrNull()
            val owner: androidx.lifecycle.ViewModelStoreOwner = historyEntry ?: backStackEntry
            val historyViewModel = sharedHistoryViewModel(owner, container)

            ReviewScreen(
                gameId = recordId,
                viewModel = historyViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.RULES) {
            val settingsViewModel: SettingsViewModel =
                viewModel(factory = viewModelFactory { SettingsViewModel(container) })
            RulesScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() }
            )
        }

        composable(Routes.SETTINGS) {
            val settingsViewModel: SettingsViewModel =
                viewModel(factory = viewModelFactory { SettingsViewModel(container) })
            SettingsScreen(
                viewModel = settingsViewModel,
                onBack = { navController.popBackStack() },
                onOpenConfirmReset = {
                    // Reset statistics confirms in-place; the screen owns its dialog state.
                }
            )
        }
    }
}

/**
 * Resolves History's [HistoryViewModel] from [owner]'s own ViewModel store.
 *
 * Uses [ViewModelProvider] directly rather than the `androidx.lifecycle.viewmodel.compose.viewModel`
 * composable because the composable resolves through an ambient `LocalViewModelStoreOwner` — the
 * composable scope it is called from — and would ignore [owner]. Here the owner is chosen by the
 * caller, which is the whole point of sharing one instance between two destinations.
 *
 * When [owner] is the History back-stack entry, [ViewModelProvider] returns the instance History
 * already created and no collector is started twice; when it is the review entry (History absent), a
 * fresh instance lives in the review entry's store and is cleared when review pops off.
 */
private fun sharedHistoryViewModel(
    owner: androidx.lifecycle.ViewModelStoreOwner,
    container: AppContainer
): HistoryViewModel =
    androidx.lifecycle.ViewModelProvider(owner, viewModelFactory { HistoryViewModel(container) })
        .get(HistoryViewModel::class.java)

/**
 * Minimal factory helper so each destination can construct its ViewModel with [container] without
 * importing `ViewModelProvider.Factory` boilerplate five times.
 */
private fun <VM : androidx.lifecycle.ViewModel> viewModelFactory(
    create: () -> VM
): androidx.lifecycle.ViewModelProvider.Factory =
    object : androidx.lifecycle.ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = create() as T
    }
