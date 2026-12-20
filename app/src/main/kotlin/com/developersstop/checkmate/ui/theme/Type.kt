package com.developersstop.checkmate.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Type scale mirroring the reference's font declarations.
 *
 * The web version sized many elements with `clamp(min, Xdvh, max)` so a single layout filled
 * phones from small to tall. Compose cannot express `dvh` directly, so each token below carries
 * a base size plus the range the reference clamped against; [scaledSp] is the runtime
 * interpolation using the actual viewport height. Sizes here are the midpoints.
 *
 * Font family: the reference used the system stack (`-apple-system, BlinkMacSystemFont,
 * "Segoe UI", Roboto, Inter, sans-serif`). `FontFamily.SansSerif` resolves to Roboto on Android,
 * which is the same face that stack selects on Windows/Android devices.
 */
object AppType {
    /** `.brand { font-size: 20px; font-weight: 700 }` */
    val Brand = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 20.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.3).sp
    )

    /** `.screen-title, .game-title-center { 17px / 700 }` */
    val ScreenTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    )

    /** `.card-header-title { 17-19px / 700 }` */
    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold
    )

    /** `.label-xs { 10.5px / 700 / 0.8px tracking / uppercase }` */
    val LabelXs = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.85.sp
    )

    /** `.resume-info { 14.5-17px / 600 }` */
    val ResumeInfo = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    )

    /** Body copy: `.ai-sub`, `.rule-card p`, `.setting-desc` cluster. */
    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal
    )

    /** `.rule-card p, li { 12.5px }` */
    val RuleBody = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.5.sp
    )

    /** `.setting-title { 13.5px / 600 }` */
    val SettingTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.SemiBold
    )

    val SettingDesc = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 11.sp,
        fontWeight = FontWeight.Normal
    )

    /** `.player-name { 13px / 600 }` */
    val PlayerName = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold
    )

    /** `.clock-box { 15.5px / 700 / tabular-nums }` */
    val Clock = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.5.sp,
        fontWeight = FontWeight.Bold
    )

    /** `.btn-primary { 15.5-17.5px / 700 }` */
    val ButtonPrimary = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.5.sp,
        fontWeight = FontWeight.Bold
    )

    /** `.pill-btn { 11.5-13px / 600 }` */
    val Pill = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.SemiBold
    )

    /** `.action-tile { 10.5px / 600 }` */
    val ActionTile = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold
    )

    /** `.modal-title { 22px / 800 }` */
    val ModalTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 22.sp,
        fontWeight = FontWeight.ExtraBold
    )

    val ModalSub = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 13.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 18.sp
    )

    /** `.rule-card h3 { 14.5px / 700 }` */
    val RuleHeading = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.5.sp,
        fontWeight = FontWeight.Bold
    )

    /** Rank/file labels around the board: `.edge-* { 9.5px / 600 }` */
    val BoardCoord = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 9.5.sp,
        fontWeight = FontWeight.SemiBold
    )
}

/**
 * Reproduces the reference's `clamp(min, Ndvh, max)` type sizing.
 *
 * CSS `1dvh` is one percent of the dynamic viewport height, so `1.95dvh` on a 800dp-tall screen
 * is 15.6. The reference used that so one layout scales across phone heights; Compose has no
 * `dvh` unit, so callers pass the measured height in dp.
 *
 * Approximation worth knowing about: the reference mixed CSS px with `dvh`, while here the
 * viewport is dp and the result is sp. On a device with font scale other than 1.0 the clamped
 * text grows more than the web version's would. That is the desirable direction for
 * accessibility, so it is left as-is rather than clamped back down.
 *
 * @param viewportHeightDp screen height in dp
 * @param minSp clamp floor
 * @param dvhFraction the `N` in `Ndvh`
 * @param maxSp clamp ceiling
 */
fun scaledSp(viewportHeightDp: Float, minSp: Float, dvhFraction: Float, maxSp: Float): Float =
    (viewportHeightDp * dvhFraction / 100f).coerceIn(minSp, maxSp)
