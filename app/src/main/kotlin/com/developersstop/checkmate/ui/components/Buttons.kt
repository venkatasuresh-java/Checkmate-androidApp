package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType

/** `.action-tile:disabled { opacity: 0.42 }` — the reference's one disabled treatment, shared by
 * every control here so a locked Undo tile and a locked CTA read identically. */
private const val DISABLED_ALPHA = 0.42f

/**
 * Filled accent CTA. Mirrors `.btn-primary { width: 100%; background: var(--accent); color: #04170c;
 * border: none; border-radius: 11px; padding: clamp(11px,1.6dvh,14px); font-size:
 * clamp(15.5px,2dvh,17.5px); font-weight: 700 }`, with `:hover { background: var(--accent-hover) }`
 * mapped to press (a phone has no hover) and `:disabled { opacity: 0.42 }`.
 */
@Composable
fun PrimaryButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed = interactionSource.collectIsPressedAsState().value
    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(AppShape.Button)
            .background(if (pressed) AppColors.AccentHover else AppColors.Accent)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = AppType.ButtonPrimary,
            color = AppColors.OnAccent,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Translucent accent CTA used by the resume card. Mirrors `.btn-outline-sm { background:
 * rgba(16,201,107,0.14); border: 1px solid var(--border-accent); color: var(--accent); border-radius:
 * 11px; font-size: clamp(13.5px,1.75dvh,15.5px); font-weight: 700 }` and its
 * `:active { background: rgba(16,201,107,0.24) }` press shade.
 */
@Composable
fun OutlineButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed = interactionSource.collectIsPressedAsState().value
    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(AppShape.Button)
            .background(if (pressed) AppColors.AccentDimPressed else AppColors.AccentDim)
            .border(1.dp, AppColors.BorderAccent, AppShape.Button)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = AppType.ButtonPrimary.copy(fontSize = 14.5.sp),
            color = AppColors.Accent,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Selectable time-control / filter chip. Mirrors `.pill-btn { background: var(--bg-app); border: 1px
 * solid var(--border-subtle); color: var(--text-secondary); border-radius: 999px; font-size:
 * clamp(11.5px,1.5dvh,13px); font-weight: 600 }` and `.pill-btn.active { background: var(--accent);
 * border-color: var(--accent); color: #05160c; font-weight: 700 }`. Fill the row with
 * `Modifier.weight(1f)` so five chips split the width like `.time-pills { repeat(5, 1fr) }`.
 */
@Composable
fun PillButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed = interactionSource.collectIsPressedAsState().value
    val background = when {
        selected && pressed -> AppColors.AccentDimPressed
        selected -> AppColors.Accent
        pressed -> AppColors.BgCardElevated
        else -> AppColors.BgApp
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShape.Pill)
            .background(background)
            .border(
                width = 1.dp,
                color = if (selected) AppColors.Accent else AppColors.BorderSubtle,
                shape = AppShape.Pill
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = if (selected) AppType.Pill.copy(fontWeight = FontWeight.Bold) else AppType.Pill,
            color = if (selected) AppColors.OnAccentPill else AppColors.TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Compact glyph button from the top bar and game toolbar (`🔊`, `⟳`, `← ||`, `🔖`, `🗑`). Mirrors
 * `.icon-btn { min-width: 36px; height: 36px; padding: 0 8px; border-radius: 10px; background:
 * var(--bg-card); border: 1px solid var(--border-subtle); color: var(--text-primary); font-size: 13px;
 * font-weight: 700 }`, its `:active` (elevated card + accent border) and `.icon-btn.bookmarked`
 * (accent border and text, accent-dim fill) which is the [highlighted] state.
 *
 * @param icon the glyph text itself, e.g. `"🔊"` — the reference drew these as emoji or inline text,
 * not as icon resources.
 * @param contentDescription accessibility label; pass `null` for a purely decorative glyph.
 */
@Composable
fun IconIconButton(
    icon: String,
    onClick: () -> Unit,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed = interactionSource.collectIsPressedAsState().value
    val background = when {
        highlighted && pressed -> AppColors.AccentDimPressed
        highlighted -> AppColors.AccentDim
        pressed -> AppColors.BgCardElevated
        else -> AppColors.BgCard
    }
    val borderColor = when {
        highlighted -> AppColors.Accent
        pressed -> AppColors.BorderAccent
        else -> AppColors.BorderSubtle
    }
    val textColor = if (highlighted) AppColors.Accent else AppColors.TextPrimary
    Box(
        modifier = modifier
            // The name belongs on the clickable node itself. It used to hang off the glyph Text below,
            // and that was a real defect rather than a stylistic one: [clearAndSetSemantics] marks the
            // Text as un-mergeable, so nothing propagated up and the accessibility tree contained *two*
            // nodes — an unlabelled, clickable Box (`DESC=''`, the exact shape Firebase Robo's crawler
            // selected 44 times in landscape and 25 in portrait) and a non-clickable Text carrying the
            // label. Robo targets the first, TalkBack announces the second, and the top-right control on
            // the match screen is where that cost the run its budget.
            .then(
                contentDescription?.let { label ->
                    Modifier.semantics { this.contentDescription = label }
                } ?: Modifier
            )
            .widthIn(min = 36.dp)
            .height(36.dp)
            .clip(AppShape.Chip)
            .background(background)
            .border(width = 1.dp, color = borderColor, shape = AppShape.Chip)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 8.dp, vertical = 0.dp),
        contentAlignment = Alignment.Center
    ) {
        // The glyph is decoration: cleared outright so it contributes no semantics of its own. With the
        // label now declared above, the button is announced once as its name instead of as "← ‖" followed
        // by "Pause and exit".
        Text(
            text = icon,
            modifier = Modifier.clearAndSetSemantics { },
            style = AppType.ButtonPrimary.copy(fontSize = 13.sp),
            color = textColor,
            maxLines = 1
        )
    }
}

/**
 * One cell of the four-tile game action bar (Undo / Flip / Draw / Resign).
 *
 * Mirrors `.action-tile { background: var(--bg-card); border: 1px solid var(--border-subtle);
 * border-radius: 11px; padding: 8px 4px; color: var(--text-secondary); flex-direction: column;
 * gap: 3px; font-size: 10.5px; font-weight: 600 }`, its `:active:not(:disabled)` (elevated fill,
 * primary text, accent border) and `:disabled { opacity: 0.42 }`.
 *
 * @param symbol glyph shown above [label], e.g. `"↶"` for Undo or `"½"` for a draw offer.
 */
@Composable
fun ActionTile(
    symbol: String,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed = interactionSource.collectIsPressedAsState().value
    val background = if (pressed && enabled) AppColors.BgCardElevated else AppColors.BgCard
    val borderColor = if (pressed && enabled) AppColors.BorderAccent else AppColors.BorderSubtle
    val contentColor = if (pressed && enabled) AppColors.TextPrimary else AppColors.TextSecondary
    Column(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(AppShape.Button)
            .background(background)
            .border(width = 1.dp, color = borderColor, shape = AppShape.Button)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = symbol,
            style = AppType.ButtonPrimary.copy(fontSize = 16.sp),
            color = contentColor,
            maxLines = 1
        )
        Text(
            text = label,
            style = AppType.ActionTile,
            color = contentColor,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
