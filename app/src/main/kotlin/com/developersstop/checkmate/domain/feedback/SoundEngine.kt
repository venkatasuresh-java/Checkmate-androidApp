package com.developersstop.checkmate.domain.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import java.util.concurrent.Executors
import java.util.concurrent.ThreadFactory
import kotlin.math.PI
import kotlin.math.sin

/** The four effects the reference's `playTone(type)` produced. */
enum class GameSound { MOVE, CAPTURE, CHECK, GAME_OVER }

/**
 * Generates the reference's move/capture/check/game-over tones procedurally with [AudioTrack].
 *
 * Why synthesized instead of bundled: the web version built every sound out of OscillatorNode
 * frequency ramps and gain envelopes, so there were no audio files to port. Synthesis keeps binary
 * assets out of the APK and reproduces the same timbre on every device.
 *
 * | Sound      | Waveform | Frequencies               | Duration |
 * |------------|----------|---------------------------|----------|
 * | move       | sine     | 320 → 160 Hz exponential  | 60 ms    |
 * | capture    | triangle | 240 → 90 Hz exponential   | 110 ms   |
 * | check      | sawtooth | 520 Hz, hard step to 660  | 220 ms   |
 * | game over  | triangle | 440 / 554 / 659 Hz steps  | 500 ms   |
 *
 * Threading: PCM is written on a single dedicated worker thread, not the caller's. Writing
 * 88 KB of the game-over clip with `WRITE_BLOCKING` from the main thread would freeze the UI for
 * half a second while the track drained. The buffer is also sized to hold the longest clip so the
 * write returns promptly even in the worst case. Callers may therefore call [play] from a
 * Composable or a ViewModel without dispatching.
 *
 * Failure policy: every audio error is swallowed. A chess move must never be lost because the
 * audio subsystem refused a track, and this app requests no audio permission to lose.
 */
