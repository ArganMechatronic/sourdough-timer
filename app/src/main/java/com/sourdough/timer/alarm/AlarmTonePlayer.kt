package com.sourdough.timer.alarm

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

object AlarmTonePlayer {

    private const val SAMPLE_RATE = 44100

    fun playTestChime(isFinal: Boolean = false) {
        thread(name = "SourdoughTestChime", isDaemon = true) {
            playChimeSync(isFinal)
        }
    }

    fun playChimeSync(isFinal: Boolean) {
        val notes = if (isFinal) {
            doubleArrayOf(523.25, 659.25, 783.99, 1046.5, 783.99, 1046.5)
        } else {
            doubleArrayOf(659.25, 880.0, 1046.5)
        }
        val spacingSec = if (isFinal) 0.16 else 0.18
        val noteDurationSec = 0.52
        val totalDurationSec = (notes.size - 1) * spacingSec + noteDurationSec + 0.05
        val totalSamples = (totalDurationSec * SAMPLE_RATE).toInt()
        val mix = DoubleArray(totalSamples)

        for ((index, freq) in notes.withIndex()) {
            val startSample = (index * spacingSec * SAMPLE_RATE).toInt()
            val noteSamples = (noteDurationSec * SAMPLE_RATE).toInt()
            for (i in 0 until noteSamples) {
                val sampleIdx = startSample + i
                if (sampleIdx >= totalSamples) break
                val t = i.toDouble() / SAMPLE_RATE
                val attack = (t / 0.015).coerceAtMost(1.0)
                val decay = exp(-6.5 * t)
                val env = attack * decay
                // Warm bell-like triangle + fundamental harmonic
                val fundamental = sin(2.0 * PI * freq * t)
                val harmonic = 0.25 * sin(2.0 * PI * (freq * 2.0) * t)
                mix[sampleIdx] += (fundamental + harmonic) * env * 0.35
            }
        }

        val pcm = ShortArray(totalSamples) { idx ->
            val clamped = mix[idx].coerceIn(-1.0, 1.0)
            (clamped * Short.MAX_VALUE).toInt().toShort()
        }

        val bufferSizeBytes = pcm.size * 2
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(SAMPLE_RATE)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        var track: AudioTrack? = null
        try {
            track = AudioTrack.Builder()
                .setAudioAttributes(audioAttributes)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(bufferSizeBytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((totalDurationSec * 1000).toLong() + 80L)
        } catch (_: Exception) {
            // Ignore audio errors on devices without audio output
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Exception) {
            }
        }
    }
}
