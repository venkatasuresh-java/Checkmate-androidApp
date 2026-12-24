package com.developersstop.checkmate.domain.session

import com.developersstop.checkmate.domain.ChessClock
import com.developersstop.checkmate.domain.formatClock
import com.developersstop.checkmate.domain.timeControlLabel
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.MoveSpecial
import com.developersstop.checkmate.engine.Piece
import com.developersstop.checkmate.engine.PieceType
import com.developersstop.checkmate.engine.Position
import com.developersstop.checkmate.engine.RuleEngine
import com.developersstop.checkmate.engine.SanGenerator
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One match's state and rules behaviour — the port of the reference's mutable `game` object plus
 * `executeMove`, `undoMove`, `onSquareClick`, `openPromotionModal` and `endGame`.
 *
 * Three structural differences from the reference, all deliberate:
 *
 * 1. **No shared mutation.** The reference mutated `game` in place and re-rendered, so the UI could
 *    observe half-applied state. Every public method here mutates only the session and returns a
 *    [TapOutcome] describing what happened, so the ViewModel builds a new immutable UI state from
 *    it and Compose can diff on identity.
 * 2. **Positions are recorded as [Position], not boards.** The reference stored a `snapshots`
 *    array of bare boards, which is enough to *draw* a replay but not enough to resume a saved
 *    game's castling rights or en-passant target. Recording full positions makes resume and review
 *    exact.
 * 3. **Terminal checks run after the move, not on a timer.** The reference tested flag fall inside
 *    `setInterval`, so a move could legally land after the flag had already dropped without anyone
 *    noticing. Mate, stalemate, material, 50-move, repetition and flag fall are all evaluated here
 *    in one pass.
 *
 * Undo restores clocks as well as the position (decision D2); review returns to wherever it was
 * entered from (decision D6).
 */
