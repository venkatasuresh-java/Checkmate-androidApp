package com.developersstop.checkmate.ui.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.developersstop.checkmate.AppContainer
import com.developersstop.checkmate.data.prefs.ActiveGameSnapshot
import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.domain.ChessClock
import com.developersstop.checkmate.domain.feedback.GameSound
import com.developersstop.checkmate.domain.session.MatchPhase
import com.developersstop.checkmate.domain.session.MatchResult
import com.developersstop.checkmate.domain.session.MoveListRow
import com.developersstop.checkmate.domain.session.ReviewEntry
import com.developersstop.checkmate.domain.session.TapOutcome
import com.developersstop.checkmate.domain.session.UndoOutcome
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.PieceType
import com.developersstop.checkmate.engine.Position
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Drives the active-match screen.
 *
 * Owns one [com.developersstop.checkmate.domain.session.GameSession] and republishes it as an
 * immutable [GameUiState] after every interaction. The session mutates internally; the UI state
 * never does, which is what lets Compose diff on identity instead of rebuilding the board tree.
 *
 * Three responsibilities the reference handled with global variables and `setInterval`:
 *
 * 1. **Clock display.** A coroutine re-reads [ChessClock.remainingMillis] on a short interval while
 *    a match is live, purely to repaint the two clock boxes. Time accounting itself is done by the
 *    clock from elapsed time, so a missed tick cannot lose or invent seconds.
 * 2. **Feedback.** Sound and haptics are triggered from the [TapOutcome] the session returns, so a
 *    capture sound follows an actual capture rather than a separate guess.
 * 3. **Autosave.** Every committed move and every pause writes the saved-game record, so leaving
 *    the app mid-match is safe without a "Save" affordance.
 */
class GameViewModel(private val container: AppContainer) : ViewModel() {

