package com.developersstop.checkmate

import android.app.Application

/**
 * Application entry point. Named in AndroidManifest.xml (`android:name=".CheckmateApp"`).
 *
 * Owns the single [AppContainer]. Everything the app needs — settings store, saved game, history
 * database, sound and haptics — is reachable from ViewModels through [container], which keeps
 * construction in one place and gives the audio engine a lifetime long enough to reuse its
 * AudioTrack across screens.
 */
class CheckmateApp : Application() {

    /** Built in [onCreate] so a ViewModel created during the first Activity can never see null. */
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun onTerminate() {
        // onTerminate is not called on production Android devices; the OS kills the process.
        // It is called by the emulator and by Robolectric, so releasing the AudioTrack here gives
        // tests the same teardown path a real process gets from process death.
        if (::container.isInitialized) {
            container.close()
        }
        super.onTerminate()
    }
}

/**
 * Convenience accessor used by ViewModel factories.
 *
 * Throws a clear error rather than an obscure ClassCastException when a test builds a ViewModel
 * without going through [CheckmateApp], which is the common failure mode for a manual DI setup.
 */
fun android.app.Application.requireContainer(): AppContainer =
    (this as? CheckmateApp)?.container
        ?: throw IllegalStateException(
            "Expected the Application to be CheckmateApp. Instrumented tests need " +
                "AndroidRunner(CheckmateTestRunner) or a runner that instantiates CheckmateApp; " +
                "unit tests should construct AppContainer directly with a Context."
        )
