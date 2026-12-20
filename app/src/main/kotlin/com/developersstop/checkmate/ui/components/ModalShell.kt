package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape
import com.developersstop.checkmate.ui.theme.AppType

/**
 * Full-screen scrim with the modal card centred in it. Mirrors `.modal-backdrop { position: absolute;
 * inset: 0; background: rgba(6,12,8,0.66); backdrop-filter: blur(2px); display: flex; align-items:
 * center; justify-content: center; padding: 20px }` — [AppColors.ModalBackdrop] is that rgba value.
 *
 * Two deliberate departures:
 * - `backdrop-filter: blur(2px)` is not reproduced. RenderEffect needs API 31 and minSdk is 24, and
 *   no dependency here provides a blur. The scrim colour alone already reads as the reference does.
 * - The scrim is not clickable. The reference never bound a handler to `.modal-backdrop` either:
 *   every modal closed through its own buttons. Keeping the scrim inert also removes the ambiguity of
 *   a tap landing on the card versus beside it. Each dialog wires its `onDismiss` to a visible
 *   control, so no dialog can trap the caller; a screen that wants the system Back button to close
 *   one routes it to that same `onDismiss`.
 */
@Composable
internal fun ModalScrim(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize().background(AppColors.ModalBackdrop))
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center
        ) { content() }
    }
}

/**
 * The modal card: `.modal-card { width: 100%; max-width: 320px; background: #0f1f16; border: 1px
 * solid #264d37; border-radius: 18px; padding: 22px 18px; text-align: center; box-shadow: 0 20px 50px
 * rgba(0,0,0,0.7) }` — [AppColors.ModalCard], [AppColors.ModalBorder] and [AppShape.Modal] hold those
 * three values, and [Modifier.shadow] stands in for the box-shadow.
 *
 * `text-align: center` becomes [Alignment.CenterHorizontally] here; each text inside still needs
 * [TextAlign.Center], because Compose centres nodes and text independently.
 */
@Composable
internal fun ModalCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .widthIn(max = 320.dp)
            .shadow(elevation = 20.dp, shape = AppShape.Modal)
            .clip(AppShape.Modal)
            .background(AppColors.ModalCard)
            .border(1.dp, AppColors.ModalBorder, shape = AppShape.Modal)
            .padding(horizontal = 18.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        content = content
    )
}

/**
 * `.modal-title` + `.modal-sub`, the header pair the confirm, timer and promotion modals all shared.
 * The title takes the 19px those three set inline rather than `.modal-title`'s base 22px/800.
 *
 * @param messageGap the `.modal-sub` `margin-bottom`: 12px in the confirm and timer modals, 4px in
 * the promotion modal's inline override.
 */
@Composable
internal fun ModalHeading(title: String, message: String, messageGap: Int = 12) {
    Text(
        text = title,
        modifier = Modifier.fillMaxWidth(),
        style = AppType.ModalTitle.copy(fontSize = 19.sp, textAlign = TextAlign.Center),
        color = AppColors.TextPrimary
    )
    Text(
        text = message,
        modifier = Modifier.fillMaxWidth().padding(bottom = messageGap.dp),
        style = AppType.ModalSub,
        color = AppColors.TextSecondary,
        textAlign = TextAlign.Center
    )
}

/**
 * Secondary modal action: `.btn-secondary { background: var(--bg-card); border: 1px solid
 * var(--border-subtle); color: var(--text-primary); padding: 10px; border-radius: 10px; font-size:
 * 12.5px; font-weight: 600 }`, with `:active { border-color: var(--border-accent) }` mapped to the
 * press state since a phone has no hover. Pair it 8.dp from [PrimaryButton] to reproduce
 * `.modal-secondary-row { grid-template-columns: 1fr 1fr; gap: 8px }`.
 */
@Composable
internal fun SecondaryDialogButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed = interaction.collectIsPressedAsState().value
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(AppShape.Chip)
            .background(AppColors.BgCard)
            .border(
                width = 1.dp,
                color = if (pressed) AppColors.BorderAccent else AppColors.BorderSubtle,
                shape = AppShape.Chip
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            modifier = Modifier.fillMaxWidth(),
            style = AppType.ButtonPrimary.copy(fontSize = 12.5.sp, textAlign = TextAlign.Center),
            color = AppColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
