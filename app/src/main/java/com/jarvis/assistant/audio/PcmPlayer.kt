package com.jarvis.assistant.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.Process
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread
import kotlin.math.sqrt

class PcmPlayer(
    private val onLevel: (Float) -> Unit
) {
    private data class Chunk(val gen: Int, val data: ByteArray)

    private val queue = LinkedBlockingQueue<Chunk>()
    private val generation = AtomicInteger(0)

    @Volatile
    private var running = false
    private var playThread: Thread? = null
    private var track: AudioTrack? = null

    fun start() {
        if (running) return
        val sampleRate = 24000
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4800)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()

        val format = AudioFormat.Builder()
            .setSampleRate(sampleRate)
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
            .build()

        val builder = AudioTrack.Builder()
            .setAudioAttributes(attrs)
            .setAudioFormat(format)
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)

        if (Build.VERSION.SDK_INT >= 26) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }

        val audioTrack = builder.build()
        audioTrack.play()
        track = audioTrack
        running = true

        playThread = thread(start = true, name = "JarvisPcmPlayThread") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            while (running) {
                val chunk = try {
                    queue.take()
                } catch (_: InterruptedException) {
                    break
                }
                if (!running) break
                if (chunk.gen != generation.get()) continue
                if (chunk.data.isEmpty()) continue
                onLevel(computeLevel(chunk.data))
                audioTrack.write(chunk.data, 0, chunk.data.size)
            }
        }
    }

    fun enqueue(pcm24k: ByteArray) {
        if (!running || pcm24k.isEmpty()) return
        queue.offer(Chunk(generation.get(), pcm24k))
    }

    fun interrupt() {
        generation.incrementAndGet()
        queue.clear()
        onLevel(0f)
        try {
            track?.pause()
            track?.flush()
            track?.play()
        } catch (_: Exception) {
        }
    }

    fun isIdle(): Boolean = queue.isEmpty()

    private fun computeLevel(bytes: ByteArray): Float {
        var sum = 0.0
        val count = bytes.size / 2
        if (count == 0) return 0f
        for (i in 0 until count) {
            val lo = bytes[i * 2].toInt() and 0xFF
            val hi = bytes[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sum += sample * sample
        }
        return (sqrt(sum / count) / 9000.0).toFloat().coerceIn(0f, 1f)
    }

    fun stop() {
        running = false
        generation.incrementAndGet()
        queue.clear()
        playThread?.interrupt()
        try {
            playThread?.join(250)
        } catch (_: InterruptedException) {
        }
        playThread = null
        try {
            track?.pause()
            track?.flush()
            track?.release()
        } catch (_: Exception) {
        }
        track = null
        onLevel(0f)
    }
}
