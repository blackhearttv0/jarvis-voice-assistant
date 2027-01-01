package com.jarvis.assistant.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import com.jarvis.assistant.R

object ChimePlayer {
    fun playWake(context: Context) = playRaw(context, R.raw.sfx_wake)
    fun playOpen(context: Context) = playRaw(context, R.raw.sfx_open)
    fun playAgent(context: Context) = playRaw(context, R.raw.sfx_agent)
    fun playDone(context: Context) = playRaw(context, R.raw.sfx_done)
    fun playTick(context: Context) = playRaw(context, R.raw.sfx_tick)
    fun playError(context: Context) = playRaw(context, R.raw.sfx_error)
    fun playShutdown(context: Context) = playRaw(context, R.raw.sfx_shutdown)

    private fun playRaw(context: Context, resId: Int) {
        try {
            val mp = MediaPlayer.create(context.applicationContext, resId) ?: return
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            mp.setOnCompletionListener { player ->
                try {
                    player.release()
                } catch (_: Exception) {
                }
            }
            mp.start()
        } catch (_: Exception) {
        }
    }
}
