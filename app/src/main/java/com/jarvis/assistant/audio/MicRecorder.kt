package com.jarvis.assistant.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Process
import kotlin.concurrent.thread
import kotlin.math.sqrt

class MicRecorder(
    private val onPcmChunk: (ByteArray, Float) -> Unit,
    private val onBossSample: ((ShortArray) -> Unit)? = null,
    private val onError: (String) -> Unit
) {
    @Volatile
    private var running = false

    @Volatile
    var isMuted = false
    private var recordThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null

    @SuppressLint("MissingPermission")
    fun start() {
        if (running) return
        val sampleRate = 16000
        val chunkBytes = 640 // 20 ms at 16 kHz mono 16-bit
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(chunkBytes * 4)

        var rec = createRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, sampleRate, minBuf)
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            rec = createRecord(MediaRecorder.AudioSource.MIC, sampleRate, minBuf)
        }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            onError("mic unavailable")
            return
        }

        try {
            rec.startRecording()
            if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                rec.release()
                onError("mic failed to start")
                return
            }
        } catch (e: Exception) {
            rec.release()
            onError("mic error")
            return
        }

        if (AcousticEchoCanceler.isAvailable()) {
            aec = AcousticEchoCanceler.create(rec.audioSessionId)?.apply { enabled = true }
        }
        if (NoiseSuppressor.isAvailable()) {
            ns = NoiseSuppressor.create(rec.audioSessionId)?.apply { enabled = true }
        }

        audioRecord = rec
        running = true
        val muteUntilMs = System.currentTimeMillis() + 180L

        recordThread = thread(start = true, name = "JarvisMicThread") {
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val buffer = ByteArray(chunkBytes)
            val bossBuf = ShortArray(1600)
            var bossOffset = 0
            var bossChecked = false

            while (running) {
                val read = rec.read(buffer, 0, buffer.size)
                if (read > 0) {
                    val level = computeLevel(buffer, read)
                    if (!bossChecked && onBossSample != null) {
                        val samples = read / 2
                        for (i in 0 until samples) {
                            if (bossOffset < bossBuf.size) {
                                val lo = buffer[i * 2].toInt() and 0xFF
                                val hi = buffer[i * 2 + 1].toInt()
                                bossBuf[bossOffset++] = ((hi shl 8) or lo).toShort()
                            }
                        }
                        if (bossOffset >= bossBuf.size) {
                            bossChecked = true
                            onBossSample.invoke(bossBuf)
                        }
                    }
                    if (!isMuted && System.currentTimeMillis() >= muteUntilMs) {
                        onPcmChunk(buffer.copyOf(read), level)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun createRecord(source: Int, sampleRate: Int, bufSize: Int): AudioRecord? {
        return try {
            AudioRecord(
                source,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufSize
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun computeLevel(bytes: ByteArray, len: Int): Float {
        var sum = 0.0
        val count = len / 2
        if (count == 0) return 0f
        for (i in 0 until count) {
            val lo = bytes[i * 2].toInt() and 0xFF
            val hi = bytes[i * 2 + 1].toInt()
            val sample = ((hi shl 8) or lo).toShort().toDouble()
            sum += sample * sample
        }
        val rms = sqrt(sum / count)
        return (rms / 9000.0).toFloat().coerceIn(0f, 1f)
    }

    fun stop() {
        running = false
        try {
            recordThread?.join(300)
        } catch (_: InterruptedException) {
        }
        recordThread = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        aec?.release()
        aec = null
        ns?.release()
        ns = null
        audioRecord?.release()
        audioRecord = null
    }
}