class SoundEngine(
    context: Context,
    private val enabledProvider: () -> Boolean
) {
    private val sampleRate = SAMPLE_RATE

    /** Clips are synthesized once on first use; later plays reuse the cached PCM. */
    private val clips by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        GameSound.entries.associateWith { sound -> ToneSynthesizer(sampleRate).synthesize(sound) }
    }

    /** Longest clip in bytes: 500 ms at 44.1 kHz, mono, 16-bit. */
    private val maxClipBytes = (sampleRate * LONGEST_SECONDS * 2).toInt()

    /**
     * The factory must only *create* the thread. `kotlin.concurrent.thread { }` constructs and
     * **starts** it, and [java.util.concurrent.ThreadPoolExecutor] then calls `start()` on the
     * thread it was handed — which throws [IllegalThreadStateException] out of [execute], i.e. on
     * the caller's thread, where the catch inside the queued runnable cannot reach it. That crash
     * killed the app on the first move sound. `maxPoolSize` is 1, so the worker is built once and
     * reused for every effect.
     */
    private val worker = Executors.newSingleThreadExecutor(object : ThreadFactory {
        override fun newThread(r: Runnable): Thread =
            Thread({ r.run() }, "checkmate-audio").apply { isDaemon = true }
    })

    @Volatile
    private var track: AudioTrack? = null

    /** Queue [sound] for playback. Returns immediately; never throws. */
    fun play(sound: GameSound) {
        if (!enabledProvider()) return
        try {
            worker.execute {
                try {
                    playback(sound)
                } catch (_: Exception) {
                    // Audio focus loss, an unsupported sample rate, or a dead track. Silent by design.
                }
            }
        } catch (_: RuntimeException) {
            // Rejected after release(), when a late callback still wants a sound. A chess move must
            // not be lost because the audio pool has already been shut down.
        }
    }

    /**
     * Release the AudioTrack and stop the worker.
     *
     * Call from the owning component's teardown (`MainActivity.onDestroy`), never from a
     * Composable disposal path: an unreleased AudioTrack holds a native audio session.
     */
    fun release() {
        // Idempotent: a second teardown would hit a shut-down pool and throw out of execute().
        if (worker.isShutdown) return
        worker.execute {
            try {
                track?.let {
                    it.pause()
                    it.flush()
                    it.release()
                }
            } catch (_: Exception) {
                Unit
            } finally {
                track = null
            }
        }
        worker.shutdown()
    }

    private fun playback(sound: GameSound) {
        val player = ensureTrack()
        val buffer = clips.getValue(sound)

        // stop() + flush() discards anything left in the stream from a previous effect, so a fast
        // move-then-capture pair does not layer one sound on top of the other.
        try {
            player.stop()
            player.flush()
        } catch (_: IllegalStateException) {
            // Already stopped. Nothing to discard.
        }

        player.setVolume(volumeFor(sound))
        // play() first so the track is consuming while we write; the buffer is large enough that
        // the whole clip is accepted without blocking on the drain.
        player.play()
        player.write(buffer, 0, buffer.size, AudioTrack.WRITE_BLOCKING)
    }

    private fun ensureTrack(): AudioTrack {
        track?.let { return it }

        val minBuffer = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        // Take the larger of the platform minimum and one full clip so writes never block on drain.
        val bufferSize = maxOf(minBuffer.coerceAtLeast(1024), maxClipBytes)

        val attributes = AudioAttributes.Builder()
            // USAGE_GAME, not MEDIA: routes to the game volume stream and ducks politely under a
            // notification, which is what in-game effects should do.
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        // AudioTrack.Builder exists from API 21, so minSdk 24 never needs the deprecated
        // constructor that would otherwise take an AudioManager stream type.
        val builder = AudioTrack.Builder()
            .setAudioAttributes(attributes)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(bufferSize)

        // setPerformanceMode was added in API 26; skipping it on 24-25 only costs a little latency.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val created = builder.build()
        track = created
        return created
    }

    /**
     * Relative loudness matching the reference's gain peaks: move 0.12, capture 0.20, check 0.14,
     * game over 0.18. [AudioTrack.setVolume] is 0.0..1.0 with 1.0 the device maximum, so these are
     * scaled up by the same factor and the perceived mix is preserved.
     */
    private fun volumeFor(sound: GameSound): Float = when (sound) {
        GameSound.MOVE -> 0.60f
        GameSound.CAPTURE -> 1.00f
        GameSound.CHECK -> 0.70f
        GameSound.GAME_OVER -> 0.90f
    }

    private companion object {
        const val SAMPLE_RATE = 44_100
        const val LONGEST_SECONDS = 0.5
    }
}

/**
 * Builds one PCM clip per sound, little-endian 16-bit mono.
 *
 * Swept tones (move, capture) need a phase accumulator rather than a per-sample `sin(f * t)`:
 * when frequency changes between samples, recomputing the angle outright produces a discontinuity
 * that sounds like a crackle. Integrating `2*pi*f/sampleRate` per sample keeps the wave continuous.
 * State lives here rather than in [SoundEngine] so each synthesis is self-contained.
 */
private class ToneSynthesizer(private val sampleRate: Int) {

    private enum class Waveform { SINE, TRIANGLE, SAWTOOTH }

    private class ToneSpec(
        val durationSeconds: Double,
        val waveform: Waveform,
        /** Frequency at [progress], where progress runs 0..1 across the effect. */
        val frequencyAt: (Double) -> Double,
        /** Gain at the start and end; the reference decayed to 0.001, exponentially. */
        val gainStart: Double,
        val gainEnd: Double
    )

