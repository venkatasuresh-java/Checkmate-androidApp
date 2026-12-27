package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersstop.checkmate.R
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.domain.session.MatchResult
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.engine.PieceType
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType

/**
 * Yes/no modal (resign, offer draw, clear history): the reference's `#confirmModal` with
 * `#confirmInputWrap` hidden — `.modal-secondary-row` `.btn-secondary` Cancel ([onDismiss]) beside
 * `.btn-primary` Confirm ([onConfirm]). Confirm stays accent-filled even for destructive actions, as
 * in the reference.
 */
@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalScrim {
        ModalCard {
            ModalHeading(title, message)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryDialogButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
                PrimaryButton(stringResource(R.string.confirm), onConfirm, Modifier.weight(1f))
            }
        }
    }
}

/**
 * Custom-timer prompt: [ConfirmDialog]'s shell plus `#confirmInput { border: 1px solid
 * var(--border-accent); background: var(--bg-app); font-size: 15px / 700; text-align: center }`. The
 * input's `min`/`max` are live validation — out of range, Confirm dims to the disabled opacity and
 * does nothing, so [onSubmit] never sees an invalid value; the Done key runs the same check.
 */
@Composable
fun NumberPromptDialog(
    title: String,
    message: String,
    initialValue: Int,
    minValue: Int,
    maxValue: Int,
    onSubmit: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(initialValue, minValue, maxValue) { mutableStateOf(initialValue.toString()) }
    val candidate = text.trim().toIntOrNull()
    val valid = candidate != null && candidate in minValue..maxValue
    val submit = {
        val value = text.trim().toIntOrNull()
        if (value != null && value in minValue..maxValue) onSubmit(value)
    }

    ModalScrim {
        ModalCard {
            ModalHeading(title, message)
            BasicTextField(
                value = text,
                onValueChange = { raw -> text = raw.filter { it.isDigit() }.take(4) },
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShape.Chip)
                    .background(AppColors.BgApp)
                    .border(1.dp, AppColors.BorderAccent, shape = AppShape.Chip)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                textStyle = AppType.ButtonPrimary.copy(
                    fontSize = 15.sp,
                    textAlign = TextAlign.Center,
                    color = AppColors.TextPrimary
                ),
                cursorBrush = SolidColor(AppColors.Accent),
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submit() })
            )
            if (!valid) {
                // strings.xml has custom_timer_invalid ("1 and 180") but nothing for an arbitrary
                // range, so the message is composed from the dialog's own bounds.
                Text(
                    text = "Enter a whole number between $minValue and $maxValue",
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    style = AppType.SettingDesc,
                    color = AppColors.Danger,
                    textAlign = TextAlign.Center
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryDialogButton(stringResource(R.string.cancel), onDismiss, Modifier.weight(1f))
                PrimaryButton(
                    label = stringResource(R.string.confirm),
                    onClick = submit,
                    modifier = Modifier.weight(1f),
                    enabled = valid
                )
            }
        }
    }
}

/**
 * Promotion picker: `openPromotionModal(...)`'s `.promo-grid` of `.promo-choice` tiles, each drawing
 * `PIECE_UNICODE[color + type]` as [Piece.glyph] in [AppColors.PieceWhite] / [AppColors.PieceBlack].
 *
 * @param sidePieceColor side promoting — picks the glyph variant and its colour.
 * @param choices pieces to offer: `PROMOTION_CHOICES`, or the legal subset `TapOutcome` carries.
 * @param onDismiss the reference had no cancel here (a pawn must promote); Cancel is offered anyway so
 * the signature's `onDismiss` has a reachable control. Pass a no-op to keep the forced choice.
 */
