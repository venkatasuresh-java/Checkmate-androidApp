package com.developersstop.checkmate

import android.content.Context
import android.os.SystemClock
import com.developersstop.checkmate.BuildConfig
import com.developersstop.checkmate.data.local.CheckmateDatabase
import com.developersstop.checkmate.data.local.GameRecordDao
import com.developersstop.checkmate.data.prefs.ActiveGameStore
import com.developersstop.checkmate.data.prefs.SettingsDataStore
import com.developersstop.checkmate.data.repository.HistoryRepository
import com.developersstop.checkmate.domain.feedback.HapticsEngine
import com.developersstop.checkmate.domain.feedback.SoundEngine
import com.developersstop.checkmate.domain.metrics.PerfTelemetry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container.
 *
 * Deliberately not Hilt: there are four collaborators here (settings store, active-game store,
 * history repository, feedback engines) and a hand-built object graph makes the lifetime of each
 * one obvious — a single [SupervisorJob] scope owned by the Application, database lazily created,
 * engines created once so their AudioTrack and Vibrator are not reallocated per screen.
 *
 * Constructed exactly once in [CheckmateApp.onCreate] and reached from ViewModels through
 * [CheckmateApp.container]. Adding a screen does not mean adding a module.
 */
class AppContainer(private val context: Context) {

    /**
     * Application-lifetime scope for persistence writes.
     *
     * [SupervisorJob] so a failed autosave cannot cancel sibling saves queued by the same match.
     * Dispatchers.IO because Room writes and DataStore writes are blocking.
     */
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val settingsStore: SettingsDataStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SettingsDataStore(context)
    }

    val activeGameStore: ActiveGameStore by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        ActiveGameStore(context)
    }

    private val database: CheckmateDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        CheckmateDatabase.getInstance(context)
    }

    private val gameRecordDao: GameRecordDao by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        database.gameRecordDao()
    }

    val historyRepository: HistoryRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        HistoryRepository(gameRecordDao)
    }

    /**
     * Wall-clock reading taken when this container is built — the cold-start baseline for
     * [perfTelemetry]. Captured here rather than in the Activity because the container creation is
     * what the first frame actually waits behind: it owns the lazily created database and stores.
     */
    val appCreatedElapsedMillis: Long = SystemClock.elapsedRealtime()

    /**
     * Debug-only performance counters (startup, the history list, played matches).
     *
     * Built from [BuildConfig.DEBUG] so a release build never logs; see
     * [com.developersstop.checkmate.domain.metrics.PerfTelemetry] for what is measured and why the
     * timestamps are all [SystemClock.elapsedRealtime].
     */
    val perfTelemetry: PerfTelemetry by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        PerfTelemetry(debugOnly = BuildConfig.DEBUG)
    }

    /**
     * Settings are read into a volatile field on first collection so the sound and haptics engines
     * can consult their enable flag synchronously from a callback, without a suspend call in the
     * middle of playing a move.
     */
    private var cachedSettings: com.developersstop.checkmate.domain.AppSettings =
        com.developersstop.checkmate.domain.AppSettings()

    val soundEngine: SoundEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SoundEngine(context) { cachedSettings.sound }
    }

    val hapticsEngine: HapticsEngine by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        HapticsEngine(context) { cachedSettings.haptics }
    }

    /** Called by the settings ViewModel whenever the settings flow emits. */
    fun publishSettings(settings: com.developersstop.checkmate.domain.AppSettings) {
        cachedSettings = settings
    }

    val currentSettings: com.developersstop.checkmate.domain.AppSettings get() = cachedSettings

    val hapticsSupported: Boolean get() = hapticsEngine.isSupported()

    /** Release native resources held by the audio engine. */
    fun close() {
        soundEngine.release()
    }
}
