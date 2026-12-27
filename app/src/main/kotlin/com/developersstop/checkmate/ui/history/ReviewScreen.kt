package com.developersstop.checkmate.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.developersstop.checkmate.R
import com.developersstop.checkmate.domain.session.ReviewEntry
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.Position
import com.developersstop.checkmate.ui.board.ChessBoard
import com.developersstop.checkmate.ui.components.ActionTile
import com.developersstop.checkmate.ui.components.IconIconButton
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.adaptive.maxContentWidthFor
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Replay of one stored match — the port of the reference's `openHistoryReview(id)`.
 *
 * A finished game is immutable, so unlike the live match screen this holds no session: it owns a
 * position list and an index, and steps through them. Taps are disabled and only Prev/Next/Exit
 * are offered, matching the reference's review bar.
 */
@Composable
fun ReviewScreen(
    gameId: Long,
    viewModel: HistoryViewModel,
    onBack: () -> Unit
) {
    val spacing = CheckmateTheme.spacing

    // Loaded once per game id. `remember(gameId)` re-loads when the destination is recycled for a
    // different record; a plain remember would replay the previous game.
    var game by remember(gameId) { mutableStateOf<com.developersstop.checkmate.data.repository.ReplayableGame?>(null) }
    var ply by remember(gameId) { mutableStateOf(0) }

    LaunchedEffect(gameId) {
        game = viewModel.loadForReplay(gameId)
    }

    val loaded = game
    if (loaded == null) {
        // Either still loading or the record was unreadable; both are the same UI decision —
        // show a quiet "no data" frame rather than a crash or an empty board forever.
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                text = stringResource(R.string.no_matches_found),
                style = AppType.Body,
                color = AppColors.TextSecondary
            )
        }
        return
    }

    val positions: List<Position> = loaded.positions
    val plyIndex = ply.coerceIn(0, positions.size - 1)
    val displayed = positions[plyIndex]
    val lastMove: Move? = loaded.plies.getOrNull(plyIndex - 1)?.move

    // Cap and centre the review column so a wide window does not stretch the board and its
    // controls across the whole screen; phones are narrower than the cap so they see no change.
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
        verticalArrangement = Arrangement.spacedBy(spacing.gameGap)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconIconButton(
                icon = "←",
                onClick = onBack,
                contentDescription = stringResource(R.string.cd_back)
            )
            Text(
                text = stringResource(R.string.review_mode),
                style = AppType.ScreenTitle,
                color = AppColors.TextPrimary,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Text(
                text = stringResource(R.string.move_index, plyIndex, positions.size - 1),
                style = AppType.Pill,
                color = AppColors.TextSecondary
            )
        }

        Text(
            text = stringResource(R.string.players_vs, loaded.whiteName, loaded.blackName) +
                "  •  " + stringResource(
                R.string.outcome_and_reason,
                loaded.outcome.label,
                loaded.reason.label
            ),
            style = AppType.Body,
            color = AppColors.TextSecondary
        )

        ChessBoard(
            board = displayed.board,
            flipped = false,
            selectedSquare = null,
            legalTargets = emptyList(),
            lastMove = lastMove,
            checkSquare = null,
            showLegalMoves = false,
            pendingTargetSquare = null,
            interactive = false,
            onSquareTap = {},
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            ActionTile(
                symbol = "◀",
                label = stringResource(R.string.review_prev),
                onClick = { if (ply > 0) ply-- },
                modifier = Modifier.weight(1f),
                enabled = ply > 0
            )
            ActionTile(
                symbol = "▶",
                label = stringResource(R.string.review_next),
                onClick = { if (ply < positions.size - 1) ply++ },
                modifier = Modifier.weight(1f),
                enabled = ply < positions.size - 1
            )
        }
    }
    }
}
