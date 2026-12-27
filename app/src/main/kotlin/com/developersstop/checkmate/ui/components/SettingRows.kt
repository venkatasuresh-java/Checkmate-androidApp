package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppType

/** Track size from `.switch { width: 42px; height: 24px }` / `.slider { border-radius: 24px }`. */
private val SwitchTrackWidth = 42.dp
private val SwitchTrackHeight = 24.dp

/** Knob size from `.slider:before { height: 18px; width: 18px; left: 2px; bottom: 2px }`. */
private val SwitchKnobSize = 18.dp

/** Travel of `input:checked + .slider:before { transform: translateX(18px) }`. */
private val SwitchKnobTravel = 18.dp

/**
 * One settings list row: title plus optional description on the left, [trailing] control on the
 * right, hairline rule under the row.
 *
 * Mirrors `.setting-row { display: flex; align-items: center; justify-content: space-between; gap:
 * 10px; padding: 10px 0; border-bottom: 1px solid var(--border-subtle) }`, with the text column
 * carrying `.setting-title { 13.5px / 600 }` and `.setting-desc { 11px; color: var(--text-muted);
 * margin-top: 2px }`.
 *
 * Two deliberate differences from the CSS:
 * - `.setting-row:last-child { border-bottom: none }` cannot be reproduced by a standalone
 *   composable that does not know it is last, so the rule is always drawn; the enclosing
 *   [AppCard]'s padding absorbs the final one.
 * - The row gap and padding are the CSS literals 10.dp rather than spacing tokens, because the
 *   reference fixed them at 10px there while `LocalAppSpacing` only describes card/screen gaps.
 *
 * @param description secondary line; pass `null` for a title-only row (Board Theme, Piece Style).
 * @param trailing right-hand control: a value label, [AppSwitch], `IconIconButton`, …
 */
@Composable
fun SettingRow(
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit
) {
    // One Column node for the row plus its underline, so the caller's `modifier` (and its
    // `Modifier.weight` from a parent Column) applies to the whole row rather than to the text line
    // alone, and the group does not have to keep the two children vertical itself.
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    modifier = Modifier.fillMaxWidth(),
                    style = AppType.SettingTitle,
                    color = AppColors.TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (description != null) {
                    Text(
                        text = description,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        style = AppType.SettingDesc,
                        color = AppColors.TextMuted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Box(contentAlignment = Alignment.CenterEnd) { trailing() }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(AppColors.BorderSubtle)
        )
    }
}

/**
 * A [SettingRow] whose trailing control is the reference's toggle.
 *
 * Mirrors `.switch` / `.slider` / `input:checked + .slider`: a 42x24 pill track on `--bg-app` with
 * a `--border-subtle` outline, an 18.dp white knob inset 2.dp from the track edge, and the track
 * flipping to `--accent` fill + `--accent` border when checked. The CSS `transition: 0.2s` on the
 * knob is not reproduced — that would need `androidx.compose.animation`, which is not among this
 * module's declared dependencies.
 */
@Composable
fun SwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    SettingRow(
        title = title,
        description = description,
        modifier = modifier,
        trailing = {
            AppSwitch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                // The track is a bare Box with no text anywhere in it, so without this the only node
                // Robo or TalkBack can reach is a clickable View with an empty description. The row's
                // own title is the label the control was missing.
                contentDescription = title
            )
        }
    )
}

/**
 * The bare `.switch` control, public so a row that is not a settings line — the locked
 * Human-vs-AI card's `.lock-switch-pill`, for instance — can host the same toggle treatment.
 *
 * @param contentDescription what the toggle controls, spoken together with its on/off state. Required
 *   rather than optional: the control is a shaped Box with no text in its subtree, so an omitted label
 *   leaves a clickable node the accessibility services can see but cannot name. Firebase Robo's
 *   generic sweep — `CLASS='android.view.View', DESC='', CLICKABLE='true'` — matched 44 such nodes in
 *   the landscape crawl run and 25 in portrait, and this control was a repeat offender.
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier
) {
    val trackShape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            // The name goes on in its own semantics pass; the state and the role come from
            // [toggleable] below, which is what reports On/Off to TalkBack.
            .semantics { this.contentDescription = contentDescription }
            .width(SwitchTrackWidth)
            .height(SwitchTrackHeight)
            .clip(trackShape)
            .background(if (checked) AppColors.Accent else AppColors.BgApp)
            .border(
                width = 1.dp,
                color = if (checked) AppColors.Accent else AppColors.BorderSubtle,
                shape = trackShape
            )
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .size(SwitchKnobSize)
                .offset(x = 2.dp + SwitchKnobTravel * (if (checked) 1f else 0f))
                .clip(CircleShape)
                .background(Color.White)
        )
    }
}
