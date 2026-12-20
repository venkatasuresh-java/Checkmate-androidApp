package com.developersstop.checkmate.ui.history

import android.content.Context
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.developersstop.checkmate.AppContainer
import com.developersstop.checkmate.R
import com.developersstop.checkmate.data.PositionCodec
import com.developersstop.checkmate.data.local.CheckmateDatabase
import com.developersstop.checkmate.data.local.GameRecordDao
import com.developersstop.checkmate.data.local.GameRecordEntity
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.Position
import com.developersstop.checkmate.engine.Square
import com.developersstop.checkmate.ui.theme.BoardPalette
import com.developersstop.checkmate.ui.theme.CheckmateTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The history screen's outcome filter, as the player sees it.
 *
 * The filter has existed in [HistoryViewModel] since the first draft, but nothing on screen named it:
 * one tap on ☰ narrowed the list while the screen looked untouched, which read as "my history was
 * wiped". These tests pin the three things that make the filter legible now — the spoken label on the
 * button, the "Showing: …" line under the stats strip, and the distinct empty state for "this filter
 * matched nothing" versus "you have never played".
 *
 * ## Ground rules this file follows
 *
 * - It runs against the debug build's **real** database ([CheckmateDatabase.getInstance] is the same
 *   cached instance the app opens), so no test-only seam or in-memory replacement is needed — and so
 *   a test bug would be visible in the data a human can inspect afterwards.
 * - It never clears the player's history: no `deleteAll()`, no `HistoryRepository.clearAll()`, no
 *   `closeCached()`. The row count before seeding is recorded and asserted restored; teardown deletes
 *   exactly the ids this test inserted.
 * - Seeding happens in `runBlocking` **before** [androidx.compose.ui.test.junit4.ComposeContentTestRule.setContent],
 *   so the first composition already has a row: the `loading` placeholder does not have to be raced,
 *   and its absence is itself an assertion.
 *
 * ## Why the "no matches" case picks its filter at runtime
 *
 * The regression to guard is that a filtered-empty list must render `No <outcome> matches` and **not**
 * the "No games yet" first-game card. Reaching that state requires an outcome with zero stored rows.
 * Deleting a player's rows to create one is not allowed, so the test reads the outcome counts first
 * and cycles to an outcome that is already empty on this device — today that is Draw, so the tap count
 * is derived from the cycle rather than hardcoded. If every outcome happens to have rows, the test
 * still asserts the half of the regression that does not depend on emptiness (the filtered view drops
 * the seeded card, and the "No games yet" card is never shown).
 */
@RunWith(AndroidJUnit4::class)
class HistoryFilterUiTest {

    @get:Rule
    val composeRule: ComposeContentTestRule = createComposeRule()

    private val appContext: Context = ApplicationProvider.getApplicationContext()

    /** The same DAO the app's [com.developersstop.checkmate.data.repository.HistoryRepository] uses. */
    private val dao = CheckmateDatabase.getInstance(appContext).gameRecordDao()

    /** Built here rather than taken from [com.developersstop.checkmate.CheckmateApp]: the container is
     * plain construction, and the database behind it is the process-wide cached instance either way. */
    private val container: AppContainer by lazy { AppContainer(appContext) }

    private val seededIds = mutableListOf<Long>()
    private var rowCountBeforeSeeding = -1

    @After
    fun tearDown() {
        deleteSeededRows()
    }

