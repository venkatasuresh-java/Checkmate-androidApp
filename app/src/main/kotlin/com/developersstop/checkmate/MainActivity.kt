
package com.developersstop.checkmate

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.developersstop.checkmate.navigation.CheckmateNavHost
import com.developersstop.checkmate.navigation.Routes
import com.developersstop.checkmate.ui.adaptive.WidthBand
import com.developersstop.checkmate.ui.components.BottomNavBar
import com.developersstop.checkmate.ui.components.NavRail
import com.developersstop.checkmate.ui.game.GameViewModel
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.BoardPalette
import com.developersstop.checkmate.ui.theme.CheckmateTheme
import kotlinx.coroutines.delay

/**
 * The single Activity. Everything else is Compose destinations.
 *
 * Splash: Android displays the system splash first, followed by a custom
 * Compose splash that displays the complete brand logo without cropping.
 *
 * Edge-to-edge: enableEdgeToEdge draws under the status and navigation bars.
 *
 * Orientation: portrait is the default. The persisted Landscape Mode preference
 * allows the device sensor to rotate the Activity when enabled.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        // Start in portrait. The saved preference below can enable sensor-based rotation.
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT

        enableEdgeToEdge()

        val container = (application as CheckmateApp).container

        setContent {
            val settings by container.settingsStore.settings.collectAsState(
                initial = container.currentSettings
            )

            // Apply the persisted orientation preference whenever it changes.
            LaunchedEffect(settings.landscapeMode) {
                requestedOrientation = if (settings.landscapeMode) {
                    ActivityInfo.SCREEN_ORIENTATION_SENSOR
                } else {
                    ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                }
            }

            val palette: BoardPalette = settings.boardPalette

            CheckmateTheme(boardPalette = palette) {

                // Show the custom splash once while the app starts.
                var showCustomSplash by rememberSaveable {
                    mutableStateOf(true)
                }

                LaunchedEffect(Unit) {
                    delay(1200)
                    showCustomSplash = false
                }

                // Preserve the existing cold-start telemetry.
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

                Box(modifier = Modifier.fillMaxSize()) {

                    // Existing application navigation and screens.
                    CheckmateRoot(container = container)

                    // Custom splash overlay.
                    if (showCustomSplash) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(AppColors.BgApp),
                            contentAlignment = Alignment.Center
                        ) {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                val logoSize = minOf(
                                    maxWidth * 0.82f,
                                    maxHeight * 0.72f,
                                    320.dp
                                )

                                Image(
                                    painter = painterResource(
                                        id = R.drawable.checkmate_splash_logo
                                    ),
                                    contentDescription = "CheckMate",
                                    modifier = Modifier.size(logoSize),
                                    contentScale = ContentScale.Fit
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        // The container outlives the Activity (Application scope).
    }

    private companion object {
        /**
         * Guards the cold-start line so it prints once per process.
         */
        @Volatile
        var coldStartReported = false
    }
}

@Composable
private fun CheckmateRoot(container: AppContainer) {
    val navController = rememberNavController()

    // Activity scope: the match session survives navigation to the Game destination.
    val gameViewModel: GameViewModel =
        viewModel(factory = GameViewModel.Factory(container))

    val snackbarHostState = remember { SnackbarHostState() }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: Routes.HOME

    val inLiveMatch = route == Routes.GAME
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

    val statusInsetTop = WindowInsets.statusBars
        .asPaddingValues()
        .calculateTopPadding()

    val wideWindow = CheckmateTheme.window.widthBand != WidthBand.Compact

    if (wideWindow) {
        Scaffold(
            containerColor = AppColors.BgApp,
            topBar = {
                Spacer(
                    modifier = Modifier.windowInsetsTopHeight(
                        WindowInsets.statusBars
                    )
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            }
        ) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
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
                Spacer(
                    modifier = Modifier.windowInsetsTopHeight(
                        WindowInsets.statusBars
                    )
                )
            },
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
            bottomBar = {
                if (showNav) {
                    BottomNavBar(
                        modifier = Modifier.padding(
                            bottom = WindowInsets.navigationBars
                                .asPaddingValues()
                                .calculateBottomPadding()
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
                    .padding(
                        top = innerPadding.calculateTopPadding(),
                        bottom = innerPadding.calculateBottomPadding()
                    )
            ) {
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
