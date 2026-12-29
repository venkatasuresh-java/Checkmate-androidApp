
package com.developersstop.checkmate.domain

import com.developersstop.checkmate.ui.theme.BoardPalette

/**
 * The persisted user preferences, 1:1 with the reference's `settings` object and its
 * `cm_v2_settings` localStorage blob.
 *
 * Defaults match the reference exactly, except [whiteName]/[blackName]: the web build forgot the
 * names on every reload, which is one of its placeholders. Remembering them is part of making the
 * feature real rather than decorative.
 */
data class AppSettings(
    /** Rotate the board after each turn in two-player mode. */
    val autoFlip: Boolean = false,

    /** Require a confirm tap before a move is played. */
    val moveConfirm: Boolean = false,

    /** Draw legal-move dots/rings when a piece is selected. */
    val showLegalMoves: Boolean = true,

    val sound: Boolean = true,
    val haptics: Boolean = true,

    /** One of the [BoardPalette] ids: forest, wood, slate, blue. */
    val boardThemeId: String = BoardPalette.Forest.id,

    /** 0 means Unlimited. Preset ladder used by the settings cycle: 0, 3, 5, 10, 15. */
    val defaultMinutes: Int = 10,

    val rulesBookmarked: Boolean = false,
    val whiteName: String = "Player 1",
    val blackName: String = "Player 2",

    /** Allow the app to rotate between portrait and landscape. */
    val landscapeMode: Boolean = false
) {
    /** Board colours for the current theme id. Unknown ids fall back to Forest. */
    val boardPalette: BoardPalette
        get() = BoardPalette.fromId(boardThemeId)

    companion object {
        /** The reference's `cycleDefaultTime` ladder. */
        val TIME_PRESETS = listOf(0, 3, 5, 10, 15)

        /** Next preset after [minutes], wrapping. An off-ladder value snaps to the first preset. */
        fun nextPreset(minutes: Int): Int {
            val index = TIME_PRESETS.indexOf(minutes)
            return if (index == -1) TIME_PRESETS.first()
            else TIME_PRESETS[(index + 1) % TIME_PRESETS.size]
        }
    }
}

/** Strip the "(White)"/"(Black)" suffixes the name fields carry, as the reference's `cleanPlayerName` does. */
fun cleanPlayerName(raw: String, fallback: String): String {
    val cleaned = raw
        .replace(Regex("""\((White|Black)\)""", RegexOption.IGNORE_CASE), "")
        .trim()

    return cleaned.ifEmpty { fallback }
}

/** Time-control label for history rows and the resume card. */
fun timeControlLabel(minutes: Int): String =
    if (minutes == 0) "Unlimited" else "$minutes min"

/** Preset label used by the home screen pills. */
fun timePillLabel(minutes: Int): String =
    if (minutes == 0) "Unlimited" else "$minutes min"
