package com.example.feedback

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class FeedbackManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var volumePercent: Int = 80

    @Volatile
    var vibrationEnabled: Boolean = true

    private val sampleRate = 22050

    private enum class Sfx {
        TAP,
        PREVIEW_TICK,
        YOUR_TURN,
        REACTION_POP,
        LUDO_ROLL,
        LUDO_HOP,
        LUDO_CUT,
        LUDO_HOME,
        SHOLO_SLIDE,
        SHOLO_CAPTURE,
        CARROM_STRIKER,
        CARROM_POCKET,
        CHESS_CLICK,
        CHESS_CAPTURE,
        CHESS_CHECK,
        DOTS_SNAP,
        DOTS_BOX,
        TTT_POP,
        WIN,
        DRAW,
    }

    @Volatile
    private var bank: Map<Sfx, ShortArray> = emptyMap()

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    init {
        scope.launch {
            bank = buildBank()
        }
    }

    private fun effectiveGain(): Float {
        if (!soundEnabled) return 0f
        return (volumePercent.coerceIn(0, 100) / 100f)
    }

    fun playTap() {
        playSfx(Sfx.TAP)
        vibrate(durationMs = 14, amplitude = 82)
    }

    fun playPreviewTick() {
        playSfx(Sfx.PREVIEW_TICK)
    }

    fun playBlockedTick() {
        vibrate(durationMs = 12, amplitude = 48)
    }

    fun playMove() {
        playSfx(Sfx.SHOLO_SLIDE)
        vibrate(durationMs = 20, amplitude = 110)
    }

    fun playYourTurn() {
        playSfx(Sfx.YOUR_TURN)
        vibratePattern(longArrayOf(0, 26, 55, 34))
    }

    fun playReactionPop() {
        playSfx(Sfx.REACTION_POP)
        vibrate(durationMs = 16, amplitude = 72)
    }

    fun playBoxClaimed() {
        playSfx(Sfx.DOTS_BOX)
        vibrate(durationMs = 34, amplitude = 165)
    }

    fun playDotsSnap() {
        playSfx(Sfx.DOTS_SNAP)
        vibrate(durationMs = 14, amplitude = 80)
    }

    fun playTttPop() {
        playSfx(Sfx.TTT_POP)
        vibrate(durationMs = 18, amplitude = 95)
    }

    fun playUndo() {
        playSfx(Sfx.TAP)
        vibrate(durationMs = 16, amplitude = 78)
    }

    fun playWin() {
        playSfx(Sfx.WIN)
        vibratePattern(longArrayOf(0, 38, 55, 55, 55, 105))
    }

    fun playDraw() {
        playSfx(Sfx.DRAW)
        vibratePattern(longArrayOf(0, 28, 70, 28))
    }

    fun playWoodTick() {
        playSfx(Sfx.LUDO_HOP)
        vibrate(durationMs = 8, amplitude = 48)
    }

    fun playDiceSettle() {
        playSfx(Sfx.LUDO_ROLL)
        vibrate(durationMs = 14, amplitude = 85)
    }

    fun playLudoRoll() {
        playSfx(Sfx.LUDO_ROLL)
        vibrate(durationMs = 18, amplitude = 90)
    }

    fun playLudoHop() {
        playSfx(Sfx.LUDO_HOP)
        vibrate(durationMs = 10, amplitude = 55)
    }

    fun playLudoCut() {
        playSfx(Sfx.LUDO_CUT)
        vibratePattern(longArrayOf(0, 24, 40, 38))
    }

    fun playLudoHome() {
        playSfx(Sfx.LUDO_HOME)
        vibratePattern(longArrayOf(0, 20, 35, 32))
    }

    fun playSholoSlide() {
        playSfx(Sfx.SHOLO_SLIDE)
        vibrate(durationMs = 14, amplitude = 72)
    }

    fun playSholoCapture() {
        playSfx(Sfx.SHOLO_CAPTURE)
        vibrate(durationMs = 22, amplitude = 120)
    }

    fun playCaptureJump() {
        playSfx(Sfx.SHOLO_CAPTURE)
        vibrate(durationMs = 20, amplitude = 115)
    }

    fun playChessClick() {
        playSfx(Sfx.CHESS_CLICK)
        vibrate(durationMs = 14, amplitude = 76)
    }

    fun playChessCapture() {
        playSfx(Sfx.CHESS_CAPTURE)
        vibrate(durationMs = 22, amplitude = 125)
    }

    fun playChessCheck() {
        playSfx(Sfx.CHESS_CHECK)
        vibratePattern(longArrayOf(0, 22, 48, 36))
    }

    fun playCarromStriker() {
        playSfx(Sfx.CARROM_STRIKER)
        vibrate(durationMs = 20, amplitude = 115)
    }

    fun playCarromClink(intensity: Float = 0.6f) {
        val clamped = intensity.coerceIn(0.15f, 1.0f)
        val master = effectiveGain()
        if (master > 0f) {
            scope.launch {
                val samples = synthTone(
                    freqHz = 720.0 + clamped * 290.0,
                    durationMs = 36,
                    decay = 88.0,
                    gain = (0.14f + clamped * 0.24f),
                    harmonic = 0.35,
                )
                playPcmScaled(samples, master)
            }
        }
        if (clamped >= 0.45f) {
            vibrate(
                durationMs = (10 + (clamped * 12).toInt()).toLong(),
                amplitude = (45 + (clamped * 85).toInt()),
            )
        }
    }

    fun playCarromPocket() {
        playSfx(Sfx.CARROM_POCKET)
        vibrate(durationMs = 28, amplitude = 155)
    }

    private fun playSfx(sfx: Sfx) {
        val master = effectiveGain()
        if (master <= 0f) return
        scope.launch {
            val cached = bank[sfx] ?: buildBank().also { bank = it }[sfx] ?: return@launch
            playPcmScaled(cached, master)
        }
    }

    private fun vibrate(durationMs: Long, amplitude: Int) {
        if (!vibrationEnabled) return
        scope.launch {
            runCatching {
                val v = vibrator ?: return@runCatching
                if (!v.hasVibrator()) return@runCatching
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(durationMs)
                }
            }
        }
    }

    private fun vibratePattern(timings: LongArray) {
        if (!vibrationEnabled) return
        scope.launch {
            runCatching {
                val v = vibrator ?: return@runCatching
                if (!v.hasVibrator()) return@runCatching
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(timings, -1))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(timings, -1)
                }
            }
        }
    }

    private fun buildBank(): Map<Sfx, ShortArray> = mapOf(
        Sfx.TAP to synthTone(560.0, 38, 52.0, 0.24f, 0.20),
        Sfx.PREVIEW_TICK to synthTone(640.0, 44, 42.0, 0.30f, 0.22),
        Sfx.YOUR_TURN to concat(
            synthTone(587.33, 85, 22.0, 0.34f, 0.25), // D5
            silence(28),
            synthTone(880.0, 145, 13.0, 0.36f, 0.22), // A5
        ),
        Sfx.REACTION_POP to concat(
            synthPitchSweep(420.0, 740.0, 58, 30.0, 0.28f),
        ),
        Sfx.LUDO_ROLL to concat(
            synthNoiseBurst(26, 0.22f),
            silence(22),
            synthTone(340.0, 32, 68.0, 0.26f, 0.30),
            silence(18),
            synthTone(290.0, 44, 52.0, 0.30f, 0.25),
        ),
        Sfx.LUDO_HOP to synthPitchSweep(380.0, 520.0, 32, 72.0, 0.24f),
        Sfx.LUDO_CUT to concat(
            synthPitchSweep(520.0, 190.0, 88, 22.0, 0.34f),
            silence(12),
            synthNoiseBurst(24, 0.20f),
        ),
        Sfx.LUDO_HOME to concat(
            synthTone(523.25, 65, 24.0, 0.30f, 0.20),
            synthTone(659.25, 65, 24.0, 0.32f, 0.20),
            synthTone(783.99, 130, 14.0, 0.38f, 0.25),
        ),
        Sfx.SHOLO_SLIDE to concat(
            synthNoiseBurst(18, 0.14f),
            synthTone(240.0, 52, 46.0, 0.30f, 0.32),
        ),
        Sfx.SHOLO_CAPTURE to concat(
            synthTone(255.0, 46, 52.0, 0.32f, 0.30),
            silence(16),
            synthTone(490.0, 46, 48.0, 0.28f, 0.25),
        ),
        Sfx.CARROM_STRIKER to concat(
            synthNoiseBurst(16, 0.26f),
            synthPitchSweep(320.0, 180.0, 42, 60.0, 0.36f),
        ),
        Sfx.CARROM_POCKET to concat(
            synthPitchSweep(280.0, 120.0, 75, 26.0, 0.36f),
            silence(10),
            synthTone(640.0, 95, 20.0, 0.30f, 0.28),
        ),
        Sfx.CHESS_CLICK to concat(
            synthNoiseBurst(12, 0.20f),
            synthTone(195.0, 38, 65.0, 0.34f, 0.40),
        ),
        Sfx.CHESS_CAPTURE to concat(
            synthNoiseBurst(18, 0.28f),
            synthTone(165.0, 48, 52.0, 0.40f, 0.42),
            silence(8),
            synthTone(340.0, 28, 70.0, 0.24f, 0.30),
        ),
        Sfx.CHESS_CHECK to concat(
            synthTone(660.0, 72, 26.0, 0.32f, 0.32),
            silence(20),
            synthTone(880.0, 110, 18.0, 0.34f, 0.28),
        ),
        Sfx.DOTS_SNAP to synthPitchSweep(620.0, 420.0, 34, 76.0, 0.28f),
        Sfx.DOTS_BOX to concat(
            synthTone(523.25, 78, 20.0, 0.34f, 0.22),
            synthTone(659.25, 78, 20.0, 0.34f, 0.22),
            synthTone(783.99, 125, 14.0, 0.38f, 0.24),
        ),
        Sfx.TTT_POP to synthPitchSweep(460.0, 620.0, 46, 48.0, 0.30f),
        Sfx.WIN to concat(
            synthTone(523.25, 105, 14.0, 0.36f, 0.25),
            synthTone(659.25, 105, 14.0, 0.36f, 0.25),
            synthTone(783.99, 105, 14.0, 0.38f, 0.25),
            synthTone(1046.50, 220, 8.0, 0.40f, 0.20),
        ),
        Sfx.DRAW to concat(
            synthTone(440.0, 110, 15.0, 0.30f, 0.20),
            silence(30),
            synthTone(392.0, 160, 12.0, 0.28f, 0.20),
        ),
    )

    private fun synthTone(
        freqHz: Double,
        durationMs: Int,
        decay: Double,
        gain: Float,
        harmonic: Double = 0.25,
    ): ShortArray {
        val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-decay * t) * (1.0 - exp(-260.0 * t))
            val wave = sin(2.0 * PI * freqHz * t) + harmonic * sin(4.0 * PI * freqHz * t)
            out[i] = (wave * env * gain).coerceIn(-1.0, 1.0).let { (it * Short.MAX_VALUE).toInt().toShort() }
        }
        return out
    }

    private fun synthPitchSweep(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        decay: Double,
        gain: Float,
    ): ShortArray {
        val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val frac = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * frac
            val t = i.toDouble() / sampleRate
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-decay * t) * (1.0 - exp(-280.0 * t))
            val wave = sin(phase) + 0.22 * sin(2.0 * phase)
            out[i] = (wave * env * gain).coerceIn(-1.0, 1.0).let { (it * Short.MAX_VALUE).toInt().toShort() }
        }
        return out
    }

    private fun synthNoiseBurst(durationMs: Int, gain: Float): ShortArray {
        val count = ((sampleRate * durationMs) / 1000).coerceAtLeast(1)
        val out = ShortArray(count)
        val rng = Random(42)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val env = exp(-90.0 * t)
            val n = rng.nextDouble(-1.0, 1.0)
            out[i] = (n * env * gain).coerceIn(-1.0, 1.0).let { (it * Short.MAX_VALUE).toInt().toShort() }
        }
        return out
    }

    private fun silence(durationMs: Int): ShortArray =
        ShortArray(((sampleRate * durationMs) / 1000).coerceAtLeast(1))

    private fun concat(vararg chunks: ShortArray): ShortArray {
        val total = chunks.sumOf { it.size }
        val out = ShortArray(total)
        var offset = 0
        for (chunk in chunks) {
            chunk.copyInto(out, offset)
            offset += chunk.size
        }
        return out
    }

    private fun playPcmScaled(source: ShortArray, masterGain: Float) {
        if (source.isEmpty() || masterGain <= 0.001f) return
        val scaled = if (masterGain >= 0.999f) {
            source
        } else {
            ShortArray(source.size) { i ->
                (source[i] * masterGain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        val durationMs = (scaled.size * 1000L) / sampleRate
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(scaled.size * 2)
                .build()
            track.write(scaled, 0, scaled.size)
            track.play()
            Thread.sleep(durationMs + 28L)
            track.stop()
            track.release()
        }
    }
}