@Composable
fun PromotionDialog(
    sidePieceColor: Color,
    choices: List<PieceType>,
    onPick: (PieceType) -> Unit,
    onDismiss: () -> Unit
) {
    val glyphColor = if (sidePieceColor == Color.WHITE) AppColors.PieceWhite else AppColors.PieceBlack
    ModalScrim {
        ModalCard {
            ModalHeading(
                title = stringResource(R.string.promote_pawn),
                message = stringResource(R.string.choose_a_piece),
                messageGap = 4
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                choices.forEach { type ->
                    val tileLabel = stringResource(R.string.promote_to, promotionName(type))
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            // The label is declared on the clickable node itself. Putting it only on
                            // the glyph's Text, as this did before, was a bug: [clearAndSetSemantics]
                            // marks that node as un-mergeable, so the clickable Box inherited nothing
                            // and reported an empty description — exactly the `CLASS='android.view.View',
                            // DESC='', CLICKABLE='true'` shape Firebase Robo's sweep matched, and the
                            // shape TalkBack reads as "button" with no name.
                            .semantics { contentDescription = tileLabel }
                            .clip(AppShape.Button)
                            .background(AppColors.BgCard)
                            .border(1.dp, AppColors.BorderAccent, shape = AppShape.Button)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = { onPick(type) }
                            )
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = Piece.glyph(Piece.of(sidePieceColor, type)),
                            // The glyph itself stays decorative: cleared rather than merged, so the
                            // tile is announced once as "Promote to Queen" instead of as a chess
                            // character followed by its label.
                            modifier = Modifier.clearAndSetSemantics { },
                            style = AppType.ButtonPrimary.copy(fontSize = 30.sp),
                            color = glyphColor,
                            maxLines = 1
                        )
                    }
                }
            }
            SecondaryDialogButton(
                label = stringResource(R.string.cancel),
                onClick = onDismiss,
                modifier = Modifier.padding(top = 12.dp)
            )
        }
    }
}

/** Localised tile name; a pawn or king cannot be a promotion target, hence the `else`. */
@Composable
private fun promotionName(type: PieceType): String = when (type) {
    PieceType.QUEEN -> stringResource(R.string.piece_queen)
    PieceType.ROOK -> stringResource(R.string.piece_rook)
    PieceType.BISHOP -> stringResource(R.string.piece_bishop)
    PieceType.KNIGHT -> stringResource(R.string.piece_knight)
    else -> type.sanLetter
}

/**
 * Result modal: what `endGame(...)` writes into `#gameOverModal` — `.trophy-icon` (🏆, or 🤝 for a
 * draw), `.modal-title`, `.modal-sub` from [MatchResult.subtitle], the `.modal-stats` pill, a
 * `.btn-primary` New Game and the `.modal-secondary-row` Review Board / Home grid.
 *
 * @param onSharePgn addition over the reference: the PGN sheet, as a third `.btn-secondary` row.
 */
@Composable
fun GameOverDialog(
    result: MatchResult,
    onNewGame: () -> Unit,
    onReview: () -> Unit,
    onHome: () -> Unit,
    onSharePgn: () -> Unit
) {
    val draw = result.outcome == MatchOutcome.DRAW
    val title = when {
        draw -> stringResource(R.string.result_draw)
        result.reason == EndReason.CHECKMATE -> stringResource(R.string.result_checkmate)
        result.reason == EndReason.STALEMATE -> stringResource(R.string.result_stalemate)
        result.reason == EndReason.TIMEOUT -> stringResource(R.string.result_timeout)
        result.reason == EndReason.RESIGNATION -> stringResource(R.string.result_resignation)
        else -> "${result.reason.label}!"
    }
    ModalScrim {
        ModalCard {
            // .trophy-icon { font-size: 42px; margin-bottom: 8px }
            Text(
                text = if (draw) "🤝" else "🏆",
                modifier = Modifier.padding(bottom = 8.dp),
                style = AppType.ButtonPrimary.copy(fontSize = 42.sp),
                color = AppColors.TextPrimary
            )
            Text(
                text = title, modifier = Modifier.fillMaxWidth(), style = AppType.ModalTitle,
                color = AppColors.TextPrimary, textAlign = TextAlign.Center
            )
            Text(
                text = result.subtitle, style = AppType.ModalSub, color = AppColors.TextSecondary,
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp), textAlign = TextAlign.Center
            )
            // .modal-stats { background: var(--bg-app); border: 1px solid var(--border-subtle);
            // border-radius: 999px; padding: 6px 12px; font-size: 11.5px / 600 }
            Text(
                text = stringResource(
                    R.string.modal_moves_and_time,
                    result.moveCount,
                    result.timeRemainingText
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(AppShape.Pill)
                    .background(AppColors.BgApp)
                    .border(1.dp, AppColors.BorderSubtle, shape = AppShape.Pill)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                style = AppType.Pill, color = AppColors.TextSecondary, textAlign = TextAlign.Center,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
            PrimaryButton(
                label = stringResource(R.string.new_game),
                onClick = onNewGame,
                modifier = Modifier.padding(top = 14.dp)
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SecondaryDialogButton(stringResource(R.string.review_board), onReview, Modifier.weight(1f))
                SecondaryDialogButton(stringResource(R.string.go_home), onHome, Modifier.weight(1f))
            }
            SecondaryDialogButton(
                label = stringResource(R.string.share_pgn),
                onClick = onSharePgn,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }
}

