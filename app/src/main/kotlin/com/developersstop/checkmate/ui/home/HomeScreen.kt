package com.developersstop.checkmate.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersstop.checkmate.R
import com.developersstop.checkmate.ui.components.AppCard
import com.developersstop.checkmate.ui.components.GradientCard
import com.developersstop.checkmate.ui.components.IconIconButton
import com.developersstop.checkmate.ui.components.OutlineButton
import com.developersstop.checkmate.ui.components.PillButton
import com.developersstop.checkmate.ui.components.PrimaryButton
import com.developersstop.checkmate.ui.components.SectionLabel
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.adaptive.maxContentWidthFor
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Home screen — the port of the reference's `#screen-home`.
 *
 * Three cards, same proportions: resume (only when a saved game exists — the reference showed a
 * fake summary when there was none), New Local Match, and the locked Human vs AI card kept
 * visually identical to the reference ("COMING SOON" badge and padlock, non-interactive).
 */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onStartMatch: () -> Unit,
    onResumeMatch: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val spacing = CheckmateTheme.spacing
    // Cap the card column so a desktop / 10" window does not stretch the reference's single
    // phone-width cards across the whole screen; phones are narrower than the cap so they see no
    // change. The scrollable column is centred inside a full-height box.
    val maxWidth = maxContentWidthFor(CheckmateTheme.window.widthBand)
    var showCustomTimer by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = maxWidth)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.screenVertical),
            verticalArrangement = Arrangement.spacedBy(spacing.screenGap)
        ) {
            AppTopBar(onOpenSettings = onOpenSettings)

            state.resume?.let { resume ->
                ResumeCard(resume = resume, onResume = onResumeMatch)
            }

            NewMatchCard(
                state = state,
                viewModel = viewModel,
                onStart = onStartMatch,
                onOpenCustomTimer = { showCustomTimer = true }
            )

            LockedAiCard()
        }
    }

    // The reference's `openCustomTimer()` prompt: tapping "Custom Timer" asks for 1-180 minutes
    // and activates the custom selection. Shown via a local showCustomTimer state.
    if (showCustomTimer) {
        com.developersstop.checkmate.ui.components.NumberPromptDialog(
            title = stringResource(R.string.custom_timer_title),
            message = stringResource(R.string.custom_timer_message),
            initialValue = state.effectiveMinutes.takeIf { it in 1..180 } ?: 20,
            minValue = 1,
            maxValue = 180,
            onSubmit = { minutes ->
                showCustomTimer = false
                viewModel.selectCustom(minutes)
            },
            onDismiss = { showCustomTimer = false }
        )
    }
}

@Composable
private fun AppTopBar(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.checkmate_title),
                style = AppType.Brand,
                color = AppColors.TextPrimary
            )
        }
        IconIconButton(
            icon = "⚙",
            onClick = onOpenSettings,
            contentDescription = stringResource(R.string.cd_settings)
        )
    }
}

@Composable
private fun ResumeCard(resume: ResumeSummary, onResume: () -> Unit) {
    GradientCard(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(
            text = stringResource(R.string.resume_game),
            accent = true
        )
        Text(
            text = buildString {
                append("👤 ")
                append(
                    stringResource(
                        if (resume.whiteToMove) R.string.white_to_move else R.string.black_to_move
                    )
                )
                resume.clockText?.let {
                    append("  •  ⏱ ")
                    append(it)
                }
            },
            style = AppType.ResumeInfo,
            color = AppColors.TextPrimary,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        OutlineButton(
            label = stringResource(R.string.continue_match) + "  →",
            onClick = onResume,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun NewMatchCard(
    state: HomeUiState,
    viewModel: HomeViewModel,
    onStart: () -> Unit,
    onOpenCustomTimer: () -> Unit
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("▦", color = AppColors.Accent, fontSize = 16.sp)
            Text(
                text = stringResource(R.string.new_local_match),
                style = AppType.CardTitle,
                color = AppColors.TextPrimary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        SectionLabel(text = stringResource(R.string.player_setup))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            PlayerNameField(
                value = state.whiteName,
                onValueChange = viewModel::setWhiteName,
                placeholder = stringResource(R.string.white_placeholder),
                modifier = Modifier.weight(1f)
            )
            IconIconButton(
                icon = "⇅",
                onClick = viewModel::swapPlayers,
                contentDescription = stringResource(R.string.swap_sides)
            )
            PlayerNameField(
                value = state.blackName,
                onValueChange = viewModel::setBlackName,
                placeholder = stringResource(R.string.black_placeholder),
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        SectionLabel(text = stringResource(R.string.time_control))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            state.presets.forEach { minutes ->
                PillButton(
                    label = state.presetLabel(minutes),
                    selected = state.customMinutes == null && state.selectedMinutes == minutes,
                    onClick = { viewModel.selectPreset(minutes) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        state.customTimerLabel()?.let { label ->
            Text(
                text = label,
                style = AppType.Pill,
                color = AppColors.Accent,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        androidx.compose.material3.OutlinedButton(
            onClick = onOpenCustomTimer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        ) {
            Text(
                text = "⏱  " + stringResource(R.string.custom_timer) + "  ⚙",
                style = AppType.Pill,
                color = if (state.customMinutes != null) AppColors.Accent else AppColors.TextSecondary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        PrimaryButton(
            label = stringResource(R.string.start_match) + "  ▶",
            onClick = onStart,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun PlayerNameField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.OutlinedTextField(
        value = value,
        onValueChange = { updated -> onValueChange(updated.take(24)) },
        placeholder = { Text(placeholder, color = AppColors.TextMuted) },
        singleLine = true,
        modifier = modifier,
        textStyle = AppType.PlayerName.copy(color = AppColors.TextPrimary),
        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AppColors.BorderAccent,
            unfocusedBorderColor = AppColors.BorderSubtle,
            cursorColor = AppColors.Accent
        )
    )
}

/**
 * The reference's `.ai-card`, kept visually identical: visible, locked, "COMING SOON" pill, padlock.
 *
 * It carries one accessibility fix the reference did not need on the web: the card is not clickable,
 * but its parts (🤖, the badge, the 🔒) are individually readable text, so TalkBack announces them as
 * a run of fragments with no indication that nothing here works. One clear-and-set semantics wrapper
 * replaces them with a single statement of the card's state — the copy the app already had in
 * [R.string.human_vs_ai_locked] but never spoke.
 */
@Composable
private fun LockedAiCard() {
    val lockedLabel = stringResource(R.string.human_vs_ai_locked)
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clearAndSetSemantics { contentDescription = lockedLabel }
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("🤖", fontSize = 16.sp)
                    Text(
                        text = stringResource(R.string.human_vs_ai),
                        style = AppType.CardTitle,
                        color = AppColors.TextPrimary
                    )
                    // The reference's `.badge-soon` pill.
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(AppColors.BgApp)
                            .border(1.dp, AppColors.BorderSubtle)
                            .padding(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.coming_soon).uppercase(),
                            style = AppType.LabelXs,
                            color = AppColors.TextSecondary
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.human_vs_ai_body),
                    style = AppType.Body,
                    color = AppColors.TextSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
            Text("🔒", fontSize = 16.sp)
        }
    }
}
