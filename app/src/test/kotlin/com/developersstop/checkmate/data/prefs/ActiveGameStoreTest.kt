
package com.developersstop.checkmate.data.prefs

import com.developersstop.checkmate.data.PositionCodec
import com.developersstop.checkmate.domain.ClockSnapshot
import com.developersstop.checkmate.engine.Color
import com.developersstop.checkmate.engine.Move
import com.developersstop.checkmate.engine.MoveSpecial
import com.developersstop.checkmate.engine.Position
import com.developersstop.checkmate.engine.RuleEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ActiveGameStoreTest {

    private fun createStore(): ActiveGameStore {
        return ActiveGameStore(RuntimeEnvironment.getApplication())
    }

    private fun sampleSnapshot(): ActiveGameSnapshot {
        val initial = Position.initial()
        val firstMove = Move(
            from = 52,
            to = 36,
            special = MoveSpecial.DOUBLE_PAWN
        )
        val nextPosition = RuleEngine.applyMove(initial, firstMove)

        return ActiveGameSnapshot(
            whiteName = "Alice",
            blackName = "Bob",
            timeControlMinutes = 10,
            positions = listOf(initial, nextPosition),
            moves = listOf(firstMove),
            sans = listOf("e4"),
            clock = ClockSnapshot(
                whiteRemainingMillis = 500_000L,
                blackRemainingMillis = 600_000L,
                runningSide = Color.BLACK,
                unlimited = false
            ),
            savedAtElapsedRealtime = 123456L,
            autoFlip = true,
            flipped = false,
            capturedByWhite = listOf(1, 2),
            capturedByBlack = listOf(3),
            lastMove = firstMove,
            repetition = mapOf(100 to 2, 200 to 1)
        )
    }

    @Test
    fun `no saved game returns null`() = runTest {
        val store = createStore()
        store.clear()

        assertNull(store.load())
        assertFalse(store.hasSavedGame())
    }

    @Test
    fun `saved game loads with all details preserved`() = runTest {
        val store = createStore()
        store.clear()

        val original = sampleSnapshot()
        store.save(original)

        val restored = store.load()

        assertEquals(original, restored)
        assertTrue(store.hasSavedGame())
    }

    @Test
    fun `clear removes the saved game`() = runTest {
        val store = createStore()
        store.clear()

        store.save(sampleSnapshot())
        assertTrue(store.hasSavedGame())

        store.clear()

        assertFalse(store.hasSavedGame())
        assertNull(store.load())
    }
}
