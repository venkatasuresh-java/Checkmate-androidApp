package com.developersstop.checkmate.ui.game

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.developersstop.checkmate.R
import com.developersstop.checkmate.domain.session.MoveListRow
import com.developersstop.checkmate.domain.session.ReviewEntry
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.ui.adaptive.SidePanelGap
import com.developersstop.checkmate.ui.adaptive.controlRailWidthFor
import com.developersstop.checkmate.ui.board.ChessBoard
import com.developersstop.checkmate.ui.components.ActionTile
import com.developersstop.checkmate.ui.components.CapturedRow
import com.developersstop.checkmate.ui.components.ConfirmDialog
import com.developersstop.checkmate.ui.components.GameOverDialog
import com.developersstop.checkmate.ui.components.IconIconButton
import com.developersstop.checkmate.ui.components.PromotionDialog
import com.developersstop.checkmate.ui.theme.AppColors
import com.developersstop.checkmate.ui.theme.AppType
import com.developersstop.checkmate.ui.theme.CheckmateTheme

/**
 * Active-match screen — the port of the reference's `#screen-game`.
 *
 * Same vertical stack: top bar (pause / banner / mute + flip), opponent bar, coordinate-railed
 * board, player bar, conditional confirmation or review bar, four action tiles. Below that it adds
 * the one thing the reference never had: a SAN move list.
 *
 * Dialogs are rendered here as overlay state from [GameViewModel.dialog] rather than as navigation
 * destinations, matching how the reference toggled `.modal-backdrop.active`.
 */