    /**
     * Build the match ViewModel with the app's [AppContainer].
     *
     * Declared here because the instance must be created once at Activity scope: Home adopts the
     * session through [startMatch] and the Game destination plays it, so a per-destination ViewModel
     * would hand Game a brand-new instance whose session is null (an empty board).
     */
    class Factory(private val container: AppContainer) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            GameViewModel(container) as T
    }

    private var session: com.developersstop.checkmate.domain.session.GameSession? = null

    /**
     * When the current session was adopted, in [android.os.SystemClock.elapsedRealtime] — the same
     * timebase [com.developersstop.checkmate.domain.ChessClock] counts in.
     *
     * Recorded at adoption rather than derived from the clock's own state so an Unlimited match,
     * which never starts a clock at all, still has a real elapsed time to report.
     */
    private var sessionStartedElapsedMillis: Long = 0L

    private val _state = MutableStateFlow<GameUiState?>(null)
    val state: StateFlow<GameUiState?> = _state.asStateFlow()

    private var clockTicker: Job? = null

    /** Dialog requests the screen renders; the screen calls back to dismiss them. */
    private val _dialog = MutableStateFlow<GameDialog>(GameDialog.None)
    val dialog: StateFlow<GameDialog> = _dialog.asStateFlow()

    /**
     * One-shot messages the screen shows as snackbars.
     *
     * A [SharedFlow] rather than a `StateFlow<String?>` deliberately: a state flow has to be reset
     * to null to avoid replaying the message, and that reset changes the collection key, which
     * cancels the [kotlinx.coroutines.launch] that is still displaying the snackbar — the message
     * would flash for one frame. Events here are consumed once and never re-read.
     */
    private val _notices = MutableSharedFlow<MatchNotice>(extraBufferCapacity = 1)
    val notices: SharedFlow<MatchNotice> = _notices.asSharedFlow()

    /** Whether the SAN move-list strip is shown under the board. Hidden by default. */
    private val _showMoveList = MutableStateFlow(false)
    val showMoveList: StateFlow<Boolean> = _showMoveList.asStateFlow()

    /**
     * True once the result modal has been raised for the current match, so [publish] does not
     * re-raise it after the player dismisses it to look at the board.
     */
    private var gameOverRaised = false

    // ── Starting and resuming ──────────────────────────────────────────────────────

    /** Begin a fresh match from the home screen's inputs. */
    fun startMatch(whiteName: String, blackName: String, minutes: Int, settings: AppSettings) {
        val clock = ChessClock.forMinutes(minutes)
        val newSession = com.developersstop.checkmate.domain.session.GameSession(
            whiteName = whiteName,
            blackName = blackName,
            timeControlMinutes = minutes,
            clock = clock,
            autoFlip = settings.autoFlip
        )
        adopt(newSession, startClock = true)
    }

    /**
     * Begin a fresh match with the current match's players and time control, staying on the board.
     *
     * "New Game" from the result modal previously popped back to Home, which forced the player to
     * re-enter names they had just used. [startMatch] already builds a session with untouched
     * clocks, an empty move list and the opening position, and [adopt] resets [gameOverRaised] and
     * closes the modal — so a restart is one call, not a round trip through Home.
     *
     * The names and time control are read from the outgoing session rather than from settings: the
     * session is what the player actually played, and settings only carry the values Home persisted
     * when it started this match.
     */
    fun restartMatch() {
        val previous = session
        val settings = container.currentSettings
        val whiteName = previous?.whiteName ?: settings.whiteName
        val blackName = previous?.blackName ?: settings.blackName
        val minutes = previous?.timeControlMinutes ?: settings.defaultMinutes

        startMatch(whiteName = whiteName, blackName = blackName, minutes = minutes, settings = settings)
        // No autosave here, matching [startMatch]: the decided match already cleared the saved-game
        // record through [finishMatch], and the first write for the new match lands with its first
        // committed move. Writing an empty position list now would only race against that clear.
    }

    /**
     * Restore the saved match. False when there is nothing to resume.
     *
     * Both failure modes raise a notice rather than returning silently: the caller has already
     * navigated to the match screen, so without a message the player is left staring at a board
     * that never appears. [MatchNotice.NoSavedGame] and [MatchNotice.SavedGameIncompatible] say
     * which of the two happened — an empty store, or a record that could not be decoded.
     */
    suspend fun resumeSavedMatch(): Boolean {
        val snapshot = container.activeGameStore.load()
        if (snapshot == null) {
            _notices.tryEmit(MatchNotice.NoSavedGame)
            return false
        }
        val restored = sessionFromSnapshot(snapshot)
        if (restored == null) {
            _notices.tryEmit(MatchNotice.SavedGameIncompatible)
            return false
        }

        // [ChessClock.loadSaved] charges the away-gap to the side that was running, so the flag may
        // already have dropped. Settle it before the first publish so the board is not handed to the
        // player as if it were still playable, and record the result afterwards: a match decided in
        // the background has to reach history exactly like one decided on screen, otherwise it would
        // disappear from the history screen entirely.
        val decidedByTime = restored.resolveFlagFall()
        adopt(restored, startClock = true)
        if (decidedByTime != null) finishMatch(decidedByTime)
        return true
    }

    /**
     * Resume only when this ViewModel has no session yet.
     *
     * Distinguishes "arrived here from Start Match" (a session already adopted — do nothing, or a
     * just-started game would be replaced by its own autosave) from "arrived via the resume card"
     * (no session — load the saved record).
     */
    fun resumeIfNoSession() {
        if (session != null) return
        viewModelScope.launch { resumeSavedMatch() }
    }

    /**
     * Rebuild a session from a saved record.
     *
     * Clocks are loaded through [ChessClock.loadSaved], which charges the elapsed gap since saving
     * to whichever side was running. A player therefore cannot quit the app to freeze their clock.
     */
    private fun sessionFromSnapshot(snapshot: ActiveGameSnapshot):
        com.developersstop.checkmate.domain.session.GameSession? {
        if (snapshot.positions.isEmpty()) return null

        val clock = ChessClock.forMinutes(snapshot.timeControlMinutes)
        clock.loadSaved(snapshot.clock, snapshot.savedAtElapsedRealtime)

        val built = com.developersstop.checkmate.domain.session.GameSession(
            whiteName = snapshot.whiteName,
            blackName = snapshot.blackName,
            timeControlMinutes = snapshot.timeControlMinutes,
            clock = clock,
            startPosition = snapshot.positions.first(),
            autoFlip = snapshot.autoFlip,
            flipped = snapshot.flipped
        )
        built.loadReplayPositions(
            loaded = snapshot.positions,
            records = snapshot.sans.mapIndexed { index, san ->
                val move = snapshot.moves.getOrNull(index) ?: return@mapIndexed null
                com.developersstop.checkmate.domain.session.MoveRecord(
                    move = move,
                    san = san,
                    side = snapshot.positions[index].sideToMove,
                    moveNumber = snapshot.positions[index].fullmoveNumber,
                    ply = index
                )
            }.filterNotNull()
        )
        built.restoreRepetition(snapshot.repetition)

        // A flag that fell while the app was closed is settled by the caller, not here, because the
        // caller also has to record the decided match in history — see [resumeSavedMatch].
        return built
    }

    private fun adopt(
        newSession: com.developersstop.checkmate.domain.session.GameSession,
        startClock: Boolean
    ) {
        session = newSession
        sessionStartedElapsedMillis = android.os.SystemClock.elapsedRealtime()
        _dialog.value = GameDialog.None
        gameOverRaised = false
        publish()
        if (startClock) {
            if (newSession.isPlayable) newSession.resumeClock()
            startClockTicker()
        }
    }

    // ── Board interaction ──────────────────────────────────────────────────────────

    fun onSquareTapped(square: Int) {
        val current = session ?: return
        val settings = container.currentSettings
        val outcome = current.onSquareTapped(square, moveConfirmEnabled = settings.moveConfirm)
        apply(outcome, committed = false)
    }

    fun confirmPendingMove() {
        val current = session ?: return
        apply(current.confirmPendingMove(), committed = true)
    }

    fun cancelPendingMove() {
        session?.cancelPendingMove()
        publish()
    }

    fun pickPromotion(pieceType: PieceType) {
        val current = session ?: return
        _dialog.value = GameDialog.None
        apply(current.resolvePromotion(pieceType), committed = true)
    }

    fun cancelPromotion() {
        session?.cancelPromotion()
        publish()
    }

    fun undo() {
        val current = session ?: return
        val outcome = current.undoLastMove()
        if (outcome is UndoOutcome.Restored) {
            container.soundEngine.play(GameSound.MOVE)
            container.hapticsEngine.move()
            publish()
            autosave()
        }
    }

    fun flipBoard() {
        session?.flipBoard()
        publish()
    }

    /** Opens the confirmation dialog; the real draw is recorded by [agreeToDraw]. */
    fun requestDraw() {
        if (session?.isPlayable != true) return
        _dialog.value = GameDialog.ConfirmDraw
    }

    fun agreeToDraw() {
        val current = session ?: return
        _dialog.value = GameDialog.None
        val result = current.agreeToDraw()
        container.soundEngine.play(GameSound.GAME_OVER)
        container.hapticsEngine.gameEnd()
        finishMatch(result)
    }

    fun requestResign() {
        val current = session ?: return
        if (!current.isPlayable) return
        _dialog.value = GameDialog.ConfirmResign(loserSide = current.position.sideToMove)
    }

    fun confirmResign() {
        val current = session ?: return
        _dialog.value = GameDialog.None
        val result = current.resign()
        container.soundEngine.play(GameSound.GAME_OVER)
        container.hapticsEngine.gameEnd()
        finishMatch(result)
    }

    fun dismissDialog() {
        _dialog.value = GameDialog.None
    }

    /**
     * Toggle sound from the match screen's mute button, mirroring the reference's `toggleMute`,
     * which flipped the same setting the options screen edited and updated the 🔊 glyph.
     */
    fun toggleSound() {
        viewModelScope.launch {
            container.settingsStore.update { it.copy(sound = !it.sound) }
        }
    }

    /** Show or hide the SAN move-list strip under the board. */
    fun toggleMoveList() {
        _showMoveList.value = !_showMoveList.value
    }

    // ── Review ─────────────────────────────────────────────────────────────────────

    fun enterReview(entry: ReviewEntry) {
        val current = session ?: return
        current.enterReview(entry)
        // Close whichever modal raised review. The screens draw dialogs as a full-screen scrim, so
        // leaving [GameDialog.GameOver] in place covered the review bar and its controls: the Review
        // button looked dead. [publish] cannot re-raise the modal because [gameOverRaised] is
        // already set for this match, and [showResultModal] brings it back when review exits (D6).
        _dialog.value = GameDialog.None
        publish()
    }

    fun stepReview(delta: Int) {
        session?.stepReview(delta)
        publish()
    }

    fun seekReview(index: Int) {
        session?.seekReview(index)
        publish()
    }

    /**
     * Leave replay and report where review had been entered from, so the caller navigates back to
     * the right screen (decision D6). Null when there is nothing to leave.
     */
    fun exitReview(): ReviewEntry? {
        val current = session ?: return null
        if (!current.isReviewing) return null
        val entry = current.exitReview()
        publish()
        return entry
    }

    // ── Export and exit ────────────────────────────────────────────────────────────

    /**
     * The match's PGN, for the screen to copy to the clipboard and hand to a share sheet.
     *
     * Read on demand rather than stored in [GameUiState]: the clock ticker republishes state four
     * times a second, and building movetext on every tick would be wasted work.
     */
    fun pgnText(): String = session?.pgnText() ?: ""

    /**
     * Raises the "copied" snackbar. The screen performs the clipboard write and the share chooser;
     * the ViewModel only announces that it happened.
     *
     * Emitted rather than stored, so a repeat tap on Share PGN always raises a fresh snackbar even
     * when the previous one is still on screen.
     */
    fun notifyPgnCopied() {
        _notices.tryEmit(MatchNotice.PgnCopied)
    }

    /**
     * Pause and persist before leaving the board.
     *
     * A decided match is already written to history and its saved-game record was cleared by
     * [finishMatch], so there is nothing left to bank: the session is dropped instead, otherwise
     * the Activity-scoped ViewModel would keep handing the finished game back to whoever next opens
     * the match screen.
     */
    fun pauseAndSave() {
        val current = session ?: return
        if (current.phase != MatchPhase.ACTIVE) {
            clearSession()
            return
        }
        current.pauseForLeave()
        autosave()
        stopClockTicker()
        publish()
    }

    /** Forget the match entirely (a finished game, or a discarded one). */
    fun clearSession() {
        stopClockTicker()
        session = null
        _dialog.value = GameDialog.None
        gameOverRaised = false
        _state.value = null
    }

    /**
     * Re-raise the result modal, e.g. when replay entered from it is exited (decision D6: review
     * returns to where it began).
     */
    fun showResultModal() {
        val result = session?.result ?: return
        _dialog.value = GameDialog.GameOver(result)
    }

    /**
     * Bank both clocks and persist when the player leaves the match screen.
     *
     * The ViewModel is Activity scoped (Home starts the match, Game plays it), so it keeps running
     * when the destination changes to Settings or History. Without this the clocks would keep
     * burning on a board nobody is looking at.
     */
    fun onPauseBoard() {
        pauseAndSave()
    }

    /** Resume the clock when the player comes back to the board. */
    fun onResumeBoard() {
        val current = session ?: return
        current.resumeClock()
        // Settle on the way back in rather than waiting a tick: loadSaved has just charged the
        // away-gap to whichever side was running, so the flag may already have dropped, and without
        // this the board is published as playable until the flagged player moves.
        settleFlagFall(current)
        startClockTicker()
        publish()
    }

    override fun onCleared() {
        // onCleared is not guaranteed to run on process death, which is exactly why autosave is
        // written after every move rather than only here.
        session?.pauseForLeave()
        stopClockTicker()
    }

    // ── Internals ──────────────────────────────────────────────────────────────────

    /**
     * Turn a [TapOutcome] into feedback, dialogs, a published state and (when a move was actually
     * committed) an autosave.
     *
     * @param committed true only for outcomes that changed the position. Selection and confirmation
     *   pending states are transient and do not need a write.
     */
    private fun apply(outcome: TapOutcome, committed: Boolean) {
        when (outcome) {
            is TapOutcome.Selected -> container.hapticsEngine.move()
            is TapOutcome.Played -> {
                container.soundEngine.play(if (outcome.captured) GameSound.CAPTURE else GameSound.MOVE)
                if (outcome.captured) container.hapticsEngine.capture() else container.hapticsEngine.move()
            }

            is TapOutcome.Promoted -> {
                container.soundEngine.play(if (outcome.captured) GameSound.CAPTURE else GameSound.MOVE)
                container.hapticsEngine.capture()
            }

            is TapOutcome.InCheck -> {
                container.soundEngine.play(GameSound.CHECK)
                container.hapticsEngine.capture()
            }

            is TapOutcome.Mated -> {
                container.soundEngine.play(GameSound.GAME_OVER)
                container.hapticsEngine.gameEnd()
                session?.result?.let { finishMatch(it) }
            }

            is TapOutcome.Drew -> {
                container.soundEngine.play(GameSound.GAME_OVER)
                container.hapticsEngine.gameEnd()
                session?.result?.let { finishMatch(it) }
            }

            is TapOutcome.TimedOut -> {
                container.soundEngine.play(GameSound.GAME_OVER)
                container.hapticsEngine.gameEnd()
                session?.result?.let { finishMatch(it) }
            }

            is TapOutcome.AwaitingPromotion -> {
                _dialog.value = GameDialog.Promotion(
                    side = session?.position?.sideToMove ?: Color.WHITE,
                    choices = outcome.choices,
                    pending = outcome.move
                )
            }

            TapOutcome.Ignored, TapOutcome.Deselected, TapOutcome.ClearedSelection,
            is TapOutcome.AwaitingConfirmation -> Unit
        }

        publish()

        // Only outcomes that actually changed the position are worth a write. Selection and
        // confirmation-pending states are transient views of a position that has not moved.
        if (committed) autosave()
    }

    /** Record a finished match in history and drop the saved-game record. */
    private fun finishMatch(result: MatchResult) {
        val current = session ?: return
        stopClockTicker()

        viewModelScope.launch {
            container.activeGameStore.clear()
            container.historyRepository.recordFinishedGame(
                whiteName = current.whiteName,
                blackName = current.blackName,
                result = result,
                timeControlMinutes = current.timeControlMinutes,
                positions = current.positions.toList(),
                moves = current.moveRecords.map { it.move },
                sans = current.moveRecords.map { it.san },
                playedAtEpochMillis = System.currentTimeMillis()
            )
            // Gameplay-side baseline next to the UI numbers (debug-only; PerfTelemetry returns
            // immediately in release). Reads the session's plies from the session itself, because
            // result.moveCount is the count at the moment the result was formed and can lag a
            // flag-fall that was detected on a tick rather than on a move.
            container.perfTelemetry.trackMatchPlayed(
                startedElapsedMillis = sessionStartedElapsedMillis,
                moves = current.moveCount,
                outcomeLabel = result.outcome.label,
                reasonLabel = result.reason.label
            )
        }
        publish()
    }

    private fun autosave() {
        val current = session ?: return
        if (current.phase != MatchPhase.ACTIVE) return

        val positions = current.positions.toList()
        val moves = current.moveRecords.map { it.move }
        val sans = current.moveRecords.map { it.san }

        val snapshot = ActiveGameSnapshot(
            whiteName = current.whiteName,
            blackName = current.blackName,
            timeControlMinutes = current.timeControlMinutes,
            positions = positions,
            moves = moves,
            sans = sans,
            clock = current.clock.snapshot(),
            savedAtElapsedRealtime = android.os.SystemClock.elapsedRealtime(),
            autoFlip = current.autoFlip,
            flipped = current.flipped,
            capturedByWhite = current.capturedByWhite.toList(),
            capturedByBlack = current.capturedByBlack.toList(),
            lastMove = current.lastMove,
            repetition = current.repetitionSnapshot()
        )

        viewModelScope.launch { container.activeGameStore.save(snapshot) }
    }

    /**
     * Repaint the clocks while a match runs, and settle a flag that drops while one of them is
     * running.
     *
     * No time accounting happens here — [com.developersstop.checkmate.domain.ChessClock] derives
     * remaining time from elapsed time, so a missed tick cannot lose or invent seconds. What the
     * poll *does* own is noticing the zero. [com.developersstop.checkmate.domain.session.GameSession]
     * only tests the clock after a move, so before this the board stayed playable past 00:00 and a
     * flagged player could keep making moves until one of them happened to be classified.
     */
    private fun startClockTicker() {
        clockTicker?.cancel()
        clockTicker = viewModelScope.launch {
            while (true) {
                val current = session ?: break
                if (!current.isPlayable || current.clock.isUnlimited) {
                    // Unlimited play still needs one repaint after a move, but no polling.
                    publish()
                    break
                }
                if (settleFlagFall(current) != null) break
                publish()
                delay(CLOCK_REFRESH_MILLIS)
            }
        }
    }

    /**
     * Settle a flag that has fallen on the live session, returning the decided match, or null when
     * both clocks still have time.
     *
     * The null case is every ordinary repaint, so this stays a single query there. A non-null case
     * can only happen once per match: [com.developersstop.checkmate.domain.session.GameSession.resolveFlagFall]
     * moves the session to FINISHED as it decides, and returns null afterwards, so polling the same
     * flag a second later cannot record a second history row.
     *
     * Feedback mirrors the flag fall that arrives through [apply] on a move, so a timeout that lands
     * while the player is thinking sounds and feels the same as one that lands on a move.
     */
    private fun settleFlagFall(
        current: com.developersstop.checkmate.domain.session.GameSession
    ): MatchResult? {
        val result = current.resolveFlagFall() ?: return null
        container.soundEngine.play(GameSound.GAME_OVER)
        container.hapticsEngine.gameEnd()
        finishMatch(result)
        return result
    }

    private fun stopClockTicker() {
        clockTicker?.cancel()
        clockTicker = null
    }

    private fun publish() {
        val current = session ?: run {
            _state.value = null
            return
        }
        val settings = container.currentSettings
        val position = current.displayedPosition()

        _state.value = GameUiState(
            phase = current.phase,
            position = position,
            livePosition = current.position,
            sideToMove = current.sideToMove,
            flipped = current.flipped,
            selectedSquare = current.selection.selectedSquare,
            legalTargets = current.selection.legalTargets,
            // The highlight must follow the *displayed* ply, not the move most recently played,
            // otherwise reviewing back to the opening position would still paint the final move's
            // two squares as "last move". See GameSession.displayedLastMove.
            lastMove = current.displayedLastMove(),
            checkSquare = current.checkSquare(),
            pendingTargetSquare = current.pendingMove?.move?.to,
            showLegalMoves = settings.showLegalMoves,
            whiteCaptured = current.capturedByWhite.toList(),
            blackCaptured = current.capturedByBlack.toList(),
            whiteAdvantage = current.materialAdvantage(Color.WHITE),
            blackAdvantage = current.materialAdvantage(Color.BLACK),
            whiteClockText = com.developersstop.checkmate.domain.formatClock(
                current.clock.remainingMillis(Color.WHITE)
            ),
            blackClockText = com.developersstop.checkmate.domain.formatClock(
                current.clock.remainingMillis(Color.BLACK)
            ),
            clockActive = if (current.isPlayable) current.clock.activeSide else null,
            unlimitedClock = current.clock.isUnlimited,
            timeControlText = current.timeControlLabelText(),
            soundOn = settings.sound,
            showMoveList = _showMoveList.value,
            pendingMoveLabel = current.pendingMove?.let { pending ->
                "Move ${com.developersstop.checkmate.engine.Square.algebraic(pending.move.from)} → " +
                    com.developersstop.checkmate.engine.Square.algebraic(pending.move.to) + "?"
            },
            whiteName = current.whiteName,
            blackName = current.blackName,
            canUndo = current.canUndo,
            moveCount = current.moveCount,
            moveRows = current.moveListRows(),
            reviewIndex = current.reviewIndex,
            reviewTotal = current.reviewTotal,
            result = current.result
        )

        // Raise the result modal once, on the first publish after the match is decided. The
        // gameOverRaised guard keeps it from re-appearing after the player dismisses it or steps
        // into review; adopt() resets the flag when a new match begins.
        val decided = current.result
        if (decided != null && !gameOverRaised) {
            gameOverRaised = true
            _dialog.value = GameDialog.GameOver(decided)
        }
    }

    private companion object {
        /**
         * Clock repaint interval. 250 ms is well under the threshold at which a per-second display
         * looks late, and cheap enough to run continuously without measurable cost.
         */
        const val CLOCK_REFRESH_MILLIS = 250L
    }
}

