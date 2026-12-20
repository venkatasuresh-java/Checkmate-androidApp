package com.developersstop.checkmate.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * App chrome colours, transcribed from the reference HTML's `:root` custom properties.
 * These stay fixed regardless of board theme, exactly as in the web version.
 */
object AppColors {
    val BgOuter = Color(0xFF080D0A)
    val BgApp = Color(0xFF0C1610)
    val BgCard = Color(0xFF122118)
    val BgCardElevated = Color(0xFF172B1F)

    val BorderSubtle = Color(0xFF1F3929)
    val BorderAccent = Color(0xFF1DB968)

    val Accent = Color(0xFF10C96B)
    val AccentHover = Color(0xFF0EB560)
    /** `rgba(16, 201, 107, 0.14)` */
    val AccentDim = Color(0x2410C96B)
    /** `rgba(16, 201, 107, 0.24)` — the :active state of the resume button. */
    val AccentDimPressed = Color(0x3D10C96B)
    /** `rgba(16, 201, 107, 0.25)` — last-move highlight. */
    val LastMoveTint = Color(0x4010C96B)
    /** `rgba(16, 201, 107, 0.36)` — selected-square background. */
    val SelectedTint = Color(0x5C10C96B)

    val TextPrimary = Color(0xFFF2F7F4)
    val TextSecondary = Color(0xFF8EA698)
    val TextMuted = Color(0xFF5C7567)

    val Danger = Color(0xFFE5484D)
    /** `.game-title-center.check-state { color: #ff8084 }` */
    val CheckText = Color(0xFFFF8084)

    // In-check king radial gradient: circle(#ff5b5e 18%) -> (#b91c22 92%)
    val CheckCore = Color(0xFFFF5B5E)
    val CheckEdge = Color(0xFFB91C22)

    // Modal surface
    val ModalBackdrop = Color(0xA8060C08)
    val ModalCard = Color(0xFF0F1F16)
    val ModalBorder = Color(0xFF264D37)

    // Resume card gradient stops
    val ResumeGradientStart = Color(0xFF13291D)
    val ResumeGradientEnd = Color(0xFF0F1F16)
    val ResumeBorder = Color(0xFF234934)

    // Accent-filled buttons carry very dark text (#04170c / #05160c).
    val OnAccent = Color(0xFF04170C)
    val OnAccentPill = Color(0xFF05160C)

    // Piece glyph treatment. White pieces are white with a dark shadow; black pieces are
    // near-black with a faint light highlight. Rendered as a shadow offset in Canvas.
    val PieceWhite = Color(0xFFFFFFFF)
    val PieceWhiteShadow = Color(0xD9000000)
    val PieceBlack = Color(0xFF161C18)
    val PieceBlackHighlight = Color(0x40FFFFFF)

    // Legal-move hint overlays, drawn on top of either square colour.
    val LegalDot = Color(0x570C1610)
    val LegalCaptureRing = Color(0x6B0C1610)
    val CheckRingStroke = Color(0xD9FFFFFF)
    val CheckRingFill = Color(0xA6E5484D)
}
