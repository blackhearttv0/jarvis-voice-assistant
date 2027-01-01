package com.jarvis.assistant.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

object ZyronSoundEngine {
    enum class Sfx {
        CORE_WAKE,
        GLASS_TAP,
        MIC_OPEN,
        MIC_CLOSE,
        AGENT_STEP,
        VERIFIED,
        GUARDIAN_PROMPT,
        STOP_ABORT
    }

    @Volatile
    var isEnabled: Boolean = true

    @Volatile
    var isAiSpeaking: Boolean = false

    private val scope = CoroutineScope(Dispatchers.Default)

    fun play(context: Context, sfx: Sfx) {
        if (!isEnabled || isAiSpeaking) return
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        if (am.mode == AudioManager.MODE_IN_CALL) return

        scope.launch {
            val sampleRate = 24000
            val pcm = when (sfx) {
                Sfx.CORE_WAKE -> sweep(sampleRate, 180, 440.0, 880.0, 2600.0)
                Sfx.GLASS_TAP -> tone(sampleRate, 35, 1320.0, 1800.0)
                Sfx.MIC_OPEN -> twoTone(sampleRate, 60, 587.33, 880.0, 2400.0)
                Sfx.MIC_CLOSE -> twoTone(sampleRate, 55, 783.99, 440.0, 2000.0)
                Sfx.AGENT_STEP -> tone(sampleRate, 45, 740.0, 1500.0)
                Sfx.VERIFIED -> twoTone(sampleRate, 110, 659.25, 987.77, 2500.0)
                Sfx.GUARDIAN_PROMPT -> twoTone(sampleRate, 90, 523.25, 523.25, 2200.0)
                Sfx.STOP_ABORT -> sweep(sampleRate, 160, 720.0, 240.0, 2400.0)
            }
            playBuffer(sampleRate, pcm)
        }
    }

    private fun tone(sr: Int, ms: Int, freq: Double, amp: Double): ShortArray {
        val n = sr * ms / 1000
        return ShortArray(n) { i ->
            val env = sin(PI * i / n)
            (sin(2.0 * PI * freq * i / sr) * amp * env).toInt().toShort()
        }
    }

    private fun twoTone(sr: Int, eachMs: Int, f1: Double, f2: Double, amp: Double): ShortArray {
        val n1 = sr * eachMs / 1000
        val out = ShortArray(n1 * 2)
        for (i in 0 until n1) {
            val env = sin(PI * i / n1)
            out[i] = (sin(2.0 * PI * f1 * i / sr) * amp * env).toInt().toShort()
            out[n1 + i] = (sin(2.0 * PI * f2 * i / sr) * amp * env).toInt().toShort()
        }
        return out
    }

    private fun sweep(sr: Int, ms: Int, fStart: Double, fEnd: Double, amp: Double): ShortArray {
        val n = sr * ms / 1000
        return ShortArray(n) { i ->
            val t = i.toDouble() / n
            val freq = fStart + (fEnd - fStart) * t
            val env = sin(PI * t)
            (sin(2.0 * PI * freq * i / sr) * amp * env).toInt().toShort()
        }
    }

    private fun playBuffer(sr: Int, pcm: ShortArray) {
        try {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val format = AudioFormat.Builder()
                .setSampleRate(sr)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .build()
            val track = AudioTrack.Builder()
                .setAudioAttributes(attrs)
                .setAudioFormat(format)
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track.write(pcm, 0, pcm.size)
            track.play()
            Thread.sleep((pcm.size * 1000L / sr) + 20L)
            track.stop()
            track.release()
        } catch (_: Exception) {
        }
    }
}