    @Test
    fun theFilterButtonAndTheFilterLineBothNameTheActiveFilter() {
        seedOneWhiteWonGame()
        val viewModel = HistoryViewModel(container)

        try {
            showHistoryScreen(viewModel)
            awaitState(viewModel) { state -> !state.loading && state.entries.isNotEmpty() }

            // Initial state: every outcome, named in both places.
            composeRule.onNodeWithText(filterLineLabel(null)).assertIsDisplayed()
            composeRule.onNodeWithContentDescription(filterButtonDescription(null)).assertExists()
            composeRule.onNodeWithText(seededPlayerLine()).assertIsDisplayed()

            // Rows were committed before setContent, so neither the spinner copy nor the first-game
            // card may be on screen.
            composeRule.onNodeWithText(string(R.string.history_loading)).assertDoesNotExist()
            composeRule.onNodeWithText(string(R.string.history_empty_title)).assertDoesNotExist()

            // One tap: the White-won filter. The label change is the whole point of the fix.
            tapFilterButton(null)
            awaitState(viewModel) { it.filter == MatchOutcome.WHITE_WON }

            composeRule.onNodeWithContentDescription(filterButtonDescription(MatchOutcome.WHITE_WON))
                .assertExists()
            composeRule.onNodeWithText(filterLineLabel(MatchOutcome.WHITE_WON)).assertIsDisplayed()
            // The seeded row is a White win, so it survives its own filter.
            composeRule.onNodeWithText(seededPlayerLine()).assertExists()
            composeRule.onNodeWithText(string(R.string.history_empty_title)).assertDoesNotExist()
        } finally {
            deleteSeededRows()
            assertEquals(
                "History rows must be exactly what they were before this test seeded one.",
                rowCountBeforeSeeding,
                runBlocking { dao.count() },
            )
        }
    }

    @Test
    fun aFilterThatMatchesNothingOffersShowAllInsteadOfTheFirstGameCard() {
        val emptyFilter = pickAnOutcomeWithNoStoredRows(outcomeCounts())

        seedOneWhiteWonGame()
        val viewModel = HistoryViewModel(container)

        try {
            showHistoryScreen(viewModel)
            awaitState(viewModel) { state -> !state.loading && state.entries.any { it.id in seededIds } }
            composeRule.onNodeWithText(seededPlayerLine()).assertIsDisplayed()

            // Walk the cycle (all → White → Black → Draw) to the filter under test.
            cycleToFilter(viewModel, emptyFilter)

            // Settle on the *filtered query's* rows, not just on the filter flag: the flag flips in
            // one emission and the new list arrives in the next, so waiting on the flag alone would
            // let the assertions below run against the previous filter's rows (the seeded card would
            // already be absent from, say, the Black-won list while the Draw query was still in
            // flight). The expected ids are read straight from the same table the screen queries.
            val expectedIds = runBlocking {
                dao.recent(GameRecordDao.MAX_STORED_GAMES)
                    .filter { it.outcome == emptyFilter.label }
                    .map { it.id }
            }
            awaitState(viewModel) { state ->
                val rowsMatch = state.entries.map { it.id } == expectedIds
                state.filter == emptyFilter && rowsMatch
            }
            val filteredToNothing = viewModel.state.value.entries.isEmpty()

            composeRule.onNodeWithContentDescription(filterButtonDescription(emptyFilter)).assertExists()
            composeRule.onNodeWithText(filterLineLabel(emptyFilter)).assertIsDisplayed()

            // The seeded White win must be gone from a Black-won/Draw view.
            composeRule.onNodeWithText(seededPlayerLine()).assertDoesNotExist()

            if (filteredToNothing) {
                // The regression: an empty *filtered* list names the filter and offers a way out.
                composeRule.onNodeWithText(string(R.string.no_matches_found_for, filterLabel(emptyFilter)))
                    .assertIsDisplayed()
                // ...and never falls back to "play your first game".
                composeRule.onNodeWithText(string(R.string.history_empty_title)).assertDoesNotExist()
                composeRule.onNodeWithText(string(R.string.history_empty_body)).assertDoesNotExist()
                // Both the filter line and the empty state offer the same escape.
                assertEquals(
                    "The filter line and the empty state must each offer \"Show all\".",
                    2,
                    showAllNodes(),
                )
            } else {
                // Nothing on this device is empty for this outcome, so emptiness could only be
                // produced by deleting the player's rows. Assert the half that still holds.
                composeRule.onNodeWithText(string(R.string.no_matches_found_for, filterLabel(emptyFilter)))
                    .assertDoesNotExist()
                composeRule.onNodeWithText(string(R.string.history_empty_title)).assertDoesNotExist()
                assertEquals("Only the filter line offers \"Show all\".", 1, showAllNodes())
            }

            // "Show all" clears the filter outright — no four taps back through the cycle. Click the
            // affordance in the filter line, which is the first match in tree order.
            composeRule.onAllNodesWithText(string(R.string.show_all))[0].performClick()
            awaitState(viewModel) { state -> state.filter == null && state.entries.any { it.id in seededIds } }

            composeRule.onNodeWithText(filterLineLabel(null)).assertIsDisplayed()
            composeRule.onNodeWithContentDescription(filterButtonDescription(null)).assertExists()
            composeRule.onNodeWithText(seededPlayerLine()).assertIsDisplayed()
            composeRule.onNodeWithText(string(R.string.show_all)).assertDoesNotExist()
        } finally {
            deleteSeededRows()
            assertEquals(
                "History rows must be exactly what they were before this test seeded one.",
                rowCountBeforeSeeding,
                runBlocking { dao.count() },
            )
        }
    }

