package com.developersstop.checkmate.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The four switchable board palettes from the reference's `[data-theme="..."]` blocks.
 *
 * Only the light/dark square colours change between them; app chrome stays constant. Held in
 * Kotlin rather than XML resources because it is chosen at runtime from a persisted setting.
 *
 * Contrast note: the reference's own pairings (e.g. forest `#E5EDE8` against `#4F7761`) are the
 * original web app's visual choice and are preserved exactly, even where the two squares differ
 * by less than 3:1 — square colours need not meet WCAG since pieces are drawn on top of them.
 * The *piece* colours are what must read against both squares, and `PieceWhite`/`PieceBlack` in
 * [AppColors] carry a contrasting shadow for that reason.
 */
@Immutable
data class BoardPalette(
    val id: String,
    /**
     * English fallback name, used by tests and any code without a Context. The settings screen
     * renders localised text resolved from [id] instead (see `R.string.theme_forest` and friends).
     */
    val label: String,
    val lightSquare: Color,
    val darkSquare: Color,
    /** Swatch shown on the settings chip, matching the reference's inline `background:` value. */
    val swatch: Color
) {
    companion object {
        /** Default: `--sq-light: #e5ede8` / `--sq-dark: #4f7761`, swatch `#10c96b`. */
        val Forest = BoardPalette(
            id = "forest",
            label = "Forest green",
            lightSquare = Color(0xFFE5EDE8),
            darkSquare = Color(0xFF4F7761),
            swatch = Color(0xFF10C96B)
        )

        /** `#f0d9b5` / `#b58863`, swatch `#b58863`. */
        val Wood = BoardPalette(
            id = "wood",
            label = "Classic wood",
            lightSquare = Color(0xFFF0D9B5),
            darkSquare = Color(0xFFB58863),
            swatch = Color(0xFFB58863)
        )

        /** `#dee3e6` / `#5c6c7c`, swatch `#7c8b99`. */
        val Slate = BoardPalette(
            id = "slate",
            label = "Dark slate",
            lightSquare = Color(0xFFDEE3E6),
            darkSquare = Color(0xFF5C6C7C),
            swatch = Color(0xFF7C8B99)
        )

        /** `#dce6f2` / `#4b7399`, swatch `#4b7399`. */
        val Blue = BoardPalette(
            id = "blue",
            label = "Midnight blue",
            lightSquare = Color(0xFFDCE6F2),
            darkSquare = Color(0xFF4B7399),
            swatch = Color(0xFF4B7399)
        )

        val All = listOf(Forest, Wood, Slate, Blue)

        /** Falls back to [Forest] for an unknown id, so a corrupted preference cannot blank the board. */
        fun fromId(id: String?): BoardPalette = All.firstOrNull { it.id == id } ?: Forest
    }
}

/** Which square colour a given cell uses — `(row + col) % 2 == 0` is light, as in the reference. */
fun BoardPalette.squareColor(row: Int, col: Int): Color =
    if ((row + col) % 2 == 0) lightSquare else darkSquare
