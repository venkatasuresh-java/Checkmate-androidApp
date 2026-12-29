
package com.developersstop.checkmate.data.prefs

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.developersstop.checkmate.domain.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsDataStoreTest {

    private fun createStore(scope: CoroutineScope): SettingsDataStore {
        val context = RuntimeEnvironment.getApplication()

        val dataStore = PreferenceDataStoreFactory.create(
            scope = scope,
            produceFile = {
                File(
                    context.cacheDir,
                    "settings-test-${UUID.randomUUID()}.preferences_pb"
                )
            }
        )

        return SettingsDataStore(context, dataStore)
    }

    @Test
    fun `landscape mode defaults to false`() = runTest {
        val store = createStore(backgroundScope)

        assertFalse(store.readSettings().landscapeMode)
    }

    @Test
    fun `landscape mode true is persisted`() = runTest {
        val store = createStore(backgroundScope)

        store.writeSettings(AppSettings(landscapeMode = true))

        assertTrue(store.readSettings().landscapeMode)
    }

    @Test
    fun `landscape mode false is persisted`() = runTest {
        val store = createStore(backgroundScope)

        store.writeSettings(AppSettings(landscapeMode = true))
        store.writeSettings(
            store.readSettings().copy(landscapeMode = false)
        )

        assertFalse(store.readSettings().landscapeMode)
    }

    @Test
    fun `updating landscape mode preserves other settings`() = runTest {
        val store = createStore(backgroundScope)

        val originalSettings = AppSettings(
            sound = false,
            haptics = false,
            autoFlip = true,
            defaultMinutes = 5,
            whiteName = "Alice",
            blackName = "Bob"
        )

        store.writeSettings(originalSettings)

        store.update { current ->
            current.copy(landscapeMode = true)
        }

        val updatedSettings = store.readSettings()

        assertTrue(updatedSettings.landscapeMode)
        assertEquals(originalSettings.sound, updatedSettings.sound)
        assertEquals(originalSettings.haptics, updatedSettings.haptics)
        assertEquals(originalSettings.autoFlip, updatedSettings.autoFlip)
        assertEquals(originalSettings.defaultMinutes, updatedSettings.defaultMinutes)
        assertEquals(originalSettings.whiteName, updatedSettings.whiteName)
        assertEquals(originalSettings.blackName, updatedSettings.blackName)
    }
}
