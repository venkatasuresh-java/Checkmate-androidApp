
package com.developersstop.checkmate.data.repository

import androidx.room.Room
import com.developersstop.checkmate.data.local.CheckmateDatabase
import com.developersstop.checkmate.domain.session.EndReason
import com.developersstop.checkmate.domain.session.MatchOutcome
import com.developersstop.checkmate.domain.session.MatchResult
import com.developersstop.checkmate.engine.Position
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryRepositoryTest {

    private lateinit var database: CheckmateDatabase
    private lateinit var repository: HistoryRepository

    @Before
    fun setup() {
        val context = RuntimeEnvironment.getApplication()

        database = Room.inMemoryDatabaseBuilder(
            context,
            CheckmateDatabase::class.java
        )
            .allowMainThreadQueries()
            .build()

        repository = HistoryRepository(database.gameRecordDao())
    }

    @After
    fun cleanup() {
        database.close()
    }

    private suspend fun saveGame(
        outcome: MatchOutcome,
        playedAt: Long
    ): Long {
        return repository.recordFinishedGame(
            whiteName = "Alice",
            blackName = "Bob",
            result = MatchResult(
                outcome = outcome,
                reason = EndReason.CHECKMATE,
                subtitle = "Game finished",
                moveCount = 0,
                timeRemainingText = "05:00",
                pgnResult = when (outcome) {
                    MatchOutcome.WHITE_WON -> "1-0"
                    MatchOutcome.BLACK_WON -> "0-1"
                    MatchOutcome.DRAW -> "1/2-1/2"
                }
            ),
            timeControlMinutes = 10,
            positions = listOf(Position.initial()),
            moves = emptyList(),
            sans = emptyList(),
            playedAtEpochMillis = playedAt
        )
    }

    @Test
    fun `finished game is saved and appears in history`() = runTest {
        saveGame(MatchOutcome.WHITE_WON, 1000L)

        val entries = repository.observeEntries().first()

        assertEquals(1, entries.size)
        assertEquals("Alice", entries.first().whiteName)
        assertEquals("Bob", entries.first().blackName)
        assertEquals(MatchOutcome.WHITE_WON, entries.first().outcome)
    }

    @Test
    fun `history is ordered newest first`() = runTest {
        saveGame(MatchOutcome.WHITE_WON, 1000L)
        saveGame(MatchOutcome.BLACK_WON, 3000L)

        val entries = repository.observeEntries().first()

        assertEquals(2, entries.size)
        assertEquals(MatchOutcome.BLACK_WON, entries[0].outcome)
        assertEquals(MatchOutcome.WHITE_WON, entries[1].outcome)
    }

    @Test
    fun `history can be filtered by outcome`() = runTest {
        saveGame(MatchOutcome.WHITE_WON, 1000L)
        saveGame(MatchOutcome.BLACK_WON, 2000L)
        saveGame(MatchOutcome.DRAW, 3000L)

        val draws = repository.observeEntriesFor(MatchOutcome.DRAW).first()

        assertEquals(1, draws.size)
        assertEquals(MatchOutcome.DRAW, draws.first().outcome)
    }

    @Test
    fun `statistics correctly count game outcomes`() = runTest {
        saveGame(MatchOutcome.WHITE_WON, 1000L)
        saveGame(MatchOutcome.WHITE_WON, 2000L)
        saveGame(MatchOutcome.BLACK_WON, 3000L)
        saveGame(MatchOutcome.DRAW, 4000L)

        val stats = repository.stats()

        assertEquals(4, stats.total)
        assertEquals(2, stats.whiteWins)
        assertEquals(1, stats.blackWins)
        assertEquals(1, stats.draws)
    }

    @Test
    fun `saved game can be loaded for replay`() = runTest {
        val id = saveGame(MatchOutcome.WHITE_WON, 1000L)

        val replay = repository.loadForReplay(id)

        assertNotNull(replay)
        assertEquals(id, replay!!.id)
        assertEquals("Alice", replay.whiteName)
        assertEquals("Bob", replay.blackName)
        assertEquals(MatchOutcome.WHITE_WON, replay.outcome)
        assertEquals(1, replay.positions.size)
    }

    @Test
    fun `missing game returns null for replay`() = runTest {
        assertNull(repository.loadForReplay(999L))
    }

    @Test
    fun `clear all removes game history`() = runTest {
        saveGame(MatchOutcome.WHITE_WON, 1000L)
        saveGame(MatchOutcome.DRAW, 2000L)

        repository.clearAll()

        assertEquals(0, repository.observeEntries().first().size)
        assertEquals(0, repository.stats().total)
    }
}