    fun synthesize(sound: GameSound): ByteArray {
        val spec = specFor(sound)
        val sampleCount = (sampleRate * spec.durationSeconds).toInt()
        val samples = ShortArray(sampleCount)

        var phase = 0.0
        for (i in 0 until sampleCount) {
            val progress = if (sampleCount == 1) 0.0 else i.toDouble() / (sampleCount - 1)
            val frequency = spec.frequencyAt(progress)
            phase += 2.0 * PI * frequency / sampleRate

            val shape = waveform(spec.waveform, phase)
            // The web envelope was gain.setValueAtTime(peak) then
            // gain.exponentialRampToValueAtTime(0.001, duration) — an exponential decay.
            val envelope = spec.gainStart * Math.pow(spec.gainEnd / spec.gainStart, progress)

            val value = shape * envelope * PEAK
            samples[i] = (value * Short.MAX_VALUE).toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }

        // Fade the last 5 ms to silence; an abrupt stop at a non-zero amplitude clicks.
        val fade = (sampleRate * 0.005).toInt()
        for (i in 0 until fade) {
            val index = sampleCount - 1 - i
            if (index < 0) break
            samples[index] = (samples[index] * (i.toDouble() / fade)).toInt().toShort()
        }

        val out = ByteArray(sampleCount * 2)
        for (i in 0 until sampleCount) {
            val v = samples[i].toInt()
            out[i * 2] = (v and 0xFF).toByte()
            out[i * 2 + 1] = ((v shr 8) and 0xFF).toByte()
        }
        return out
    }

    private fun specFor(sound: GameSound): ToneSpec = when (sound) {
        GameSound.MOVE -> ToneSpec(
            durationSeconds = 0.06,
            waveform = Waveform.SINE,
            // setValueAtTime(320, now); exponentialRampToValueAtTime(160, now + 0.06)
            frequencyAt = { progress -> exponential(320.0, 160.0, progress) },
            gainStart = 1.0,
            gainEnd = 0.001
        )

        GameSound.CAPTURE -> ToneSpec(
            durationSeconds = 0.11,
            waveform = Waveform.TRIANGLE,
            frequencyAt = { progress -> exponential(240.0, 90.0, progress) },
            gainStart = 1.0,
            gainEnd = 0.001
        )

        GameSound.CHECK -> ToneSpec(
            durationSeconds = 0.22,
            waveform = Waveform.SAWTOOTH,
            // Two setValueAtTime calls: 520 Hz then 660 Hz at +0.08 s, i.e. a hard step at 36% of
            // the effect rather than a ramp.
            frequencyAt = { progress -> if (progress < 0.08 / 0.22) 520.0 else 660.0 },
            gainStart = 1.0,
            gainEnd = 0.001
        )

        GameSound.GAME_OVER -> ToneSpec(
            durationSeconds = 0.5,
            waveform = Waveform.TRIANGLE,
            // 440 at 0 s, 554 at +0.12 s, 659 at +0.24 s: three hard steps, an ascending arpeggio.
            frequencyAt = { progress ->
                when {
                    progress < 0.12 / 0.5 -> 440.0
                    progress < 0.24 / 0.5 -> 554.0
                    else -> 659.0
                }
            },
            gainStart = 1.0,
            gainEnd = 0.001
        )
    }

    /** `exponentialRampToValueAtTime` equivalent: start * (end / start) ^ progress. */
    private fun exponential(start: Double, end: Double, progress: Double): Double =
        start * Math.pow(end / start, progress.coerceIn(0.0, 1.0))

    private fun waveform(kind: Waveform, phase: Double): Double = when (kind) {
        Waveform.SINE -> sin(phase)
        Waveform.TRIANGLE -> {
            val t = cycle(phase)
            4.0 * t - 1.0
        }

        Waveform.SAWTOOTH -> {
            val t = cycle(phase)
            2.0 * t - 1.0
        }
    }

    /** Phase mapped to 0.0..1.0 within one cycle, handling negative accumulated phase. */
    private fun cycle(phase: Double): Double {
        val t = (phase / (2.0 * PI)) % 1.0
        return if (t < 0.0) t + 1.0 else t
    }

    private companion object {
        /** Keeps every effect clear of the clipping threshold. */
        const val PEAK = 0.85
    }
}