@Composable
fun GameScreen(
    viewModel: GameViewModel,
    snackbarHostState: SnackbarHostState,
    onPauseAndExit: () -> Unit,
    onOpenSettings: () -> Unit,
    onReviewEntered: (ReviewEntry) -> Unit,
    onNewGame: () -> Unit,
    onExitReview: (ReviewEntry) -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val spacing = CheckmateTheme.spacing

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // The PGN the last share produced, kept for the snackbar's "Share PGN" action.
    var sharedPgn by remember { mutableStateOf("") }

    val pgnCopiedText = stringResource(R.string.pgn_copied)
    val shareActionText = stringResource(R.string.share_pgn)
    val chooserTitle = stringResource(R.string.share_chooser_title)
    val noSavedGameText = stringResource(R.string.error_no_saved_game)
    val incompatibleSavedGameText = stringResource(R.string.error_saved_game_incompatible)

    // Collecting the event flow (not a state flow) is what makes the snackbar actually appear:
    // showSnackbar suspends for its whole duration, and nothing here mutates state while it is
    // suspended, so the coroutine cannot cancel itself mid-display.
    LaunchedEffect(viewModel) {
        viewModel.notices.collect { notice ->
            val result = snackbarHostState.showSnackbar(
                message = when (notice) {
                    MatchNotice.PgnCopied -> pgnCopiedText
                    MatchNotice.NoSavedGame -> noSavedGameText
                    MatchNotice.SavedGameIncompatible -> incompatibleSavedGameText
                },
                actionLabel = shareActionText,
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed && sharedPgn.isNotBlank()) {
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, sharedPgn)
                }
                try {
                    context.startActivity(Intent.createChooser(share, chooserTitle))
                } catch (_: ActivityNotFoundException) {
                    // No app on the device accepts plain text. The copy already happened.
                }
            }
        }
    }

    val ui = state ?: run {
        // No session: reached via the resume card with nothing saved, or the match was cleared.
        // Say so, and say it where the player can read it, instead of a title floating alone.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(spacing.screenHorizontal),
            contentAlignment = Alignment.Center
        ) {
            Text(
                // "No matches found" is the history screen's copy and would read as an empty
                // history here; this screen has no records to talk about, only a match that is
                // missing. The resume failure is named the same way the snackbar names it.
                text = noSavedGameText,
                style = AppType.Body,
                color = AppColors.TextSecondary,
                textAlign = TextAlign.Center
            )
        }
        return
    }

    val window = CheckmateTheme.window
    val sideBySide = window.prefersSidePanel

    // Vertical margin costs this screen more than it looks worth, because only the side-by-side layout
    // is height-bound: there the board's side is `min(columnWidth, rowHeight) - 2 rails`, so every dp of
    // margin above or below the Row is a dp taken straight off the squares — 1/8 dp off each one. On the
    // 427dp-tall landscape window this app was crawled at, the 8dp margin plus the top bar sitting inside
    // the column left 42.6dp cells, under the 48dp recommended touch target. The margin stays 8dp in the
    // vertical stack, where it separates the board from the bars that surround it; in the side-by-side
    // branch the Row is the Column's only child and the margin only separates the board from the window
    // edge, which the system insets already cover.
    val screenVerticalPadding = if (sideBySide) 4.dp else 8.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .padding(horizontal = spacing.screenHorizontal, vertical = screenVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(spacing.gameGap)
    ) {
        val topIsWhite = !ui.flipped
        val topPlayerSide = if (topIsWhite) Color.WHITE else Color.BLACK
        val bottomPlayerSide = if (topIsWhite) Color.BLACK else Color.WHITE

        val topBar = @Composable {
            GameTopBar(
                state = ui,
                onPauseAndExit = onPauseAndExit,
                onToggleSound = viewModel::toggleSound,
                onFlipBoard = viewModel::flipBoard,
                onOpenMoveList = viewModel::toggleMoveList
            )
        }

        if (sideBySide) {
            // Tablet / landscape: board on the left, control rail on the right.
            //
            // Two changes, both aimed at the same measured problem. On the 948x427dp landscape window
            // this app was crawled at, a 1f/1f split gave each column 452dp and the board 341dp —
            // 42.6dp squares, under the 48dp recommended touch target — while the extra width the
            // control column had taken could not be spent: [ChessBoard] sizes itself by
            // `min(maxWidth, maxHeight)`, so a height-bound board is indifferent to how much width it
            // is offered.
            //
            // (1) The rail takes a clamped width from [controlRailWidthFor] instead of half the row.
            // (2) The top bar moves into the rail. Vertical space is the only axis that can grow this
            //     board, so the bar that used to sit above it — 36dp plus its gap — is given back to
            //     the board column. Board side goes from 341dp to roughly 383dp, i.e. 48dp squares.
            // The rail's width comes from the measured window rather than from a constraints scope:
            // the two columns fill this Row exactly, so window width minus the screen's own horizontal
            // padding *is* the width they share, and the number [controlRailWidthFor] returns is the
            // number the Row then lays out — which is what makes it assertable in a unit test.
            val railWidth = controlRailWidthFor(
                hostWidth = window.width - spacing.screenHorizontal * 2,
                band = window.widthBand
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(SidePanelGap),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.Center
                ) {
                    ChessBoard(
                        board = ui.position.board,
                        flipped = ui.flipped,
                        selectedSquare = ui.selectedSquare,
                        legalTargets = ui.legalTargets,
                        lastMove = ui.lastMove,
                        checkSquare = ui.checkSquare,
                        showLegalMoves = ui.showLegalMoves,
                        pendingTargetSquare = ui.pendingTargetSquare,
                        interactive = ui.boardInteractive,
                        onSquareTap = viewModel::onSquareTapped,
                        // Height, not width: the board is the square left by `min(maxWidth,
                        // maxHeight)`, and in a side-by-side window that is the height. Asking for
                        // the height is what lets it use the vertical space the top bar gave up.
                        modifier = Modifier.fillMaxHeight()
                    )
                }

                    Column(
                        modifier = Modifier
                            .width(railWidth)
                            .fillMaxHeight()
                            // The rail now carries the top bar too, and on a short landscape window
                            // the bars + move list + tiles still exceed the board's height; let the
                            // rail scroll rather than clip the tiles.
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(spacing.gameGap)
                    ) {
                        topBar()
                        PlayerBar(state = ui, side = topPlayerSide, modifier = Modifier.fillMaxWidth())
                        PlayerBar(state = ui, side = bottomPlayerSide, modifier = Modifier.fillMaxWidth())
                        ConditionalBars(state = ui, viewModel = viewModel, onExitReview = onExitReview)
                        if (ui.showMoveList) {
                            MoveListPanel(rows = ui.moveRows, onRowTap = { ply ->
                                if (ui.isReviewing) {
                                    viewModel.seekReview(ply)
                                } else {
                                    viewModel.enterReview(ReviewEntry.GAME_SCREEN)
                                    viewModel.seekReview(ply)
                                }
                            })
                        }
                        if (!ui.isReviewing) {
                            GameActions(state = ui, viewModel = viewModel)
                        }
                    }
            }
        } else {
            // Compact portrait: traditional vertical stack — bar, opponent, board, player, actions.
            // Here the bar stays above the board because the board is *width*-bound, so trading its
            // height for a control column would cost the board and buy nothing.
            topBar()

            PlayerBar(
                state = ui,
                side = topPlayerSide,
                modifier = Modifier.fillMaxWidth()
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                ChessBoard(
                    board = ui.position.board,
                    flipped = ui.flipped,
                    selectedSquare = ui.selectedSquare,
                    legalTargets = ui.legalTargets,
                    lastMove = ui.lastMove,
                    checkSquare = ui.checkSquare,
                    showLegalMoves = ui.showLegalMoves,
                    pendingTargetSquare = ui.pendingTargetSquare,
                    interactive = ui.boardInteractive,
                    onSquareTap = viewModel::onSquareTapped,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            PlayerBar(
                state = ui,
                side = bottomPlayerSide,
                modifier = Modifier.fillMaxWidth()
            )

            ConditionalBars(state = ui, viewModel = viewModel, onExitReview = onExitReview)

            if (ui.showMoveList) {
                MoveListPanel(rows = ui.moveRows, onRowTap = { ply ->
                    if (ui.isReviewing) {
                        viewModel.seekReview(ply)
                    } else {
                        viewModel.enterReview(ReviewEntry.GAME_SCREEN)
                        viewModel.seekReview(ply)
                    }
                })
            }

            if (!ui.isReviewing) {
                GameActions(state = ui, viewModel = viewModel)
            }
        }
    }

    DialogLayer(
        dialog = dialog,
        state = ui,
        viewModel = viewModel,
        clipboard = clipboard,
        onPgnReady = { pgn -> sharedPgn = pgn },
        onNewGame = onNewGame,
        onReview = {
            val entry = ReviewEntry.GAME_OVER_MODAL
            viewModel.enterReview(entry)
            onReviewEntered(entry)
        },
        onHome = onPauseAndExit,
        onExitReview = onExitReview
    )
}