    // ── Fixture ────────────────────────────────────────────────────────────────────

    private fun showHistoryScreen(viewModel: HistoryViewModel) {
        composeRule.setContent {
            CheckmateTheme(boardPalette = BoardPalette.Forest) {
                HistoryScreen(
                    viewModel = viewModel,
                    perfTelemetry = container.perfTelemetry,
                    onBack = {},
                    onReview = {},
                )
            }
        }
    }

    /**
     * One distinctive White win, committed before the first composition.
     *
     * The names are deliberately unlike the app's defaults ("Player 1"/"Player 2") so an assertion on
     * this card cannot pass against someone else's record.
     */
    private fun seedOneWhiteWonGame() {
        rowCountBeforeSeeding = runBlocking { dao.count() }

        val record = GameRecordEntity(
            playedAtEpochMillis = System.currentTimeMillis(),
            whiteName = SEED_WHITE_NAME,
            blackName = SEED_BLACK_NAME,
            outcome = MatchOutcome.WHITE_WON.label,
            reason = EndReason.CHECKMATE.label,
            timeControl = "10 min",
            timeControlMinutes = 10,
            moves = 1,
            pgnResult = "1-0",
            positions = PositionCodec.encodePositions(listOf(Position.initial(), Position.initial())),
            moveTokens = PositionCodec.encodeMoves(
                listOf(Move(from = Square.index(row = 6, col = 4), to = Square.index(row = 4, col = 4))),
            ),
            moveSans = PositionCodec.encodeSans(listOf("e4")),
        )

        seededIds += runBlocking { dao.insert(record) }
    }

    /** Deletes only this test's rows, by id. */
    private fun deleteSeededRows() {
        val ids = seededIds.toList()
        seededIds.clear()
        if (ids.isEmpty()) return

        runBlocking {
            for (id in ids) {
                val row = dao.findById(id) ?: continue
                dao.delete(row)
            }
        }
    }

    /**
     * Count of the "Show all" affordances currently on screen.
     *
     * Written against [androidx.compose.ui.test.SemanticsNodeInteractionCollection.fetchSemanticsNodes]
     * rather than `assertCountEquals`/`onFirst`, which only exist from Compose 1.8 onward; this build
     * pins the 2024.10.01 BOM.
     */
    private fun showAllNodes(): Int =
        composeRule.onAllNodesWithText(string(R.string.show_all))
            .fetchSemanticsNodes(atLeastOneRootRequired = false)
            .size

    /** Rows per outcome label as stored today; a missing group means zero rows, not a missing key. */
    private fun outcomeCounts(): Map<String, Int> =
        runBlocking { dao.outcomeCounts() }.associateBy(keySelector = { it.outcome }, valueTransform = { it.total })

    /**
     * An outcome with no stored rows, chosen from the ones this test does not seed.
     *
     * The seeded White win is excluded from the candidates: seeding would make a White-won filter
     * non-empty, and the test would then be asserting "No White won matches" against a row it wrote
     * itself.
     */
    private fun pickAnOutcomeWithNoStoredRows(baselineCounts: Map<String, Int>): MatchOutcome =
        listOf(MatchOutcome.DRAW, MatchOutcome.BLACK_WON)
            .firstOrNull { (baselineCounts[it.label] ?: 0) == 0 }
            ?: MatchOutcome.DRAW

