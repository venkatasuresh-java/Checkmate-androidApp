package com.developersstop.checkmate.domain.feedback

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RequiresApi

/**
 * Vibration for moves, captures and game end, mirroring the reference's `triggerHaptic(ms)`.
 *
 * Durations are the web version's: 15 ms for a plain move, 35 ms for a capture, 60 ms for the end
 * of a match. The escalation is the point — a capture should feel heavier than a quiet move.
 *
 * API notes:
 * - API 31+ uses [VibratorManager] via `getSystemService`, taking its default vibrator
 *   ([VibratorManager.defaultVibrator]). `VibratorManager.VibratorIds.DEFAULT` is the system id of
 *   that device, but it is not public API, so the id lookup is not used here. The legacy
 *   `getSystemService(VIBRATOR_SERVICE)` still works below 31 but is deprecated.
 * - [Vibrator.vibrate] with a single duration is deprecated at API 31 in favour of
 *   [VibrationEffect.createOneShot], which is what the API 26+ branch uses.
 * - API 24 and 25 have no [VibrationEffect] at all, so they fall back to the deprecated
 *   one-shot overload. It is the only option below 26.
 *
 * Failures are swallowed for the same reason as [SoundEngine]: haptics are decorative, and a
 * device with no vibrator (some tablets, emulators) must not turn a move into an exception. The
 * absence of a vibrator is checked once and cached rather than probed on every move.
 */
class HapticsEngine(
    context: Context,
    private val enabledProvider: () -> Boolean
) {
    private val vibrator: Vibrator? by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { resolveVibrator(context) }

    /** Vibrate for [millis] if haptics are enabled and a vibrator exists. Never throws. */
    fun vibrate(millis: Long) {
        if (!enabledProvider()) return
        val device = vibrator ?: return
        if (!device.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // The third argument is a amplitude-capable flag on 26+; createOneShot with an
                // amplitude gives a firmer tap than the default for captures.
                val effect = if (millis >= CAPTURE_MILLIS) {
                    createAmplitudeOneShot(millis, STRONG_AMPLITUDE)
                } else {
                    VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                device.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                device.vibrate(millis)
            }
        } catch (_: Exception) {
            // SecurityException if the permission is somehow absent, or an IllegalStateException
            // from a vibrator in a bad state. Either way the move has already been played.
        }
    }

    /** Move feedback. */
    fun move() = vibrate(MOVE_MILLIS)

    /** Capture feedback — heavier than a move, as in the reference. */
    fun capture() = vibrate(CAPTURE_MILLIS)

    /** End-of-match feedback. */
    fun gameEnd() = vibrate(GAME_END_MILLIS)

    /** Cancel any vibration in flight, e.g. when the user leaves the board mid-animation. */
    fun cancel() {
        try {
            vibrator?.cancel()
        } catch (_: Exception) {
            Unit
        }
    }

    /**
     * `true` when this device can vibrate at all. The Human vs AI card and the haptics setting
     * row both use this to decide whether to grey the option out.
     */
    fun isSupported(): Boolean = vibrator?.hasVibrator() == true

    /**
     * Amplitude is clamped because [VibrationEffect.createOneShot] rejects values outside the
     * device's supported range, and that range varies widely between manufacturers.
     *
     * Only reachable from the API 26+ branch of [vibrate]; the annotation states that contract so
     * the API-level check knows [VibrationEffect] is never touched below 26.
     */
    @RequiresApi(Build.VERSION_CODES.O)
    private fun createAmplitudeOneShot(millis: Long, amplitude: Int): VibrationEffect =
        VibrationEffect.createOneShot(millis, amplitude.coerceIn(1, 255))

    private fun resolveVibrator(context: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // VibratorIds.DEFAULT is the id of the default vibrator, but it is hidden system API,
            // so the manager's own default vibrator accessor is the public equivalent.
            val manager = context.getSystemService(VibratorManager::class.java)
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val MOVE_MILLIS = 15L
        const val CAPTURE_MILLIS = 35L
        const val GAME_END_MILLIS = 60L
        const val STRONG_AMPLITUDE = 200
    }
}
