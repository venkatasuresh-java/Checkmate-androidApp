package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Standard app panel: opaque card fill, hairline border, 16.dp corner radius, 14.dp padding.
 *
 * Mirrors `.card { background: var(--bg-card); border: 1px solid var(--border-subtle);
 * border-radius: 16px; padding: 14px }`. The 14.dp padding comes from
 * [CheckmateTheme]`.spacing.cardPadding` so a density change moves every panel together.
 *
 * Content is a [ColumnScope], so callers stack children with `Modifier.weight(1f)` the way the
 * web card stacked its `div`s.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = CheckmateTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShape.Card)
            .background(AppColors.BgCard)
            .border(width = 1.dp, color = AppColors.BorderSubtle, shape = AppShape.Card)
            .padding(spacing.cardPadding),
        content = content
    )
}

/**
 * The "Resume game" panel, which the reference gave a diagonal gradient instead of the flat card
 * fill.
 *
 * Mirrors `.card-resume { background: linear-gradient(145deg, #13291d 0%, #0f1f16 100%); border:
 * 1px solid #234934 }`. Compose has no angle on a linear gradient, so 145deg is reproduced as a
 * top-start to bottom-end [Brush.linearGradient] — the same diagonal direction on an LTR layout.
 * Radius and padding match [AppCard] so the two cards align on the home screen.
 */
@Composable
fun GradientCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val spacing = CheckmateTheme.spacing
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShape.Card)
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        AppColors.ResumeGradientStart,
                        AppColors.ResumeGradientEnd
                    )
                )
            )
            .border(width = 1.dp, color = AppColors.ResumeBorder, shape = AppShape.Card)
            .padding(spacing.cardPadding),
        content = content
    )
}

/**
 * Uppercase group heading above a card or a settings group.
 *
 * Mirrors `.label-xs { font-size: 10.5px; font-weight: 700; letter-spacing: 0.8px; text-transform:
 * uppercase; color: var(--text-secondary) }` and its `.label-accent { color: var(--accent) }`
 * variant. The `margin-bottom: 8px` the reference applied becomes trailing padding here, using
 * [CheckmateTheme]`.spacing.rowGap`, so the caller does not have to remember it.
 *
 * @param accent true for the `.label-accent` colour (the resume card's "RESUME GAME" label).
 */
@Composable
fun SectionLabel(
    text: String,
    accent: Boolean = false,
    modifier: Modifier = Modifier
) {
    val spacing = CheckmateTheme.spacing
    Text(
        text = text.uppercase(),
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = spacing.rowGap),
        style = AppType.LabelXs,
        color = if (accent) AppColors.Accent else AppColors.TextSecondary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}