    // ── Drive ──────────────────────────────────────────────────────────────────────

    /** Mirrors [HistoryViewModel]'s cycle order: all → White → Black → Draw → all. */
    private val filterOrder =
        listOf<MatchOutcome?>(null, MatchOutcome.WHITE_WON, MatchOutcome.BLACK_WON, MatchOutcome.DRAW)

    private fun tapFilterButton(current: MatchOutcome?) {
        composeRule.onNodeWithContentDescription(filterButtonDescription(current)).performClick()
    }

    /** Taps ☰ until the state reports [target], reading each label from the state being shown. */
    private fun cycleToFilter(viewModel: HistoryViewModel, target: MatchOutcome) {
        var taps = 0
        while (viewModel.state.value.filter != target) {
            val current = viewModel.state.value.filter
            val next = filterOrder[(filterOrder.indexOf(current) + 1) % filterOrder.size]
            tapFilterButton(current)
            awaitState(viewModel) { it.filter == next }
            if (++taps > filterOrder.size) {
                throw AssertionError("Filter cycle never reached ${target.label} in ${filterOrder.size} taps")
            }
        }
    }

    /**
     * Waits for the ViewModel to report [condition], then idles the composition.
     *
     * The condition is read from [HistoryViewModel.state] rather than from the semantics tree: Room's
     * flows emit off the main thread, so "the list changed" and "the tree matches" are different
     * moments. Waiting on the state, then calling [ComposeContentTestRule.waitForIdle], makes the UI
     * assertions that follow deterministic instead of timing-dependent.
     */
    private fun awaitState(viewModel: HistoryViewModel, condition: (HistoryUiState) -> Boolean) {
        try {
            composeRule.waitUntil(timeoutMillis = STATE_TIMEOUT_MILLIS) { condition(viewModel.state.value) }
            composeRule.waitForIdle()
        } catch (failure: ComposeTimeoutException) {
            // Without this the only clue is "condition not satisfied", which cannot distinguish "Room
            // never emitted" from "the row was not where I thought it was".
            throw AssertionError(
                buildString {
                    appendLine("Condition not satisfied within ${STATE_TIMEOUT_MILLIS}ms.")
                    appendLine("  state      : ${describe(viewModel.state.value)}")
                    appendLine("  seeded ids : $seededIds")
                    appendLine("  db         : ${dumpTable()}")
                },
                failure,
            )
        }
    }

    private fun describe(state: HistoryUiState): String =
        "loading=${state.loading} filter=${state.filter?.label ?: "all"} " +
            "entries=${state.entries.map { it.id }} stats=${state.stats.total}"

    private fun dumpTable(): String = runBlocking {
        val rows = dao.recent(GameRecordDao.MAX_STORED_GAMES)
        "count=${dao.count()} rows=" + rows.joinToString(",") { "(${it.id},${it.whiteName},${it.outcome})" }
    }

    // ── Copy under test ────────────────────────────────────────────────────────────

    /** Resolved through production copy, so a wording change updates the test with the screen. */
    private fun string(resId: Int, vararg formatArgs: Any): String =
        appContext.getString(resId, *formatArgs)

    private fun filterButtonDescription(filter: MatchOutcome?): String =
        string(R.string.filter_by_outcome_desc, filterLabel(filter))

    private fun filterLineLabel(filter: MatchOutcome?): String =
        string(R.string.filter_label, filterLabel(filter))

    private fun filterLabel(filter: MatchOutcome?): String =
        string(HistoryUiState.filterLabelResFor(filter))

    private fun seededPlayerLine(): String =
        string(R.string.players_vs, SEED_WHITE_NAME, SEED_BLACK_NAME)

    private companion object {
        const val SEED_WHITE_NAME = "SeedWhite"
        const val SEED_BLACK_NAME = "SeedBlack"

        /** Room's first emission is a real query; give it room on a cold emulator. */
        const val STATE_TIMEOUT_MILLIS = 20_000L
    }
}
