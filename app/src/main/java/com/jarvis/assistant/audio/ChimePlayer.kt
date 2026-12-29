package com.jarvis.assistant.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlin.concurrent.thread
import kotlin.math.PI
import kotlin.math.sin

object ChimePlayer {
    fun playConnectChime() {
        thread(start = true, name = "JarvisChime") {
            val sampleRate = 24000
            val tone1Samples = (sampleRate * 0.065).toInt()
            val tone2Samples = (sampleRate * 0.085).toInt()
            val total = tone1Samples + tone2Samples
            val pcm = ShortArray(total)

            for (i in 0 until tone1Samples) {
                val env = sin(PI * i / tone1Samples)
                pcm[i] = (sin(2.0 * PI * 587.33 * i / sampleRate) * 2600.0 * env).toInt().toShort()
            }
            for (i in 0 until tone2Samples) {
                val env = sin(PI * i / tone2Samples)
                pcm[tone1Samples + i] = (sin(2.0 * PI * 880.0 * i / sampleRate) * 2800.0 * env).toInt().toShort()
            }

            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sampleRate)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()

            try {
                val track = AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(total * 2)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(pcm, 0, total)
                track.play()
                Thread.sleep(170)
                track.stop()
                track.release()
            } catch (_: Exception) {
            }
        }
    }
}
