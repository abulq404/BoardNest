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

class FeedbackManager(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var vibrationEnabled: Boolean = true

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            appContext.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun playTap() {
        if (soundEnabled) {
            scope.launch { playTone(freqHz = 520.0, durationMs = 45, decay = 40.0, gain = 0.25f) }
        }
        vibrate(durationMs = 16, amplitude = 90)
    }

    fun playBlockedTick() {
        vibrate(durationMs = 12, amplitude = 48)
    }

    fun playMove() {
        if (soundEnabled) {
            scope.launch { playTone(freqHz = 360.0, durationMs = 65, decay = 26.0, gain = 0.35f) }
        }
        vibrate(durationMs = 22, amplitude = 120)
    }

    fun playBoxClaimed() {
        if (soundEnabled) {
            scope.launch {
                playTone(freqHz = 523.25, durationMs = 95, decay = 18.0, gain = 0.4f)
                playTone(freqHz = 783.99, durationMs = 130, decay = 14.0, gain = 0.38f)
            }
        }
        vibrate(durationMs = 36, amplitude = 175)
    }

    fun playUndo() {
        if (soundEnabled) {
            scope.launch { playTone(freqHz = 280.0, durationMs = 80, decay = 24.0, gain = 0.28f) }
        }
        vibrate(durationMs = 18, amplitude = 85)
    }

    fun playWin() {
        if (soundEnabled) {
            scope.launch {
                playTone(freqHz = 523.25, durationMs = 110, decay = 14.0, gain = 0.38f)
                playTone(freqHz = 659.25, durationMs = 110, decay = 14.0, gain = 0.38f)
                playTone(freqHz = 783.99, durationMs = 180, decay = 9.0, gain = 0.42f)
            }
        }
        vibratePattern(longArrayOf(0, 40, 60, 60, 60, 110))
    }

    fun playWoodTick() {
        if (soundEnabled) {
            scope.launch { playTone(freqHz = 430.0, durationMs = 28, decay = 95.0, gain = 0.20f) }
        }
        vibrate(durationMs = 8, amplitude = 48)
    }

    fun playDiceSettle() {
        if (soundEnabled) {
            scope.launch { playTone(freqHz = 310.0, durationMs = 48, decay = 55.0, gain = 0.28f) }
        }
        vibrate(durationMs = 14, amplitude = 85)
    }

    fun playCaptureJump() {
        if (soundEnabled) {
            scope.launch {
                playTone(freqHz = 260.0, durationMs = 52, decay = 48.0, gain = 0.30f)
                playTone(freqHz = 480.0, durationMs = 42, decay = 55.0, gain = 0.24f)
            }
        }
        vibrate(durationMs = 20, amplitude = 115)
    }

    fun playCarromClink(intensity: Float = 0.6f) {
        val clamped = intensity.coerceIn(0.15f, 1.0f)
        if (soundEnabled) {
            scope.launch {
                playTone(
                    freqHz = 680.0 + clamped * 260.0,
                    durationMs = 34,
                    decay = 85.0,
                    gain = 0.12f + clamped * 0.22f,
                )
            }
        }
        if (clamped >= 0.45f) {
            vibrate(durationMs = (10 + (clamped * 12).toInt()).toLong(), amplitude = (45 + (clamped * 85).toInt()))
        }
    }

    fun playCarromPocket() {
        if (soundEnabled) {
            scope.launch {
                playTone(freqHz = 220.0, durationMs = 80, decay = 28.0, gain = 0.34f)
                playTone(freqHz = 620.0, durationMs = 90, decay = 22.0, gain = 0.32f)
            }
        }
        vibrate(durationMs = 28, amplitude = 155)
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

    private fun playTone(freqHz: Double, durationMs: Int, decay: Double, gain: Float) {
        val sampleRate = 22050
        val count = (sampleRate * durationMs) / 1000
        if (count <= 0) return
        val buffer = ShortArray(count)
        for (i in 0 until count) {
            val t = i.toDouble() / sampleRate
            val envelope = exp(-decay * t) * (1.0 - exp(-220.0 * t))
            val sample = (sin(2.0 * PI * freqHz * t) + 0.25 * sin(4.0 * PI * freqHz * t)) * envelope * gain
            buffer[i] = (sample.coerceIn(-1.0, 1.0) * Short.MAX_VALUE).toInt().toShort()
        }
        runCatching {
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setSampleRate(sampleRate)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(buffer.size * 2)
                .build()
            track.write(buffer, 0, buffer.size)
            track.play()
            Thread.sleep(durationMs.toLong() + 30L)
            track.stop()
            track.release()
        }
    }
}
