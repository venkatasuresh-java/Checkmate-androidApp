package com.developersstop.checkmate.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.ui.adaptive.LocalWindowProfile
import com.developersstop.checkmate.ui.adaptive.WindowProfile
import com.developersstop.checkmate.ui.adaptive.rememberWindowProfile

/**
 * Spacing taken from the reference's padding/gap values so card density matches the web layout.
 */
@Immutable
data class AppSpacing(
    /** `.screen { padding: 12px 14px }` */
    val screenHorizontal: Dp = 14.dp,
    val screenVertical: Dp = 12.dp,
    /** `.card { padding: 14px }` */
    val cardPadding: Dp = 14.dp,
    /** `.screen { gap: 12px }` */
    val screenGap: Dp = 12.dp,
    /** `.game-actions { gap: 7px }` */
    val actionGap: Dp = 7.dp,
    /** `.time-pills { gap: 5px }` */
    val pillGap: Dp = 5.dp,
    /** `.game-screen { gap: 6px }` */
    val gameGap: Dp = 6.dp,
    /** `.player-bar { gap: 8px }` */
    val rowGap: Dp = 8.dp,
    /** Coordinate rail thickness: `grid-template-columns: 14px 1fr 14px` */
    val coordRail: Dp = 14.dp,
    /** `.top-bar { min-height: 58px }` */
    val topBarHeight: Dp = 58.dp
)

private val CheckmateColorScheme = darkColorScheme(
    primary = AppColors.Accent,
    onPrimary = AppColors.OnAccent,
    secondary = AppColors.AccentHover,
    onSecondary = AppColors.OnAccent,
    background = AppColors.BgApp,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.BgCard,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.BgCardElevated,
    onSurfaceVariant = AppColors.TextSecondary,
    outline = AppColors.BorderSubtle,
    outlineVariant = AppColors.BorderSubtle,
    error = AppColors.Danger,
    onError = AppColors.TextPrimary,
    scrim = AppColors.ModalBackdrop
)

/**
 * Material3's own role names are mapped onto the reference's type scale so that anything using
 * `MaterialTheme.typography` (dialogs, chips, menu items) lands on the right size. The app's own
 * screens use [AppType] directly because it names roles the way the CSS did.
 */
private val CheckmateTypography = Typography(
    headlineMedium = AppType.ModalTitle,
    headlineSmall = AppType.ScreenTitle,
    titleLarge = AppType.CardTitle,
    titleMedium = AppType.RuleHeading,
    titleSmall = AppType.SettingTitle,
    bodyLarge = AppType.Body,
    bodyMedium = AppType.RuleBody,
    bodySmall = AppType.SettingDesc,
    labelLarge = AppType.ButtonPrimary,
    labelMedium = AppType.Pill,
    labelSmall = AppType.LabelXs
)

val LocalBoardPalette: ProvidableCompositionLocal<BoardPalette> =
    staticCompositionLocalOf { BoardPalette.Forest }

val LocalAppSpacing: ProvidableCompositionLocal<AppSpacing> =
    staticCompositionLocalOf { AppSpacing() }

/**
 * Single import point for screens: `CheckmateTheme.palette` for board colours,
 * `CheckmateTheme.spacing` for gaps, `CheckmateTheme.window` for the measured window and the layout
 * decisions derived from it, and [AppColors] directly for chrome colours since they do not change at
 * runtime.
 */
object CheckmateTheme {
    val palette: BoardPalette
        @Composable get() = LocalBoardPalette.current

    val spacing: AppSpacing
        @Composable get() = LocalAppSpacing.current

    val window: WindowProfile
        @Composable get() = LocalWindowProfile.current
}

/**
 * The app is dark-only, matching the reference: the web build shipped no light palette, and every
 * surface here is an explicit colour rather than a derived one. There is deliberately no
 * `isSystemInDarkTheme` branch — under a light system theme the app still renders its forest
 * palette, exactly as the HTML does in any browser.
 *
 * The window profile is measured once here, from the live Compose host, and handed to every screen
 * below through [LocalWindowProfile] — see [rememberWindowProfile]. Board sizing and the screens'
 * wide/compact layout decisions all read that one measurement rather than each inspecting the
 * configuration for themselves.
 */
@Composable
fun CheckmateTheme(
    boardPalette: BoardPalette = BoardPalette.Forest,
    spacing: AppSpacing = AppSpacing(),
    content: @Composable () -> Unit
) {
    androidx.compose.runtime.CompositionLocalProvider(
        LocalBoardPalette provides boardPalette,
        LocalAppSpacing provides spacing,
        LocalWindowProfile provides rememberWindowProfile()
    ) {
        MaterialTheme(
            colorScheme = CheckmateColorScheme,
            typography = CheckmateTypography,
            content = content
        )
    }
}
