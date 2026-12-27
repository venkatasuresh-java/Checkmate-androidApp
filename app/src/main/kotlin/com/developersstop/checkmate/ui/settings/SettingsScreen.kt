package com.developersstop.checkmate.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersstop.checkmate.R
import com.developersstop.checkmate.domain.timeControlLabel
import com.developersstop.checkmate.ui.components.AppCard
import com.developersstop.checkmate.ui.components.SectionLabel
import com.developersstop.checkmate.ui.components.SettingRow
import com.developersstop.checkmate.ui.components.SwitchRow
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.BoardPalette
import com.developersstop.checkmate.ui.adaptive.maxContentWidthFor
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Settings screen — the port of the reference's `#screen-settings`.
 *
 * Same four grouped cards (Gameplay / Audio & haptics / Appearance / Preferences & about), same
 * row copy, same chip row for board themes with the reference's colour swatches. Two rows differ
 * from the web build in substance:
 *
 * - App version reads the real `versionName` instead of the hardcoded "v1.2.4 (Beta)".
 * - The haptics row is disabled with an explanatory note when the device has no vibrator, rather
 *   than accepting a toggle that would do nothing.
 */
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    onOpenConfirmReset: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val spacing = CheckmateTheme.spacing
    // The settings card is a single phone-width column; capping it keeps wide windows from
    // stretching the reference's dense rows across a desktop window.
    val maxWidth = maxContentWidthFor(CheckmateTheme.window.widthBand)
    var showResetConfirm by remember { mutableStateOf(false) }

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
            SettingsTopBar(onBack = onBack)

            GameplayCard(state = state, viewModel = viewModel)
            AudioCard(state = state, viewModel = viewModel)
            AppearanceCard(state = state, onThemeSelected = { palette ->
                viewModel.setBoardTheme(palette)
            })
            AboutCard(
                state = state,
                onCycleDefaultTime = viewModel::cycleDefaultTime,
                onResetStatistics = { showResetConfirm = true }
            )
        }
    }

    // Reset Statistics confirms in place, as the reference's showConfirmDialog did; the callback
    // parameter exists for symmetry with the other screens but the dialog lives here.
    if (showResetConfirm) {
        com.developersstop.checkmate.ui.components.ConfirmDialog(
            title = stringResource(R.string.clear_history_title),
            message = stringResource(R.string.clear_history_message),
            onConfirm = {
                showResetConfirm = false
                viewModel.resetStatistics()
            },
            onDismiss = { showResetConfirm = false }
        )
    }

    state.resetMessage?.let { message ->
        // Inline confirmation row; auto-dismisses via the ViewModel's timer-free approach of
        // staying visible until the screen is left, which matches the reference's behaviour of
        // silently clearing. A Scaffold-hosted Snackbar would be overkill here.
        val dismissLabel = stringResource(R.string.cd_clear_reset_message)
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = AppColors.Accent,
            modifier = Modifier
                .fillMaxWidth()
                // The visible text merges into the clickable node, so the node is not nameless — but its
                // only announced action would be "double tap to activate", which does not say what it
                // does. This is a dismiss control, and that is worth stating.
                .semantics { contentDescription = "$message — $dismissLabel" }
                .clickable(onClick = viewModel::consumeResetMessage)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun SettingsTopBar(onBack: () -> Unit) {
    // The reference gave every sub-screen its own top bar with a back arrow on the left and a
    // spacer on the right so the title stays centred.
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.developersstop.checkmate.ui.components.IconIconButton(
            icon = "←",
            onClick = onBack,
            contentDescription = stringResource(R.string.cd_back)
        )
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineSmall,
            color = AppColors.TextPrimary,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.width(36.dp))
    }
}

@Composable
private fun GameplayCard(state: SettingsUiState, viewModel: SettingsViewModel) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(text = stringResource(R.string.group_gameplay))

        SwitchRow(
            title = stringResource(R.string.opt_auto_flip),
            description = stringResource(R.string.opt_auto_flip_desc),
            checked = state.settings.autoFlip,
            onCheckedChange = viewModel::setAutoFlip
        )
        SwitchRow(
            title = stringResource(R.string.opt_move_confirm),
            description = stringResource(R.string.opt_move_confirm_desc),
            checked = state.settings.moveConfirm,
            onCheckedChange = viewModel::setMoveConfirm
        )
        SwitchRow(
            title = stringResource(R.string.opt_legal_moves),
            description = stringResource(R.string.opt_legal_moves_desc),
            checked = state.settings.showLegalMoves,
            onCheckedChange = viewModel::setShowLegalMoves
        )
    }
}

@Composable
private fun AudioCard(state: SettingsUiState, viewModel: SettingsViewModel) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(text = stringResource(R.string.group_audio_haptics))

        SwitchRow(
            title = stringResource(R.string.opt_sound),
            description = stringResource(R.string.opt_sound_desc),
            checked = state.settings.sound,
            onCheckedChange = viewModel::setSound
        )
        SwitchRow(
            title = stringResource(R.string.opt_haptics),
            // On a device with no vibrator the description explains why the switch is inert,
            // instead of silently accepting a preference with no effect.
            description = if (state.hapticsSupported) {
                stringResource(R.string.opt_haptics_desc)
            } else {
                "Not available on this device"
            },
            checked = state.settings.haptics && state.hapticsSupported,
            onCheckedChange = { enabled ->
                if (state.hapticsSupported) viewModel.setHaptics(enabled)
            }
        )
    }
}