// ── Top bar ──────────────────────────────────────────────────────────────────────

@Composable
private fun GameTopBar(
    state: GameUiState,
    onPauseAndExit: () -> Unit,
    onToggleSound: () -> Unit,
    onFlipBoard: () -> Unit,
    onOpenMoveList: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        IconIconButton(
            icon = "← ‖",
            onClick = onPauseAndExit,
            contentDescription = stringResource(R.string.pause_and_exit)
        )

        Text(
            text = state.bannerText(),
            style = AppType.ScreenTitle,
            // D1: a live game now reads "White to move" / "Black to move" and turns red on check,
            // instead of the reference's constant "Checkmate".
            color = if (state.bannerIsWarning) AppColors.CheckText else AppColors.TextPrimary,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        IconIconButton(
            icon = if (state.soundOn) "🔊" else "🔇",
            onClick = onToggleSound,
            contentDescription = stringResource(R.string.toggle_sound)
        )
        IconIconButton(
            icon = "⟳",
            onClick = onFlipBoard,
            contentDescription = stringResource(R.string.flip_board)
        )
        IconIconButton(
            icon = "☰",
            onClick = onOpenMoveList,
            contentDescription = stringResource(R.string.move_list_toggle)
        )
    }
}

// ── Player bars ──────────────────────────────────────────────────────────────────

