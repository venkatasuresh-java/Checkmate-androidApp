package com.developersstop.checkmate.ui.rules

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersstop.checkmate.R
import com.developersstop.checkmate.ui.components.AppCard
import com.developersstop.checkmate.ui.components.IconIconButton
import com.developersstop.checkmate.ui.components.PillButton
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.adaptive.maxContentWidthFor
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Rules screen — the port of the reference's `#screen-rules`.
 *
 * Five rule cards with the reference's exact copy, filterable by four category pills
 * (Basics / Piece moves / Special rules / Endgame) through the same multi-category tagging the
 * reference used in `data-cats` attributes. The bookmark icon persists via settings, as the
 * reference's 🔖 did.
 */
@Composable
fun RulesScreen(
    viewModel: com.developersstop.checkmate.ui.settings.SettingsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val spacing = CheckmateTheme.spacing
    val selectedCategory = state.selectedRuleCategory

    // Cap the rules column so a desktop window does not stretch the reference's single
    // phone-width cards across the screen; phones are narrower than the cap so they see no change.
    val maxWidth = maxContentWidthFor(CheckmateTheme.window.widthBand)

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = maxWidth)
            .padding(horizontal = spacing.screenHorizontal, vertical = spacing.screenVertical),
        verticalArrangement = Arrangement.spacedBy(spacing.screenGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
        ) {
            IconIconButton(
                icon = "←",
                onClick = onBack,
                contentDescription = stringResource(R.string.cd_back)
            )
            Text(
                text = stringResource(R.string.how_to_play),
                style = AppType.ScreenTitle,
                color = AppColors.TextPrimary,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            IconIconButton(
                icon = if (state.settings.rulesBookmarked) "🔖" else "🔖",
                onClick = viewModel::toggleRulesBookmark,
                contentDescription = stringResource(R.string.bookmark_rules),
                // The reference toggled a highlighted class on the bookmark button.
                highlighted = state.settings.rulesBookmarked
            )
        }

        // Category pills. All five cards belong to "basics" as well as their own tags, so the
        // Basics filter shows everything, exactly like the reference's filterRules('basics').
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RuleContent.Category.values().forEach { category ->
                PillButton(
                    label = stringResource(category.labelRes),
                    selected = category == selectedCategory,
                    onClick = { viewModel.selectRuleCategory(category) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(spacing.screenGap)
        ) {
            RuleContent.cards.forEach { card ->
                if (selectedCategory in card.categories) {
                    RuleCardView(card = card)
                }
            }
        }
    }
    }
}

@Composable
private fun RuleCardView(card: RuleContent.Card) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(card.titleRes),
            style = AppType.RuleHeading,
            color = AppColors.TextPrimary,
            modifier = Modifier.padding(bottom = 7.dp)
        )
        card.bodyRes?.let { bodyRes ->
            Text(
                text = stringResource(bodyRes),
                style = AppType.RuleBody,
                color = AppColors.TextSecondary
            )
        }
        card.bulletRes?.let { bullets ->
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                bullets.forEach { bulletRes ->
                    Text(
                        text = "•  " + stringResource(bulletRes),
                        style = AppType.RuleBody,
                        color = AppColors.TextSecondary
                    )
                }
            }
        }
        card.tagRes?.let { tagRes ->
            Text(
                text = stringResource(tagRes),
                style = AppType.Pill,
                color = AppColors.TextSecondary,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(AppShape.Tag)
                    .background(AppColors.BgApp)
                    .border(1.dp, AppColors.BorderSubtle)
                    .padding(horizontal = 9.dp, vertical = 3.dp)
            )
        }
    }
}
