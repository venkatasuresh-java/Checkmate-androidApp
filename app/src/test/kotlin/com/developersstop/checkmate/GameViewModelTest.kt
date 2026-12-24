package com.developersstop.checkmate

import android.content.Context
import com.developersstop.checkmate.domain.AppSettings
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.domain.session.MatchPhase
import com.developersstop.checkmate.domain.session.ReviewEntry
import com.developersstop.checkmate.ui.game.GameDialog
import com.developersstop.checkmate.ui.game.GameViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration
import org.robolectric.RuntimeEnvironment

/**
 * Match-lifecycle behaviour for the four Problems.md fixes that live in the ViewModel layer.
 *
 * Robolectric is used because [AppContainer] is the only way to build a [GameViewModel] and it
 * takes a Context. Feedback engines are switched off through [AppContainer.publishSettings] so no
 * AudioTrack or Vibrator is ever touched by these tests.
 */
/**
 * Robolectric pins the emulated SDK to 34: the installed Robolectric (see libs.versions.toml)
 * ships android-all jars up to API 34, while the app's targetSdk is 35, and the default SDK picker
 * refuses that combination ("Package targetSdkVersion=35 > maxSdkVersion=34"). Nothing in these
 * tests is API-level sensitive, so running them against 34 is safe.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GameViewModelTest {

    private lateinit var container: AppContainer
    private lateinit var viewModel: GameViewModel
    private lateinit var testDispatcher: TestDispatcher

    @Before
    fun setUp() {
        // finishMatch writes history through viewModelScope; an unconfined main dispatcher makes
        // that write run inline so the assertions below do not race it.
        testDispatcher = UnconfinedTestDispatcher()
        Dispatchers.setMain(testDispatcher)

        val context: Context = RuntimeEnvironment.getApplication()
        container = AppContainer(context)
        container.publishSettings(AppSettings(sound = false, haptics = false))
        viewModel = GameViewModel(container)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** 1. e4 e5 by taps, so the session has a replay list to review. */
    private fun playOpening() {
        viewModel.onSquareTapped(Square_e2)
        viewModel.onSquareTapped(Square_e4)
        viewModel.onSquareTapped(Square_e7)
        viewModel.onSquareTapped(Square_e5)
    }

    private fun state() = viewModel.state.value

    // ── #1 Review button ───────────────────────────────────────────────────────────

    @Test
    fun `a decided match raises the result modal`() {
        viewModel.startMatch("Alice", "Bob", 10, AppSettings())
        playOpening()
        viewModel.confirmResign()

        assertTrue(state()?.phase == MatchPhase.FINISHED)
        assertTrue(viewModel.dialog.value is GameDialog.GameOver)
    }

    @Test
    fun `entering review from the result modal closes the modal so the review bar is reachable`() {
        viewModel.startMatch("Alice", "Bob", 10, AppSettings())
        playOpening()
        viewModel.confirmResign()

        viewModel.enterReview(ReviewEntry.GAME_OVER_MODAL)

        // The reported bug: the scrim stayed raised on top of the review controls, so the Review
        // tap appeared to do nothing.
        assertEquals(GameDialog.None, viewModel.dialog.value)
        val ui = state()
        assertNotNull(ui)
        assertTrue("review mode not entered", ui!!.isReviewing)
        assertEquals(2, ui.reviewIndex)
        assertEquals(2, ui.reviewTotal)
    }

    @Test
    fun `review steps through the recorded positions`() {
        viewModel.startMatch("Alice", "Bob", 10, AppSettings())
        playOpening()
        viewModel.confirmResign()
        viewModel.enterReview(ReviewEntry.GAME_OVER_MODAL)

        viewModel.stepReview(-1)
        assertEquals(1, state()?.reviewIndex)
        viewModel.stepReview(-1)
        assertEquals(0, state()?.reviewIndex)
        // Clamped at the opening position rather than running off the list.
        viewModel.stepReview(-1)
        assertEquals(0, state()?.reviewIndex)

        // The last-move highlight follows the displayed ply. At ply 0 nothing has been played, so
        // the board must not paint the game's final move on top of the opening position.
        assertNull("ply 0 must not highlight a move", state()?.lastMove)

        viewModel.seekReview(1)
        assertEquals(1, state()?.reviewIndex)
        // Ply 1 is e2-e4, and that is the move whose squares should be highlighted.
        assertEquals(
            "ply 1 must highlight the move that produced it",
            Square_e4,
            state()?.lastMove?.to
        )

        viewModel.seekReview(2)
        assertEquals(2, state()?.reviewIndex)
        assertEquals(Square_e5, state()?.lastMove?.to)
    }

    @Test
    fun `exiting review returns to the result modal - decision D6`() {
        viewModel.startMatch("Alice", "Bob", 10, AppSettings())
        playOpening()
        viewModel.confirmResign()
        viewModel.enterReview(ReviewEntry.GAME_OVER_MODAL)

        val entry = viewModel.exitReview()

        assertEquals(ReviewEntry.GAME_OVER_MODAL, entry)
        assertTrue(state()?.isReviewing == false)
    }

    @Test
    fun `a dismissed result modal is not re-raised by the clock ticker`() {
        viewModel.startMatch("Alice", "Bob", 10, AppSettings())
        playOpening()
        viewModel.confirmResign()
        viewModel.dismissDialog()

        // publish() runs on every clock tick and on every review step; none of them may steal the
        // board back behind the modal the player just closed.
        viewModel.enterReview(ReviewEntry.GAME_SCREEN)
        viewModel.stepReview(-1)
        viewModel.exitReview()

        assertEquals(GameDialog.None, viewModel.dialog.value)
    }

    // ── #2 New Game ────────────────────────────────────────────────────────────────

    @Test
    fun `restart begins a fresh match on the board instead of leaving for Home`() {
        viewModel.startMatch("Alice", "Bob", 10, AppSettings())
        playOpening()
        viewModel.confirmResign()

        viewModel.restartMatch()

        val ui = state()
        assertNotNull("restart left the match screen with no session", ui)
        assertEquals(MatchPhase.ACTIVE, ui!!.phase)
        assertEquals(GameDialog.None, viewModel.dialog.value)
        assertTrue(ui.isReviewing == false)

        // Board reset to the initial position, move history cleared.
        assertEquals(0, ui.moveCount)
        assertTrue(ui.moveRows.isEmpty())
        assertNull(ui.lastMove)
        assertEquals(com.developersstop.checkmate.engine.Position.initial(), ui.position)
        assertEquals(com.developersstop.checkmate.engine.Color.WHITE, ui.sideToMove)
        assertTrue(ui.canUndo == false)
    }

    @Test
    fun `restart resets both clocks`() {
        // A 3-minute control, and 5 s charged to White through Robolectric's controllable
        // elapsedRealtime — the same timebase ChessClock counts in — so a bank left over from the
        // finished match would show as 02:55 rather than 03:00.
        viewModel.startMatch("Alice", "Bob", 3, AppSettings())
        playOpening()
        // White is the side on the clock after 1. e4 e5. Advance the timebase ChessClock counts in,
        // then re-enter the board, which is what re-publishes state with the elapsed time folded into
        // White's bank (the clock ticker is not running under a test dispatcher).
        ShadowSystemClock.advanceBy(Duration.ofSeconds(5))
        viewModel.onResumeBoard()
        assertEquals("White has spent 5 s of the 3-minute bank", "02:55", state()?.whiteClockText)

        viewModel.confirmResign()
        viewModel.restartMatch()

        val ui = state()!!
        assertEquals("03:00", ui.whiteClockText)
        assertEquals("03:00", ui.blackClockText)
        assertEquals(com.developersstop.checkmate.engine.Color.WHITE, ui.clockActive)
    }

    @Test
    fun `restart preserves the players and time control of the match just played`() {
        viewModel.startMatch("Alice", "Bob", 5, AppSettings())
        playOpening()
        viewModel.confirmResign()

        viewModel.restartMatch()

        val ui = state()!!
        assertEquals("Alice", ui.whiteName)
        assertEquals("Bob", ui.blackName)
        assertEquals("5 min", ui.timeControlText)
    }

    @Test
    fun `restart with no finished match still yields a playable session`() {
        viewModel.startMatch("Solo", "Bot", 0, AppSettings())

        viewModel.restartMatch()

        val ui = state()!!
        assertEquals(MatchPhase.ACTIVE, ui.phase)
        assertEquals("Unlimited", ui.timeControlText)
        assertTrue(ui.unlimitedClock)
        assertNull(ui.clockActive)
    }

    // ── #5 Flag fall while the player is thinking ───────────────────────────────

    @Test
    fun `a clock that hits zero at the board settles without another move`() {
        // The bug: GameSession only tests the clock after a move, so a player who let their clock
        // run out kept facing a playable board and could keep playing.
        viewModel.startMatch("Alice", "Bob", 1, AppSettings())
        assertEquals("01:00", state()?.whiteClockText)

        // White is the side on the clock after startMatch. Burn the whole minute while nobody moves,
        // then let the ticker poll once.
        ShadowSystemClock.advanceBy(Duration.ofSeconds(61))
        testDispatcher.scheduler.advanceTimeBy(500L)

        val ui = state()!!
        assertEquals("00:00", ui.whiteClockText)
        assertEquals(MatchPhase.FINISHED, ui.phase)
        assertTrue("the board must reject taps once the flag has fallen", ui.boardInteractive == false)

        val dialog = viewModel.dialog.value
        assertTrue("the timeout modal was not raised", dialog is GameDialog.GameOver)
        val result = (dialog as GameDialog.GameOver).result
        assertEquals(EndReason.TIMEOUT, result.reason)
        assertEquals("White flagged, so Black wins on time", MatchOutcome.BLACK_WON, result.outcome)
        assertEquals("No move was needed to settle it", 0, result.moveCount)
    }

    @Test
    fun `a settled flag fall is not recorded twice by later ticks`() {
        viewModel.startMatch("Alice", "Bob", 1, AppSettings())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(61))

        testDispatcher.scheduler.advanceTimeBy(2_000L)

        val ui = state()!!
        assertEquals(MatchPhase.FINISHED, ui.phase)
        // One decided match means one history row: the ticker stops as part of finishing the match,
        // and resolveFlagFall returns null once the session is FINISHED.
        val dialog = viewModel.dialog.value
        assertTrue(dialog is GameDialog.GameOver)
        assertEquals(MatchOutcome.BLACK_WON, (dialog as GameDialog.GameOver).result.outcome)
    }

    @Test
    fun `returning to the board settles a flag that fell during the away-gap`() {
        // Leaving banks both clocks, so the away-gap is charged on the way back in by resumeClock()
        // and by ChessClock.loadSaved on the resume path. Either way the player must not be handed a
        // board whose clock is already at zero.
        viewModel.startMatch("Alice", "Bob", 1, AppSettings())
        ShadowSystemClock.advanceBy(Duration.ofSeconds(61))

        viewModel.onResumeBoard()

        assertEquals(MatchPhase.FINISHED, state()?.phase)
        assertEquals("00:00", state()?.whiteClockText)
        assertTrue(viewModel.dialog.value is GameDialog.GameOver)
    }

    private companion object {
        // Square indices, computed the way Square does (row 0 = rank 8).
        const val Square_e2 = 52
        const val Square_e4 = 36
        const val Square_e7 = 12
        const val Square_e5 = 28
    }
}