@Composable
private fun PlayerBar(
    state: GameUiState,
    side: Color,
    modifier: Modifier = Modifier
) {
    val isWhite = side == Color.WHITE
    val name = if (isWhite) state.whiteName else state.blackName
    val captured = if (isWhite) state.whiteCaptured else state.blackCaptured
    val advantage = if (isWhite) state.whiteAdvantage else state.blackAdvantage
    val clockText = if (isWhite) state.whiteClockText else state.blackClockText
    val isTicking = state.clockActive == side

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                // The reference prefixed each name with the piece glyph of that side.
                text = "${if (isWhite) "♙" else "♟"} $name ${stringResource(
                    if (isWhite) R.string.white_side else R.string.black_side
                )}",
                style = AppType.PlayerName,
                color = AppColors.TextPrimary,
                maxLines = 1
            )
            CapturedRow(pieces = captured, advantage = advantage)
        }

        ClockBox(
            text = clockText,
            active = isTicking && state.phase == com.developersstop.checkmate.domain.session.MatchPhase.ACTIVE,
            unlimited = state.unlimitedClock
        )
    }
}

/** `.clock-box` and `.clock-box.active-turn`: accent-filled with a glow while that side is to move. */
@Composable
private fun ClockBox(text: String, active: Boolean, unlimited: Boolean) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .then(
                if (active) {
                    Modifier
                        .background(AppColors.Accent)
                        .border(1.dp, AppColors.Accent)
                } else {
                    Modifier
                        .background(AppColors.BgCard)
                        .border(1.dp, AppColors.BorderSubtle)
                }
            )
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Text(
            text = if (unlimited) stringResource(R.string.infinite_clock) else "⏱ $text",
            style = AppType.Clock,
            color = if (active) AppColors.OnAccent else AppColors.TextPrimary
        )
    }
}

// ── Confirm / review bars ────────────────────────────────────────────────────────

@Composable
private fun ConditionalBars(
    state: GameUiState,
    viewModel: GameViewModel,
    onExitReview: (ReviewEntry) -> Unit
) {
    if (state.isReviewing) {
        ReviewBar(
            index = state.reviewIndex ?: 0,
            total = state.reviewTotal,
            onPrev = { viewModel.stepReview(-1) },
            onNext = { viewModel.stepReview(1) },
            // D6: exit returns wherever review began, so the caller navigates there.
            onExit = {
                viewModel.exitReview()?.let(onExitReview)
            }
        )
    } else if (state.pendingTargetSquare != null) {
        ConfirmationBar(
            label = state.pendingMoveLabel ?: "",
            onCancel = viewModel::cancelPendingMove,
            onConfirm = viewModel::confirmPendingMove
        )
    }
}

@Composable
private fun ConfirmationBar(label: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.BgCardElevated)
            .border(1.dp, AppColors.BorderAccent)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = AppType.Body,
            color = AppColors.TextPrimary,
            maxLines = 1
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BarButton(text = stringResource(R.string.cancel), accent = false, onClick = onCancel)
            BarButton(text = "✓ ${stringResource(R.string.confirm)}", accent = true, onClick = onConfirm)
        }
    }
}

@Composable
private fun ReviewBar(index: Int, total: Int, onPrev: () -> Unit, onNext: () -> Unit, onExit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.BgCardElevated)
            .border(1.dp, AppColors.BorderAccent)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(R.string.move_index, index, total),
            style = AppType.Body,
            color = AppColors.TextPrimary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            BarButton(text = "◀ ${stringResource(R.string.review_prev)}", accent = false, onClick = onPrev)
            BarButton(text = "${stringResource(R.string.review_next)} ▶", accent = false, onClick = onNext)
            BarButton(text = stringResource(R.string.review_exit), accent = true, onClick = onExit)
        }
    }
}

@Composable
private fun BarButton(text: String, accent: Boolean, onClick: () -> Unit) {
    Text(
        text = text,
        style = AppType.Pill,
        color = if (accent) AppColors.Accent else AppColors.TextPrimary,
        modifier = Modifier
            .background(AppColors.BgApp)
            .border(
                1.dp,
                if (accent) AppColors.BorderAccent else AppColors.BorderSubtle
            )
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp)
    )
}

// ── Move list (the reference had none) ───────────────────────────────────────────

