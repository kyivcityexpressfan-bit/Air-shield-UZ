package com.example.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

class TacticalSoundEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Volatile
    var isMuted: Boolean = false

    fun playShot(isMissileDefense: Boolean) {
        if (isMuted) return
        val startHz = if (isMissileDefense) 960.0 else 640.0
        val endHz = if (isMissileDefense) 320.0 else 210.0
        playTone(startHz = startHz, endHz = endHz, durationMs = 110, volume = 0.24, squareMix = 0.35)
    }

    fun playExplosion(isHit: Boolean) {
        if (isMuted) return
        if (isHit) {
            playTone(startHz = 155.0, endHz = 42.0, durationMs = 280, volume = 0.42, noiseMix = 0.65)
        } else {
            playTone(startHz = 280.0, endHz = 75.0, durationMs = 170, volume = 0.28, noiseMix = 0.45)
        }
    }

    fun playAlert(isRed: Boolean) {
        if (isMuted) return
        if (isRed) {
            playTone(startHz = 780.0, endHz = 520.0, durationMs = 190, volume = 0.26, squareMix = 0.4)
        } else {
            playTone(startHz = 520.0, endHz = 660.0, durationMs = 140, volume = 0.20, squareMix = 0.15)
        }
    }

    fun playTrainCommand(isStop: Boolean) {
        if (isMuted) return
        if (isStop) {
            playTone(startHz = 440.0, endHz = 280.0, durationMs = 95, volume = 0.18, squareMix = 0.1)
        } else {
            playTone(startHz = 360.0, endHz = 540.0, durationMs = 95, volume = 0.18, squareMix = 0.1)
        }
    }

    fun playCoin() {
        if (isMuted) return
        playTone(startHz = 880.0, endHz = 1320.0, durationMs = 130, volume = 0.22, squareMix = 0.05)
    }

    private fun playTone(
        startHz: Double,
        endHz: Double,
        durationMs: Int,
        volume: Double,
        squareMix: Double = 0.0,
        noiseMix: Double = 0.0,
    ) {
        scope.launch {
            runCatching {
                val sampleRate = 22050
                val count = (sampleRate * durationMs) / 1000
                if (count <= 0) return@runCatching
                val samples = ShortArray(count)
                var phase = 0.0
                var seed = 1337
                for (i in 0 until count) {
                    val t = i.toDouble() / count
                    val freq = startHz + (endHz - startHz) * t
                    phase += 2.0 * PI * freq / sampleRate
                    val sine = sin(phase)
                    val square = if (sine >= 0.0) 1.0 else -1.0
                    seed = (seed * 1103515245 + 12345) and 0x7fffffff
                    val noise = (seed / 1073741823.5) - 1.0
                    val env = exp(-t * 4.2) * (1.0 - t * 0.25)
                    val mixed = sine * (1.0 - squareMix - noiseMix) + square * squareMix + noise * noiseMix
                    val v = (mixed * env * volume * Short.MAX_VALUE).toInt()
                        .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    samples[i] = v.toShort()
                }
                val minBuf = AudioTrack.getMinBufferSize(
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(count * 2)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(maxOf(minBuf, count * 2))
                    .build()

                track.write(samples, 0, count)
                track.play()
                kotlinx.coroutines.delay(durationMs.toLong() + 60L)
                track.stop()
                track.release()
            }
        }
    }
}
