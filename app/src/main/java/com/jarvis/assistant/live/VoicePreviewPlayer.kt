package com.jarvis.assistant.live

import android.content.Context
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.jarvis.assistant.audio.AudioSessionRouter
import com.jarvis.assistant.audio.PcmPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class VoicePreviewPlayer(private val context: Context) {
    private var client: GeminiLiveClient? = null
    private var player: PcmPlayer? = null
    private var router: AudioSessionRouter? = null

    fun preview(apiKey: String, voiceName: String, onDone: (Boolean) -> Unit) {
        stop()
        if (apiKey.isBlank()) {
            onDone(false)
            return
        }
        val audioRouter = AudioSessionRouter(context).also { it.startSession() }
        val pcmPlayer = PcmPlayer {}.also { it.start() }
        router = audioRouter
        player = pcmPlayer

        var liveClient: GeminiLiveClient? = null
        liveClient = GeminiLiveClient(
            apiKey = apiKey,
            voiceName = voiceName,
            systemInstruction = "You are Jarvis. Speak naturally.",
            toolDeclarations = JsonArray(),
            listener = object : GeminiLiveClient.Listener {
                override fun onSetupComplete() {
                    liveClient?.sendUserText("Say only: Hi, this is my new voice.")
                }

                override fun onAudioChunk(pcm24k: ByteArray) {
                    pcmPlayer.enqueue(pcm24k)
                }

                override fun onInterrupted() {}

                override fun onTurnComplete() {
                    CoroutineScope(Dispatchers.Main).launch {
                        while (!pcmPlayer.isIdle()) {
                            delay(80)
                        }
                        delay(200)
                        stop()
                        onDone(true)
                    }
                }

                override fun onToolCall(id: String, name: String, args: JsonObject) {}
                override fun onGoAway() {}
                override fun onError(message: String) {
                    stop()
                    onDone(false)
                }

                override fun onClosed(code: Int, reason: String) {}
            }
        )
        client = liveClient
        liveClient.connect()
    }

    fun stop() {
        client?.close()
        client = null
        player?.stop()
        player = null
        router?.stopSession()
        router = null
    }
}
