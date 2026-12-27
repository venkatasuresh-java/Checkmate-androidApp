package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersstop.checkmate.R
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Persistent app header, shown above every non-game screen.
 *
 * Mirrors `.top-bar { display: flex; align-items: center; justify-content: space-between; padding:
 * 12px 16px; border-bottom: 1px solid var(--border-subtle); min-height: 58px; background:
 * var(--bg-app) }` with `.brand { gap: 9px; font-size: 20px; font-weight: 700; letter-spacing:
 * -0.3px }`, `.brand-icon { width: 24px; height: 24px; color: var(--accent) }` and the
 * `.header-actions { gap: 7px }` cluster holding one `.icon-btn`. The 58.dp minimum comes from
 * [CheckmateTheme]`.spacing.topBarHeight`.
 *
 * The reference's brand and settings icons were inline SVGs. This build ships no drawable
 * resources, so both are Unicode glyphs ("♘" brand, "⚙" settings) — visually the same accent mark
 * and gear at the same slot sizes.
 */
@Composable
fun AppTopBar(
    onBrandClick: () -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = CheckmateTheme.spacing
    val appName = stringResource(R.string.app_name)
    Row(
        modifier = modifier
            .fillMaxWidth()
            // `min-height: 58px`, and it may grow so a 36dp icon button is never clipped.
            .heightIn(min = spacing.topBarHeight)
            .background(AppColors.BgApp)
            .padding(vertical = 12.dp, horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        // `justify-content: space-between`: brand leading, actions trailing.
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onBrandClick
                )
                .semantics(mergeDescendants = true) { contentDescription = appName },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // `.brand-icon { width: 24px; height: 24px; color: var(--accent) }`
            Box(
                modifier = Modifier.size(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "♘",
                    style = AppType.ButtonPrimary.copy(fontSize = 18.sp),
                    color = AppColors.Accent
                )
            }
            Text(
                text = appName,
                style = AppType.Brand,
                color = AppColors.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconIconButton(
            icon = "⚙",
            onClick = onSettingsClick,
            contentDescription = stringResource(R.string.cd_settings)
        )
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(AppColors.BorderSubtle)
    )
}

/**
 * Persistent two-tab footer: History and Rules.
 *
 * Mirrors `.bottom-nav { display: grid; grid-template-columns: 1fr 1fr; border-top: 1px solid
 * var(--border-subtle); background: var(--bg-app); padding: 8px 0 10px }` and `.nav-item { color:
 * var(--text-secondary); flex-direction: column; align-items: center; gap: 3px; font-size: 11px;
 * font-weight: 600 }` with `.nav-item.active { color: var(--accent) }`.
 *
 * [currentRoute] is the navigation route the caller is on — "home", "game", "history", "rules" or
 * "settings". Only "history" and "rules" have a tab, so on the other three routes the bar renders
 * with neither item highlighted, exactly as the reference's `setActiveNav` left it.
 */
@Composable
fun BottomNavBar(
    currentRoute: String,
    onHistory: () -> Unit,
    onRules: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AppColors.BorderSubtle)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AppColors.BgApp)
                .padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavItem(
                glyph = "🕒",
                label = stringResource(R.string.game_history),
                a11yLabel = stringResource(R.string.cd_nav_history),
                selected = currentRoute == "history",
                onClick = onHistory,
                modifier = Modifier.weight(1f)
            )
            NavItem(
                glyph = "📖",
                // strings.xml has no bare `rules` entry; cd_nav_rules is the "Rules" string the
                // reference's nav item rendered, so the tab label and its a11y name share it.
                label = stringResource(R.string.cd_nav_rules),
                a11yLabel = stringResource(R.string.cd_nav_rules),
                selected = currentRoute == "rules",
                onClick = onRules,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

/** One `.nav-item`: glyph stacked over its label, accent text when selected. */
@Composable
private fun NavItem(
    glyph: String,
    label: String,
    a11yLabel: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = if (selected) AppColors.Accent else AppColors.TextSecondary
    Column(
        modifier = modifier
            .padding(horizontal = 4.dp, vertical = 4.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics(mergeDescendants = true) { contentDescription = a11yLabel },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = glyph,
            style = AppType.ButtonPrimary.copy(fontSize = 15.sp),
            color = color,
            maxLines = 1
        )
        Text(
            text = label,
            style = AppType.Pill.copy(fontSize = 11.sp),
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Side-by-side variant of [BottomNavBar]: the same two tabs rendered vertically in a left-hand
 * rail, for medium and expanded windows where a footer bar would waste space the content could
 * use. The reference had no rail (it is a phone-first web build); this mirrors Material's
 * navigation-rail treatment of the same two destinations so the app reads natively on tablets,
 * unfolded foldables and desktop windows.
 *
 * [currentRoute] and the callbacks have the same contract as [BottomNavBar]: the tab is
 * highlighted only on the two routes that own a tab, and the caller decides when the rail is
 * visible (it is hidden during a live match, exactly like the bar).
 */
@Composable
fun NavRail(
    currentRoute: String,
    onHistory: () -> Unit,
    onRules: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .width(72.dp)
            .fillMaxHeight()
            .background(AppColors.BgApp)
            .padding(vertical = 8.dp)
    ) {
        // The rail's right-edge hairline, the mirror of the bar's top-edge `.border-top`.
        Spacer(
            modifier = Modifier
                .width(1.dp)
                .fillMaxHeight()
                .background(AppColors.BorderSubtle)
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceEvenly,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            NavItem(
                glyph = "🕒",
                label = stringResource(R.string.game_history),
                a11yLabel = stringResource(R.string.cd_nav_history),
                selected = currentRoute == "history",
                onClick = onHistory
            )
            NavItem(
                glyph = "📖",
                label = stringResource(R.string.cd_nav_rules),
                a11yLabel = stringResource(R.string.cd_nav_rules),
                selected = currentRoute == "rules",
                onClick = onRules
            )
        }
    }
}