/**
 * Immutable snapshot of the match screen.
 *
 * [position] is what the board draws (the replayed position under review, otherwise the live one);
 * [livePosition] is kept separate because the promotion dialog needs the *live* side to move, and
 * during review those differ.
 */
data class GameUiState(
    val phase: MatchPhase,
    val position: Position,
    val livePosition: Position,
    val sideToMove: Color,
    val flipped: Boolean,
    val selectedSquare: Int?,
    val legalTargets: List<Move>,
    val lastMove: Move?,
    val checkSquare: Int?,
    val pendingTargetSquare: Int?,
    val showLegalMoves: Boolean,
    val whiteCaptured: List<Int>,
    val blackCaptured: List<Int>,
    val whiteAdvantage: Int,
    val blackAdvantage: Int,
    val whiteClockText: String,
    val blackClockText: String,
    val clockActive: Color?,
    val unlimitedClock: Boolean,
    val timeControlText: String,
    /** Whether the mute button should show 🔊 or 🔇; the reference's `toggleMute` synced this. */
    val soundOn: Boolean,
    /** Whether the SAN strip under the board is visible. */
    val showMoveList: Boolean,
    /** Confirmation bar text, e.g. "Move e2 → e4?", or null when no move is pending. */
    val pendingMoveLabel: String?,
    val whiteName: String,
    val blackName: String,
    val canUndo: Boolean,
    val moveCount: Int,
    val moveRows: List<MoveListRow>,
    val reviewIndex: Int?,
    val reviewTotal: Int,
    val result: MatchResult?
) {
    val isReviewing: Boolean get() = reviewIndex != null

    /** True while the board should reject taps: finished, or under review. */
    val boardInteractive: Boolean get() = phase == MatchPhase.ACTIVE && reviewIndex == null

    /**
     * Centre banner text (decision D1). The reference printed the literal word "Checkmate" here
     * throughout a live game, which reads as a finished result.
     */
    fun bannerText(): String = when {
        isReviewing -> "Review mode"
        phase == MatchPhase.FINISHED -> result?.reason?.label ?: "Finished"
        checkSquare != null -> "Check!"
        sideToMove == Color.WHITE -> "White to move"
        else -> "Black to move"
    }

    /** Red banner styling, matching `.game-title-center.check-state`. */
    val bannerIsWarning: Boolean
        get() = !isReviewing && (checkSquare != null || phase == MatchPhase.FINISHED)
}

/**
 * One-shot message for the match screen's snackbar.
 *
 * A type rather than a string so the text stays a string resource: the ViewModel has no Context
 * and should not be the place a user-visible literal is spelled out.
 */
enum class MatchNotice {
    /** The PGN was copied to the clipboard ([R.string.pgn_copied]). */
    PgnCopied,

    /** Resume was requested but the saved-game store is empty ([R.string.error_no_saved_game]). */
    NoSavedGame,

    /**
     * A saved record exists but could not be turned back into a match
     * ([R.string.error_saved_game_incompatible]) — e.g. its position list came back empty.
     */
    SavedGameIncompatible
}

/** Which modal the match screen should show. */
sealed interface GameDialog {
    object None : GameDialog
    object ConfirmDraw : GameDialog
    data class ConfirmResign(val loserSide: Color) : GameDialog
    data class Promotion(
        val side: Color,
        val choices: List<PieceType>,
        val pending: Move
    ) : GameDialog
    data class GameOver(val result: MatchResult) : GameDialog
}
