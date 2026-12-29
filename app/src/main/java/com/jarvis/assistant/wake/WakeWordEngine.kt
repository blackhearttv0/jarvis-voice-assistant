package com.jarvis.assistant.wake

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.google.gson.JsonParser
import org.vosk.Model
import org.vosk.Recognizer
import kotlin.concurrent.thread

class WakeWordEngine(
    private val model: Model,
    private val onWake: () -> Unit
) {
    companion object {
        val WAKE_PHRASES = setOf("hey jarvis", "ok jarvis", "jarvis")
        private const val GRAMMAR = "[\"hey jarvis\",\"ok jarvis\",\"jarvis\",\"[unk]\"]"
    }

    @Volatile
    private var running = false
    private var workerThread: Thread? = null
    private var audioRecord: AudioRecord? = null
    private var recognizer: Recognizer? = null

    @SuppressLint("MissingPermission")
    @Synchronized
    fun start() {
        if (running) return
        val sampleRate = 16000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(4096)

        var rec = createRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sampleRate, minBuf)
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            rec = createRecord(MediaRecorder.AudioSource.MIC, sampleRate, minBuf)
        }
        if (rec == null || rec.state != AudioRecord.STATE_INITIALIZED) {
            rec?.release()
            return
        }

        val voskRec = try {
            Recognizer(model, 16000f, GRAMMAR)
        } catch (_: Exception) {
            rec.release()
            return
        }

        try {
            rec.startRecording()
        } catch (_: Exception) {
            voskRec.close()
            rec.release()
            return
        }

        audioRecord = rec
        recognizer = voskRec
        running = true

        workerThread = thread(start = true, name = "JarvisWakeThread") {
            val buf = ShortArray(2048)
            while (running) {
                val read = rec.read(buf, 0, buf.size)
                if (read > 0 && running) {
                    if (voskRec.acceptWaveForm(buf, read)) {
                        val json = voskRec.result
                        val text = extractText(json)
                        if (text in WAKE_PHRASES) {
                            running = false
                            onWake()
                            break
                        }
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

    private fun extractText(json: String): String {
        return try {
            JsonParser.parseString(json).asJsonObject.get("text")?.asString?.trim()?.lowercase() ?: ""
        } catch (_: Exception) {
            ""
        }
    }

    @Synchronized
    fun stopSync() {
        running = false
        try {
            workerThread?.join(350)
        } catch (_: InterruptedException) {
        }
        workerThread = null
        try {
            audioRecord?.stop()
        } catch (_: Exception) {
        }
        audioRecord?.release()
        audioRecord = null
        try {
            recognizer?.close()
        } catch (_: Exception) {
        }
        recognizer = null
    }
}
