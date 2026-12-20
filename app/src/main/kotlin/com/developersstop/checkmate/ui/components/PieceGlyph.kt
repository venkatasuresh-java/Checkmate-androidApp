package com.developersstop.checkmate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.developersstop.checkmate.R
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppShape

/**
 * Captured-piece strip under a player's name.
 *
 * Mirrors `renderCapturedPieces(...)`: `.captured-row { display: flex; align-items: center; gap:
 * 2px; font-size: 12px; color: var(--text-secondary); min-height: 16px; flex-wrap: wrap }` holding
 * the joined glyph string, then `.adv-badge { background: var(--bg-card-elevated); color:
 * var(--text-secondary); border: 1px solid var(--border-subtle); padding: 1px 6px; border-radius:
 * 999px; font-size: 10px; font-weight: 700; margin-left: 4px }` when the material difference is
 * positive.
 *
 * Deviation worth knowing: the CSS row wraps (`flex-wrap: wrap`) and grows to a second line.
 * Wrapping needs `FlowRow`, whose API was experimental in this BOM, so the glyph run ellipsizes at
 * 168.dp instead — one line, same minimum height, no new dependency. A side cannot legally hold
 * more than 15 captured pieces, so only long mid-game strips ellipsize.
 *
 * [pieces] are engine codes (see [Piece]) for the pieces this side captured, so the glyphs are the
 * captured enemies' own colour. The reference left them at the row's `--text-secondary` rather than
 * styling them like board pieces, and this matches that.
 *
 * @param advantage this side's material lead; the `+N` badge appears only when positive, matching
 * the reference's `diff > 0` test.
 */
@Composable
fun CapturedRow(
    pieces: List<Int>,
    advantage: Int,
    modifier: Modifier = Modifier
) {
    val emptyLabel = if (pieces.isEmpty()) stringResource(R.string.captured_none) else null
    Row(
        modifier = modifier
            .heightIn(min = 16.dp)
            .semantics(mergeDescendants = true) { emptyLabel?.let { contentDescription = it } },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        if (pieces.isNotEmpty()) {
            // One Text node for the whole run of glyphs, like the reference's joined <span>: the
            // space separators stand in for the row's 2px flex gap. weight(1f, fill = false) lets
            // the badge keep its room and ellipsizes a long capture run instead of wrapping it.
            Text(
                text = pieces.joinToString(" ") { Piece.glyph(it) },
                modifier = Modifier
                    .weight(1f, fill = false)
                    .widthIn(max = 168.dp),
                style = TextStyle(
                    fontFamily = FontFamily.SansSerif,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Normal,
                    color = AppColors.TextSecondary
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (advantage > 0) {
            Box(modifier = Modifier.padding(start = 4.dp)) {
                Text(
                    text = stringResource(R.string.material_advantage, advantage),
                    modifier = Modifier
                        .clip(AppShape.Pill)
                        .background(AppColors.BgCardElevated)
                        .border(1.dp, AppColors.BorderSubtle, shape = AppShape.Pill)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppColors.TextSecondary
                    )
                )
            }
        }
    }
}

/**
 * A single piece glyph as text.
 *
 * Mirrors `.piece-white { color: #ffffff; text-shadow: 0 1px 2px rgba(0,0,0,0.85), 0 0 1px #000;
 * line-height: 1 }` and `.piece-black { color: #161c18; text-shadow: 0 1px 0
 * rgba(255,255,255,0.25); line-height: 1 }`; the colour comes from [AppColors.PieceWhite] /
 * [AppColors.PieceBlack] selected by [Piece.isWhite], and `line-height: 1` becomes
 * `lineHeight = fontSize` so a glyph never adds leading that would shift a player bar.
 *
 * The CSS stacks two shadows and Compose carries one, so each rule keeps its dominant shadow
 * ([AppColors.PieceWhiteShadow] dark halo for white, [AppColors.PieceBlackHighlight] light lift for
 * black). Board squares can still overlay the canvas shadow the board renderer draws.
 *
 * Like the reference's `pointer-events: none` spans this is decorative: it adds no accessibility
 * label of its own, so the surrounding square or tile supplies the description (`R.string.cd_square`
 * on the board, the promotion tile's `R.string.promote_to`).
 *
 * @param code engine piece code; [Piece.EMPTY] renders an empty string in [AppColors.PieceWhite].
 * @param fontSize caller's size — `.square { font-size: clamp(23px, 7.2vw, 34px) }` on the board,
 * 13px in a `.player-name`, 30px in a `.promo-choice`.
 */
@Composable
fun PieceText(
    code: Int,
    fontSize: TextUnit,
    modifier: Modifier = Modifier
) {
    val white = Piece.isWhite(code)
    val shadow = if (white) {
        Shadow(
            color = AppColors.PieceWhiteShadow,
            offset = Offset(0f, 1f),
            blurRadius = 2f
        )
    } else {
        Shadow(
            color = AppColors.PieceBlackHighlight,
            offset = Offset(0f, 1f),
            blurRadius = 0f
        )
    }
    Text(
        text = Piece.glyph(code),
        modifier = modifier,
        style = TextStyle(
            fontFamily = FontFamily.SansSerif,
            fontSize = fontSize,
            lineHeight = fontSize,
            color = if (white) AppColors.PieceWhite else AppColors.PieceBlack,
            shadow = shadow
        ),
        maxLines = 1
    )
}