class GameSession(
    val whiteName: String,
    val blackName: String,
    val timeControlMinutes: Int,
    val clock: ChessClock,
    /** Opening position, kept so PGN export can replay from ply one. */
    val startPosition: Position = Position.initial(),
    val autoFlip: Boolean = false,
    var flipped: Boolean = false
) {
    var position: Position = startPosition
        private set

    var phase: MatchPhase = MatchPhase.ACTIVE
        private set

    var result: MatchResult? = null
        private set

    /** Pieces White has taken (i.e. Black's losses), in capture order. */
    var capturedByWhite: MutableList<Int> = mutableListOf()
        private set

    var capturedByBlack: MutableList<Int> = mutableListOf()
        private set

    var lastMove: Move? = null
        private set

    /**
     * Position after each ply, index 0 being the opening position. Read-only `val` with the list
     * itself mutable, matching the reference's `snapshots` array but holding richer state.
     */
    val positions: MutableList<Position> = mutableListOf(startPosition)

    /** SAN record per ply. */
    val moveRecords: MutableList<MoveRecord> = mutableListOf()

    /** Undo entries, most recent last. */
    private val undoStack: MutableList<UndoEntry> = mutableListOf()

    /** Occurrence count per position key, for threefold repetition. */
    private val repetitionCounts: MutableMap<Int, Int> = mutableMapOf()

    var selection: SelectionState = SelectionState()
        private set

    var pendingMove: PendingMove? = null
        private set

    /** A promotion move awaiting the player's choice of piece. */
    var pendingPromotion: Move? = null
        private set

    /** Current replay index into [positions], or null when not reviewing. */
    var reviewIndex: Int? = null
        private set

    var reviewEntry: ReviewEntry = ReviewEntry.GAME_SCREEN
        private set

    init {
        recordRepetition(startPosition)
    }

    // ── Queries the board UI reads ─────────────────────────────────────────────────

    /** Plies played. Equivalent to the reference's `snapshots.length - 1`. */
    val moveCount: Int get() = positions.size - 1

    /** True when moves are accepted. */
    val isPlayable: Boolean get() = phase == MatchPhase.ACTIVE && reviewIndex == null

    val isReviewing: Boolean get() = reviewIndex != null

    val canUndo: Boolean get() = undoStack.isNotEmpty() && phase == MatchPhase.ACTIVE

    /** Side to move. Under review this reports the replayed position's side, not the live turn. */
    val sideToMove: Color
        get() = reviewIndex?.let { positions[it].sideToMove } ?: position.sideToMove

    /** Legal moves for the piece on [square]; empty for empty squares and opponent pieces. */
    fun legalMovesFor(square: Int): List<Move> = RuleEngine.legalMoves(position, square)

    /** Square to paint red because the side to move's king is attacked, or null. */
    fun checkSquare(): Int? {
        if (!isPlayable) return null
        val square = RuleEngine.checkSquare(position, position.sideToMove)
        return if (square == Square_NONE) null else square
    }

    /**
     * Material advantage for [color], mirroring the reference's `renderCapturedPieces`, which
     * compared the value of each side's captures rather than the value still on the board.
     */
    fun materialAdvantage(color: Color): Int {
        val mine = (if (color == Color.WHITE) capturedByWhite else capturedByBlack)
            .sumOf { Piece.typeOf(it).value }
        val theirs = (if (color == Color.WHITE) capturedByBlack else capturedByWhite)
            .sumOf { Piece.typeOf(it).value }
        return mine - theirs
    }

    /** Board to draw: the replayed position under review, otherwise the live position. */
    fun displayedPosition(): Position = reviewIndex?.let { positions[it] } ?: position

    /**
     * Move to paint as the "last move" highlight on the board being drawn.
     *
     * [lastMove] is the move most recently *played*, so under review it would keep highlighting the
     * game's final ply on every earlier position: ply 0 would show the opening position with the
     * last move's two squares lit. The highlight therefore has to follow the displayed index — the
     * move that produced that position, or null at ply 0 where nothing has been played yet. This is
     * the same rule ReviewScreen applies when it replays a stored game from its ply list.
     */
    fun displayedLastMove(): Move? {
        val index = reviewIndex ?: return lastMove
        return moveRecords.getOrNull(index - 1)?.move
    }

    /** Promotion pieces legally available on [square], for the picker. */
    fun promotionChoicesFor(square: Int): List<PieceType> =
        legalMovesFor(square)
            .filter { it.special == MoveSpecial.PROMOTION }
            .map { it.promotion }
            .distinct()

    // ── Selection and move proposals ───────────────────────────────────────────────

    /**
     * Handle a tap on [square], porting `onSquareClick` including its ordering: a tap that matches
     * a legal target is a move attempt first, and only otherwise a selection attempt.
     */
    fun onSquareTapped(square: Int, moveConfirmEnabled: Boolean): TapOutcome {
        if (!isPlayable) return TapOutcome.Ignored
        pendingMove = null

        val targetMove = selection.legalTargets.firstOrNull { it.to == square }
        if (targetMove != null) {
            if (moveConfirmEnabled) {
                pendingMove = PendingMove(targetMove)
                return TapOutcome.AwaitingConfirmation(targetMove)
            }
            return playOrPromptPromotion(targetMove)
        }

        val occupant = position.board[square]
        return if (occupant != Piece.EMPTY && Piece.colorOf(occupant) == position.sideToMove) {
            if (selection.selectedSquare == square) {
                selection = SelectionState()
                TapOutcome.Deselected
            } else {
                val moves = legalMovesFor(square)
                selection = SelectionState(selectedSquare = square, legalTargets = moves)
                TapOutcome.Selected(square, moves)
            }
        } else {
            selection = SelectionState()
            TapOutcome.ClearedSelection
        }
    }

    /** Confirm the move sitting in the confirmation bar. */
    fun confirmPendingMove(): TapOutcome {
        val pending = pendingMove ?: return TapOutcome.Ignored
        pendingMove = null
        return playOrPromptPromotion(pending.move)
    }

    /** Dismiss the confirmation bar without playing. */
    fun cancelPendingMove() {
        pendingMove = null
    }

    /**
     * Route a move attempt: a promotion needs the player's piece choice first, everything else
     * plays immediately. This is the reference's `openPromotionModal` branch.
     *
     * The engine generates four promotion moves (Q/R/B/N) for one destination, so
     * [selection.legalTargets] holds all four and the picker offers exactly those.
     */
    private fun playOrPromptPromotion(move: Move): TapOutcome {
        if (move.special == MoveSpecial.PROMOTION) {
            pendingPromotion = move
            return TapOutcome.AwaitingPromotion(move, promotionChoicesFor(move.from))
        }
        return playMove(move, move.promotion)
    }

    /** Resolve [pendingPromotion] with the chosen piece and play it. */
    fun resolvePromotion(pieceType: PieceType): TapOutcome {
        val move = pendingPromotion ?: return TapOutcome.Ignored
        pendingPromotion = null
        return playMove(move, pieceType)
    }

    /** Discard a pending promotion without playing, e.g. the player tapped elsewhere. */
    fun cancelPromotion() {
        pendingPromotion = null
        selection = SelectionState()
    }

    /**
     * Play [move] with promotion piece [promotion] — the port of `executeMove`.
     *
     * Order is fixed by the rules, not by taste: push the undo point, record the capture, apply the
     * move, record SAN, then classify the resulting position. Classification must come last because
     * mate and stalemate are properties of the position the *opponent* now faces.
     */
    fun playMove(move: Move, promotion: PieceType): TapOutcome {
        if (!isPlayable) return TapOutcome.Ignored

        val before = position
        // SAN must be computed from the position *before* the move, and it needs the move's actual
        // promotion piece to render "e8=Q" rather than "e8=Q" for whichever default was generated.
        val moveToPlay = if (move.special == MoveSpecial.PROMOTION) move.copy(promotion = promotion) else move
        val san = SanGenerator.san(before, moveToPlay)

        undoStack.add(
            UndoEntry(
                position = before,
                capturedByWhite = ArrayList(capturedByWhite),
                capturedByBlack = ArrayList(capturedByBlack),
                lastMove = lastMove,
                clock = clock.snapshot(),
                moveRecordCount = moveRecords.size
            )
        )

        if (moveToPlay.captured != Piece.EMPTY) {
            if (before.sideToMove == Color.WHITE) capturedByWhite.add(moveToPlay.captured)
            else capturedByBlack.add(moveToPlay.captured)
        }

        position = RuleEngine.applyMove(before, moveToPlay)
        lastMove = moveToPlay
        positions.add(position)
        moveRecords.add(
            MoveRecord(
                move = moveToPlay,
                san = san,
                side = before.sideToMove,
                moveNumber = before.fullmoveNumber,
                ply = moveCount
            )
        )
        recordRepetition(position)

        selection = SelectionState()
        pendingMove = null
        pendingPromotion = null

        if (autoFlip) flipped = position.sideToMove == Color.BLACK

        // Start the opponent's clock before classifying so time only runs on a position that is
        // genuinely live; endMatch() pauses it again if the game is over.
        clock.startFor(position.sideToMove)

        return classifyAndAct(RuleEngine.outcome(position, repetitionCounts))
    }

    private fun classifyAndAct(outcome: RuleEngine.GameOutcome): TapOutcome {
        val move = lastMove!!

        val decided: TapOutcome = when (outcome) {
            is RuleEngine.GameOutcome.Checkmate -> {
                val winner = outcome.winner
                endMatch(
                    outcome = if (winner == Color.WHITE) MatchOutcome.WHITE_WON else MatchOutcome.BLACK_WON,
                    reason = EndReason.CHECKMATE,
                    subtitle = "%s wins by checkmate".format(displayName(winner))
                )
                TapOutcome.Mated(winner, move)
            }

            RuleEngine.GameOutcome.Stalemate -> {
                endMatch(MatchOutcome.DRAW, EndReason.STALEMATE, "Game drawn by stalemate")
                TapOutcome.Drew(EndReason.STALEMATE, move)
            }

            RuleEngine.GameOutcome.InsufficientMaterial -> {
                endMatch(
                    MatchOutcome.DRAW,
                    EndReason.INSUFFICIENT_MATERIAL,
                    "Game drawn — insufficient material"
                )
                TapOutcome.Drew(EndReason.INSUFFICIENT_MATERIAL, move)
            }

            RuleEngine.GameOutcome.FiftyMoveRule -> {
                endMatch(MatchOutcome.DRAW, EndReason.FIFTY_MOVE, "Game drawn by the 50-move rule")
                TapOutcome.Drew(EndReason.FIFTY_MOVE, move)
            }

            is RuleEngine.GameOutcome.ThreefoldRepetition -> {
                endMatch(
                    MatchOutcome.DRAW,
                    EndReason.THREEFOLD_REPETITION,
                    "Game drawn by threefold repetition"
                )
                TapOutcome.Drew(EndReason.THREEFOLD_REPETITION, move)
            }

            is RuleEngine.GameOutcome.Ongoing -> {
                val flagged = clock.flaggedSide()
                if (flagged != null) {
                    handleFlagFall(flagged)
                } else if (outcome.inCheck) {
                    TapOutcome.InCheck(move)
                } else if (move.special == MoveSpecial.PROMOTION) {
                    TapOutcome.Promoted(move, captured = move.captured != Piece.EMPTY)
                } else {
                    TapOutcome.Played(move, captured = move.captured != Piece.EMPTY)
                }
            }
        }
        return decided
    }

    /**
     * FIDE flag-fall rule (decision D3): a draw when the side still on the clock has no mating
     * force, otherwise a win for them. Without this, a dead K-vs-K endgame ends in an arbitrary win
     * for whoever hesitated less, which is what the reference did.
     */
    private fun handleFlagFall(flagged: Color): TapOutcome {
        val survivor = flagged.opposite
        val reason = EndReason.TIMEOUT
        return if (hasMatingForce(position, survivor)) {
            endMatch(
                outcome = if (survivor == Color.WHITE) MatchOutcome.WHITE_WON else MatchOutcome.BLACK_WON,
                reason = reason,
                subtitle = "%s wins on time".format(displayName(survivor))
            )
            TapOutcome.TimedOut(survivor)
        } else {
            endMatch(
                MatchOutcome.DRAW,
                reason,
                "Draw — neither side can mate before the flag"
            )
            TapOutcome.Drew(reason, lastMove)
        }
    }

    /**
     * Can [color] still deliver mate? A bare king and a lone bishop cannot; a knight, rook, queen
     * or pawn can (with the loser's cooperation), so those keep the win alive.
     */
    private fun hasMatingForce(pos: Position, color: Color): Boolean {
        for (i in 0 until 64) {
            val piece = pos.board[i]
            if (piece == Piece.EMPTY || Piece.colorOf(piece) != color) continue
            when (Piece.typeOf(piece)) {
                PieceType.KING, PieceType.BISHOP -> Unit
                else -> return true
            }
        }
        return false
    }

    // ── Undo ───────────────────────────────────────────────────────────────────────

    /**
     * Take back the last move.
     *
     * Restores both clocks as well as the board, and decrements the repetition counter — otherwise
     * a player who undoes and replays the same move a few times would trip a false threefold
     * repetition.
     */
    fun undoLastMove(): UndoOutcome {
        if (!canUndo) return UndoOutcome.NotAvailable
        val previous = undoStack.removeAt(undoStack.size - 1)

        position = previous.position
        capturedByWhite = previous.capturedByWhite
        capturedByBlack = previous.capturedByBlack
        lastMove = previous.lastMove
        clock.restore(previous.clock)

        positions.removeAt(positions.size - 1)
        while (moveRecords.size > previous.moveRecordCount) {
            moveRecords.removeAt(moveRecords.size - 1)
        }
        releaseRepetition(position)

        selection = SelectionState()
        pendingMove = null
        pendingPromotion = null

        if (autoFlip) flipped = position.sideToMove == Color.BLACK

        return UndoOutcome.Restored(position.sideToMove, moveCount)
    }

    // ── Match control ──────────────────────────────────────────────────────────────

    /** Draw by agreement; the caller confirms with both players first, as `offerDraw` did. */
    fun agreeToDraw(): MatchResult =
        endMatch(MatchOutcome.DRAW, EndReason.AGREEMENT, "Game drawn by mutual agreement")

    /** The side to move resigns; the opponent wins. */
    fun resign(): MatchResult {
        val winner = position.sideToMove.opposite
        return endMatch(
            outcome = if (winner == Color.WHITE) MatchOutcome.WHITE_WON else MatchOutcome.BLACK_WON,
            reason = EndReason.RESIGNATION,
            subtitle = "%s wins by resignation".format(displayName(winner))
        )
    }

    /** Bank both clocks. Call when leaving the board or opening a modal. */
    fun pauseForLeave() {
        clock.pause()
    }

    /** Resume counting for the side to move when the player returns. */
    fun resumeClock() {
        if (phase == MatchPhase.ACTIVE && reviewIndex == null) {
            clock.startFor(position.sideToMove)
        }
    }

    /**
     * Settle a clock that reached zero, whether the flag fell during play, while the app was away,
     * or while the player was thinking at the board.
     *
     * Two callers, one rule:
     *
     * - **Resume.** [com.developersstop.checkmate.domain.ChessClock.loadSaved] charges the away-gap
     *   to whichever side was running, so a flag can fall between sessions rather than during a
     *   move.
     * - **Live polling.** [classifyAndAct] only tests the clock *after* a move, so a clock that hits
     *   zero while nobody is moving is invisible until the flagged player happens to play. The
     *   ViewModel polls and calls this from each tick — see
     *   [com.developersstop.checkmate.ui.game.GameViewModel.settleFlagFall].
     *
     * Returns null when both clocks still have time, which is the common case and lets the caller
     * resume or repaint the match untouched.
     *
     * Must be used instead of [resign] for a flagged clock: [resign] writes a `Resignation` row and
     * always hands the game to the opponent, while a flag fall is a `Timeout` whose result depends on
     * whether the side still on the clock has mating force (decision D3). Idempotent by the phase
     * guard — once the match is FINISHED this returns null, so repeated polls cannot record the same
     * result twice.
     */
    fun resolveFlagFall(): MatchResult? {
        if (phase != MatchPhase.ACTIVE) return null
        val flagged = clock.flaggedSide() ?: return null
        handleFlagFall(flagged)
        return result
    }

    /** Toggle board orientation, as `flipBoard` did. */
    fun flipBoard() {
        flipped = !flipped
    }

    private fun endMatch(outcome: MatchOutcome, reason: EndReason, subtitle: String): MatchResult {
        clock.pause()
        phase = MatchPhase.FINISHED
        selection = SelectionState()
        pendingMove = null
        pendingPromotion = null

        val decided = MatchResult(
            outcome = outcome,
            reason = reason,
            subtitle = subtitle,
            moveCount = moveCount,
            timeRemainingText = timeRemainingForDisplay(outcome),
            pgnResult = when (outcome) {
                MatchOutcome.WHITE_WON -> "1-0"
                MatchOutcome.BLACK_WON -> "0-1"
                MatchOutcome.DRAW -> "1/2-1/2"
            }
        )
        result = decided
        return decided
    }

    /**
     * Remaining time to print in the modal.
     *
     * For a draw the lower clock is reported. The reference picked one side arbitrarily; taking the
     * smaller one at least tells the player whose flag was nearest.
     */
    private fun timeRemainingForDisplay(outcome: MatchOutcome): String {
        if (clock.isUnlimited) return "Unlimited"
        val white = clock.remainingMillis(Color.WHITE)
        val black = clock.remainingMillis(Color.BLACK)
        val color = when (outcome) {
            MatchOutcome.WHITE_WON -> Color.WHITE
            MatchOutcome.BLACK_WON -> Color.BLACK
            MatchOutcome.DRAW -> if (white <= black) Color.WHITE else Color.BLACK
        }
        return formatClock(clock.remainingMillis(color))
    }

    // ── Review mode ────────────────────────────────────────────────────────────────

    /** Enter replay at the last ply, as `startReviewFromModal` did. */
    fun enterReview(entry: ReviewEntry) {
        reviewEntry = entry
        reviewIndex = positions.size - 1
        clock.pause()
        selection = SelectionState()
        pendingMove = null
        pendingPromotion = null
    }

    /** Enter replay at ply zero, as `openHistoryReview` did for a stored game. */
    fun enterReviewFromStart(entry: ReviewEntry) {
        reviewEntry = entry
        reviewIndex = 0
        clock.pause()
        selection = SelectionState()
    }

    /** Step through stored positions, clamped at both ends as `stepReview` was. */
    fun stepReview(delta: Int): Int? {
        val current = reviewIndex ?: return null
        val next = (current + delta).coerceIn(0, positions.size - 1)
        reviewIndex = next
        return next
    }

    /** Jump to a ply, used by tapping a row in the move list. */
    fun seekReview(index: Int): Int? {
        if (reviewIndex == null) return null
        val clamped = index.coerceIn(0, positions.size - 1)
        reviewIndex = clamped
        return clamped
    }

    /** Highest valid review index. */
    val reviewTotal: Int get() = positions.size - 1

    /**
     * Leave replay, returning the [ReviewEntry] it began from so the caller can navigate back
     * there instead of always to History — decision D6's fix for the reference's
     * `exitReview() { navigate('history') }`.
     */
    fun exitReview(): ReviewEntry {
        reviewIndex = null
        selection = SelectionState()
        resumeClock()
        return reviewEntry
    }

    /** Load stored positions into a session for replay of a finished game. */
    fun loadReplayPositions(loaded: List<Position>, records: List<MoveRecord>) {
        if (loaded.isEmpty()) return
        positions.clear()
        positions.addAll(loaded)
        moveRecords.clear()
        moveRecords.addAll(records)
        position = loaded.last()
    }

    // ── Export ─────────────────────────────────────────────────────────────────────

    /** PGN movetext with standard headers, for sharing a finished game. */
    fun pgnText(): String {
        val decided = result
        val moves = moveRecords.map { it.move }
        if (decided == null) return SanGenerator.pgn(startPosition, moves)
        return SanGenerator.pgnWithHeaders(
            start = startPosition,
            moves = moves,
            whiteName = whiteName,
            blackName = blackName,
            result = decided.pgnResult,
            utcDate = pgnDate(),
            timeControl = pgnTimeControl(),
            termination = decided.reason.label
        )
    }

    private fun pgnTimeControl(): String =
        if (timeControlMinutes == 0) "?" else "${timeControlMinutes * 60}"

    /**
     * PGN's `[Date "yyyy.MM.dd"]`.
     *
     * `java.time` needs API 26 and this app's minSdk is 24, so [SimpleDateFormat] is used. It is
     * not thread-safe, which is fine: this is called once per export from the caller's thread.
     */
    private fun pgnDate(): String =
        SimpleDateFormat("yyyy.MM.dd", Locale.US).format(Date())

    /** SAN grouped into `1. e4 e5` rows for the move-list panel. */
    fun moveListRows(): List<MoveListRow> {
        if (moveRecords.isEmpty()) return emptyList()
        val rows = ArrayList<MoveListRow>(moveRecords.size / 2 + 1)
        var index = 0
        while (index < moveRecords.size) {
            val first = moveRecords[index]
            val second = moveRecords.getOrNull(index + 1)
            if (first.side == Color.WHITE) {
                rows.add(
                    MoveListRow(
                        moveNumber = first.moveNumber,
                        whiteSan = first.san,
                        blackSan = second?.takeIf { it.side == Color.BLACK }?.san,
                        whitePly = first.ply,
                        blackPly = second?.takeIf { it.side == Color.BLACK }?.ply
                    )
                )
                // Consume Black's reply only when it exists and is actually the paired ply.
                index += if (second != null && second.side == Color.BLACK) 2 else 1
            } else {
                // A position where Black moved first produces an unpaired black record.
                rows.add(
                    MoveListRow(
                        moveNumber = first.moveNumber,
                        whiteSan = null,
                        blackSan = first.san,
                        whitePly = null,
                        blackPly = first.ply
                    )
                )
                index += 1
            }
        }
        return rows
    }

    // ── Internals ──────────────────────────────────────────────────────────────────

    private fun displayName(color: Color): String =
        if (color == Color.WHITE) "$whiteName (White)" else "$blackName (Black)"

    private fun recordRepetition(pos: Position) {
        val key = pos.repetitionKey()
        repetitionCounts[key] = (repetitionCounts[key] ?: 0) + 1
    }

    private fun releaseRepetition(pos: Position) {
        val key = pos.repetitionKey()
        val next = (repetitionCounts[key] ?: 0) - 1
        if (next <= 0) repetitionCounts.remove(key) else repetitionCounts[key] = next
    }

    /** Repetition table, exposed so a saved game can restore it. */
    fun repetitionSnapshot(): Map<Int, Int> = HashMap(repetitionCounts)

    /** Restore a repetition table from a saved game. */
    fun restoreRepetition(counts: Map<Int, Int>) {
        repetitionCounts.clear()
        repetitionCounts.putAll(counts)
    }

    /** Time control label for history rows and the resume card. */
    fun timeControlLabelText(): String = timeControlLabel(timeControlMinutes)

    private companion object {
        /** [com.developersstop.checkmate.engine.Square.NONE] */
        const val Square_NONE = -1
    }
}