@Composable
private fun MoveListPanel(rows: List<MoveListRow>, onRowTap: (Int) -> Unit) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp)
    ) {
        items(count = rows.size) { index ->
            val row = rows[index]
            val san = buildString {
                row.whiteSan?.let { append(it) }
                row.blackSan?.let { append(" ").append(it) }
            }.ifEmpty { "—" }
            val rowLabel = stringResource(R.string.cd_move_list_row, row.moveNumber, san)

            Column(
                modifier = Modifier
                    .width(96.dp)
                    .background(AppColors.BgCard)
                    .border(1.dp, AppColors.BorderSubtle)
                    // A 96dp-wide tile is well under the 48dp touch target only in the vertical axis, but
                    // it had no name at all: the crawler matched it as an unlabelled clickable, and
                    // TalkBack read the move number and SAN as two separate fragments of text.
                    .semantics { contentDescription = rowLabel }
                    .clickable(
                        role = Role.Button,
                        onClick = {
                            // Tapping a row jumps to the position after the later of its two plies.
                            onRowTap(row.blackPly ?: row.whitePly ?: 0)
                        }
                    )
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${row.moveNumber}.",
                    style = AppType.Pill,
                    color = AppColors.TextMuted
                )
                Text(
                    text = san,
                    style = AppType.Body,
                    color = AppColors.TextPrimary,
                    maxLines = 2
                )
            }
        }
    }
}

// ── Action tiles ─────────────────────────────────────────────────────────────────

@Composable
private fun GameActions(state: GameUiState, viewModel: GameViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        ActionTile(
            symbol = "↩",
            label = stringResource(R.string.undo),
            onClick = viewModel::undo,
            enabled = state.canUndo,
            modifier = Modifier.weight(1f)
        )
        ActionTile(
            symbol = "⟳",
            label = stringResource(R.string.flip_board),
            onClick = viewModel::flipBoard,
            modifier = Modifier.weight(1f)
        )
        ActionTile(
            symbol = "½",
            label = stringResource(R.string.offer_draw),
            onClick = viewModel::requestDraw,
            modifier = Modifier.weight(1f)
        )
        ActionTile(
            symbol = "⚑",
            label = stringResource(R.string.resign),
            onClick = viewModel::requestResign,
            modifier = Modifier.weight(1f)
        )
    }
}

// ── Dialogs ──────────────────────────────────────────────────────────────────────

@Composable
private fun DialogLayer(
    dialog: GameDialog,
    state: GameUiState,
    viewModel: GameViewModel,
    clipboard: ClipboardManager,
    onPgnReady: (String) -> Unit,
    onNewGame: () -> Unit,
    onReview: () -> Unit,
    onHome: () -> Unit,
    onExitReview: (ReviewEntry) -> Unit
) {
    when (dialog) {
        GameDialog.None -> Unit

        is GameDialog.ConfirmDraw -> ConfirmDialog(
            title = stringResource(R.string.offer_draw_title),
            message = stringResource(R.string.offer_draw_message),
            onConfirm = viewModel::agreeToDraw,
            onDismiss = viewModel::dismissDialog
        )

        is GameDialog.ConfirmResign -> ConfirmDialog(
            title = stringResource(R.string.resign_title),
            message = stringResource(
                R.string.resign_message,
                if (dialog.loserSide == Color.WHITE) state.whiteName else state.blackName
            ),
            onConfirm = viewModel::confirmResign,
            onDismiss = viewModel::dismissDialog
        )

        is GameDialog.Promotion -> PromotionDialog(
            sidePieceColor = state.livePosition.sideToMove,
            choices = dialog.choices,
            onPick = viewModel::pickPromotion,
            onDismiss = viewModel::cancelPromotion
        )

        is GameDialog.GameOver -> GameOverDialog(
            result = dialog.result,
            onNewGame = onNewGame,
            onReview = onReview,
            onHome = onHome,
            onSharePgn = {
                val pgn = viewModel.pgnText()
                if (pgn.isNotEmpty()) {
                    // Remembered for the snackbar's "Share PGN" action; the clipboard write is the
                    // copy the reference never had.
                    onPgnReady(pgn)
                    clipboard.setText(AnnotatedString(pgn))
                    viewModel.notifyPgnCopied()
                }
            }
        )
    }
}
