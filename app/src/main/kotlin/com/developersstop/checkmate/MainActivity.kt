package com.developersstop.checkmate

import android.os.SystemClock
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.developersstop.checkmate.navigation.CheckmateNavHost
import com.developersstop.checkmate.navigation.Routes
import androidx.compose.foundation.layout.Row
import com.developersstop.checkmate.ui.adaptive.WidthBand
import com.developersstop.checkmate.ui.components.AppTopBar
import com.developersstop.checkmate.ui.components.BottomNavBar
import com.developersstop.checkmate.ui.components.NavRail
import com.developersstop.checkmate.ui.game.GameViewModel
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.BoardPalette
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * The single Activity. Everything else is Compose destinations.
 *
 * Splash: the manifest points at `Theme.CheckMate.Splash`, so [installSplashScreen] hands off to
 * the normal theme once the first frame is ready.
 *
 * Edge-to-edge: `enableEdgeToEdge` draws under the status and navigation bars, which is what the
 * reference's `100dvh` app shell implied; the Scaffold's insets padding keeps content clear.
 *
 * Navigation chrome: the reference showed the brand top bar only on Home and the two-tab bottom
 * bar everywhere except during a live match, so that behaviour is reproduced by reading the current
 * back-stack entry rather than by giving each screen its own chrome.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as CheckmateApp).container

        setContent {
            // The board palette is a persisted setting, so the theme is rebuilt from the current
            // value; every surface reads it through CompositionLocal.
            val settings by container.settingsStore.settings.collectAsState(initial = container.currentSettings)
            val palette: BoardPalette = settings.boardPalette

            CheckmateTheme(boardPalette = palette) {
                // Cold start: container creation (which is where the database and the DataStore are
                // first touched) through the first frame the splash hand-off waits for. The frame time
                // is sampled as elapsedRealtime *inside* the callback rather than reading the value
                // withFrameMillis passes — that value is a frame-clock timestamp, a different timebase.
                // See PerfTelemetry's "one timebase" note.
                if (!coldStartReported) {
                    LaunchedEffect(Unit) {
                        coldStartReported = true
                        withFrameMillis {
                            container.perfTelemetry.trackColdStart(
                                appCreatedElapsedMillis = container.appCreatedElapsedMillis,
                                firstFrameElapsedMillis = SystemClock.elapsedRealtime()
                            )
                        }
                    }
                }
                CheckmateRoot(container = container)
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // The container outlives the Activity (Application scope), so nothing is released here;
        // the audio engine's teardown happens in CheckmateApp.onTerminate.
    }

    private companion object {
        /**
         * Guards the cold-start line so it prints once per process.
         *
         * `onCreate` runs again after a configuration change, and a config-change "startup" is not a
         * cold start: the process, the JIT profile and the warm database are already up. Reporting
         * it as one would make the metric unusable for comparison.
         */
        @Volatile
        var coldStartReported = false
    }
}

@Composable
private fun CheckmateRoot(container: AppContainer) {
    val navController = rememberNavController()

    // Activity scope, deliberately: the match is created from Home (startMatch) and played on the
    // Game destination. Creating it per destination gave Game a fresh instance with no session, so
    // "Start match" landed on an empty board.
    val gameViewModel: GameViewModel =
        viewModel(factory = GameViewModel.Factory(container))
    // Hosted here rather than per screen: the match screen raises snackbar messages ("PGN copied"),
    // and the host has to survive the destination that produced them long enough to show one.
    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: Routes.HOME

    val inLiveMatch = route == Routes.GAME
    // The reference hid the footer navigation during a match and on review of a stored game.
    val showNav = !inLiveMatch && !route.startsWith("review/")

    val navigateToHistory: () -> Unit = {
        navController.navigate(Routes.HISTORY) {
            launchSingleTop = true
            popUpTo(Routes.HOME) { saveState = true }
        }
    }
    val navigateToRules: () -> Unit = {
        navController.navigate(Routes.RULES) {
            launchSingleTop = true
            popUpTo(Routes.HOME) { saveState = true }
        }
    }

    val statusInsetTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

    // The two tabs live in a left-hand rail on wide windows (medium / expanded bands) and in the
    // footer bar on compact ones, so a 10" tablet or a desktop window does not waste its bottom
    // edge on a two-item bar. Both share the same [navController], which is the whole reason the
    // controller is created here in the Activity rather than per destination: a footer tab and a
    // rail tab must navigate the identical graph.
    val wideWindow = CheckmateTheme.window.widthBand != WidthBand.Compact

    if (wideWindow) {
        Scaffold(
            containerColor = AppColors.BgApp,
            topBar = {
                // Same zero-height, inset-reserving top bar as the compact path; see its comment.
                Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // All four edges, not just the top. Rotating the device moves the system bars to the
                    // *horizontal* edges: in landscape on a 2400x1080 display the navigation-bar inset
                    // measures as ITYPE_NAVIGATION_BAR frame=[1519,0][1600,720] — a 48.dp band down the
                    // right edge carrying the back gesture. Padding only the top drew every screen's
                    // header row underneath it, and a control that lands inside that band never receives
                    // its own tap: the system gesture takes it. Firebase Robo's four landscape home
                    // launches were all taps at (1545, 91) — inside that band — each recorded by the
                    // framework as TaplEvents onOverviewToggle rather than as a click on the app's
                    // control. The compact path already pads the vertical edges for the same reason;
                    // wide windows need the horizontal ones because that is where the bars moved to.
                    .padding(innerPadding),
            ) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (showNav) {
                        NavRail(
                            modifier = Modifier.padding(top = statusInsetTop),
                            currentRoute = route,
                            onHistory = navigateToHistory,
                            onRules = navigateToRules
                        )
                    }
                    CheckmateNavHost(
                        navController = navController,
                        container = container,
                        gameViewModel = gameViewModel,
                        snackbarHostState = snackbarHostState
                    )
                }
            }
        }
    } else {
        Scaffold(
            containerColor = AppColors.BgApp,
            topBar = {
                // Every screen draws its own header row (brand + gear on Home, Back/title/filter on
                // History, pause/sound/flip on the match). With a zero-height top bar the Scaffold
                // reported no top inset, so those rows landed under the 128px status bar and their
                // taps were swallowed by the system - Settings and Back were unreachable. Reserving the
                // status-bar height here insets every header without adding a second header.
                Spacer(modifier = Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showNav) {
                    BottomNavBar(
                        // The two-tab bar is not a Material NavigationBar, so it does not consume the
                        // system navigation-bar inset by itself; without this the tabs sit under the
                        // gesture pill and their taps are swallowed by the system.
                        modifier = Modifier.padding(
                            bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        ),
                        currentRoute = route,
                        onHistory = navigateToHistory,
                        onRules = navigateToRules
                    )
                }
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // Both system-bar insets: padding only the top left the Scaffold's bottom bar drawn
                    // over the app's own content on a 1080x2400 display.
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding()
                    )
            ) {
                // One shared controller: the bottom bar and the graph must be the same NavController,
                // otherwise navigate() hits a controller whose graph was never set and crashes.
                CheckmateNavHost(
                    navController = navController,
                    container = container,
                    gameViewModel = gameViewModel,
                    snackbarHostState = snackbarHostState
                )
            }
        }
    }
}