@Composable
private fun AppearanceCard(state: SettingsUiState, onThemeSelected: (BoardPalette) -> Unit) {
    val spacing = CheckmateTheme.spacing

    AppCard(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(text = stringResource(R.string.group_appearance))

        Text(
            text = stringResource(R.string.board_theme),
            style = MaterialTheme.typography.titleSmall,
            color = AppColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            state.themeChoices.forEach { palette ->
                ThemeChip(
                    palette = palette,
                    selected = palette.id == state.settings.boardThemeId,
                    onClick = { onThemeSelected(palette) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        SettingRow(
            title = stringResource(R.string.piece_style),
            trailing = {
                Text(
                    text = stringResource(R.string.piece_style_value),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary
                )
            }
        )
    }
}

/**
 * One board-theme chip. The reference rendered a 10x10 colour swatch inline before the label;
 * the swatch colours are the reference's own inline `background:` values, held on
 * [BoardPalette.swatch].
 */
@Composable
private fun ThemeChip(
    palette: BoardPalette,
    selected: Boolean,
    onClick: () -> Unit
) {
    val label = when (palette.id) {
        "forest" -> stringResource(R.string.theme_forest)
        "wood" -> stringResource(R.string.theme_wood)
        "slate" -> stringResource(R.string.theme_slate)
        "blue" -> stringResource(R.string.theme_blue)
        else -> palette.label
    }

    val background = if (selected) AppColors.AccentDim else AppColors.BgApp
    val border = if (selected) AppColors.BorderAccent else AppColors.BorderSubtle
    val textColor = if (selected) AppColors.TextPrimary else AppColors.TextSecondary
    // Resolved outside the semantics block: [stringResource] is only callable from a composable body,
    // not from the SemanticsPropertyReceiver lambda.
    val unselectedLabel = stringResource(R.string.cd_board_theme, label)
    val selectedLabel = stringResource(R.string.cd_board_theme_selected, label)

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .then(
                Modifier
                    .background(background)
                    .border(1.dp, border)
            )
            .semantics {
                contentDescription = if (selected) {
                    selectedLabel
                } else {
                    unselectedLabel
                }
            }
            .clickable(
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // The swatch is the chip's colour sample, not content: without clearing it, the chip's leading
        // Spacer is an empty node in the accessibility tree.
        Spacer(
            modifier = Modifier
                .size(10.dp)
                .clip(AppShape.Tag)
                .background(palette.swatch)
                .clearAndSetSemantics { }
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = textColor
        )
    }
}

@Composable
private fun AboutCard(
    state: SettingsUiState,
    onCycleDefaultTime: () -> Unit,
    onResetStatistics: () -> Unit
) {
    AppCard(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(text = stringResource(R.string.group_preferences))

        val cycleLabel = stringResource(
            R.string.cd_cycle_default_time,
            timeControlLabel(state.settings.defaultMinutes)
        )
        val resetLabel = stringResource(R.string.cd_reset_statistics)

        SettingRow(
            title = stringResource(R.string.default_time_control),
            trailing = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier
                        // Without this the row announces the current value as text and never says that
                        // the "›" is a control, let alone what tapping it does.
                        .semantics { contentDescription = cycleLabel }
                        .clickable(role = Role.Button, onClick = onCycleDefaultTime)
                ) {
                    Text(
                        text = timeControlLabel(state.settings.defaultMinutes),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.TextSecondary
                    )
                    Text(
                        text = "›",
                        style = MaterialTheme.typography.bodyMedium,
                        color = AppColors.TextSecondary,
                        modifier = Modifier.clearAndSetSemantics { }
                    )
                }
            }
        )

        SettingRow(
            title = stringResource(R.string.reset_statistics),
            trailing = {
                Text(
                    // A lone "🗑" glyph: TalkBack reads it as the emoji name with no verb, and the
                    // crawler reads it as an unlabelled clickable. Named here, cleared of the glyph.
                    text = "🗑",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AppColors.TextSecondary,
                    modifier = Modifier
                        .clearAndSetSemantics { contentDescription = resetLabel }
                        .clickable(role = Role.Button, onClick = onResetStatistics)
                )
            }
        )

        SettingRow(
            title = stringResource(R.string.app_version),
            trailing = {
                Text(
                    // Read from BuildConfig so the label cannot drift from the version actually
                    // shipped, which is what the reference's hardcoded "v1.2.4 (Beta)" did.
                    text = stringResource(
                        R.string.app_version_value,
                        com.developersstop.checkmate.BuildConfig.VERSION_NAME
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = AppColors.TextSecondary
                )
            }
        )
    }
}
