package com.developersstop.checkmate.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Corner radii from the reference's CSS `border-radius` values. */
object AppShape {
    /** `.card { border-radius: 16px }` */
    val Card = RoundedCornerShape(16.dp)

    /** `.modal-card { border-radius: 18px }` */
    val Modal = RoundedCornerShape(18.dp)

    /** `.icon-btn, .clock-box, .btn-primary, .action-tile { border-radius: 10-11px }` */
    val Button = RoundedCornerShape(11.dp)
    val Chip = RoundedCornerShape(10.dp)

    /** `.pill-btn, .custom-timer-btn, .adv-badge { border-radius: 999px }` */
    val Pill = RoundedCornerShape(999.dp)

    /** `.board-grid { border-radius: 4px }` */
    val Board = RoundedCornerShape(4.dp)

    /** `.review-step-btn, .review-pill, .result-badge { border-radius: 7px }` */
    val Small = RoundedCornerShape(7.dp)

    /** `.rule-tag { border-radius: 6px }` */
    val Tag = RoundedCornerShape(6.dp)

    /** Borders: `.board-grid { border: 1.5px }`, `.legal-capture { border: 2.5px }` */
    val BoardBorderWidth = 1.5.dp
    val CaptureRingWidth = 2.5.dp
    val SelectedRingWidth = 2.5.dp
}
