package com.jarvis.assistant.live

import android.content.Context
import com.google.gson.JsonObject
import com.jarvis.assistant.audio.AudioSessionRouter
import com.jarvis.assistant.audio.BossVoiceVerifier
import com.jarvis.assistant.audio.ChimePlayer
import com.jarvis.assistant.audio.MicRecorder
import com.jarvis.assistant.audio.PcmPlayer
import com.jarvis.assistant.data.JarvisPreferences
import com.jarvis.assistant.service.JarvisForegroundService
import com.jarvis.assistant.service.JarvisOverlayManager
import com.jarvis.assistant.tools.ToolDeclarations
import com.jarvis.assistant.tools.ToolDispatcher
import com.jarvis.assistant.ui.orb.OrbState
import com.jarvis.assistant.ui.visual.VisualCardData
import com.jarvis.assistant.wake.VoskModelLoader
import com.jarvis.assistant.wake.WakeWordEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.vosk.Model

class JarvisController private constructor(
    private val context: Context,
    private val prefs: JarvisPreferences
) {
    companion object {
        @Volatile
        private var INSTANCE: JarvisController? = null

        fun getInstance(context: Context): JarvisController {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: JarvisController(
                    context.applicationContext,
                    JarvisPreferences(context.applicationContext)
                ).also { INSTANCE = it }
            }
        }
    }
    private val scope = CoroutineScope(Dispatchers.Main)

    private val _orbState = MutableStateFlow(OrbState.STANDBY)
    val orbState: StateFlow<OrbState> = _orbState

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel

    private val _statusText = MutableStateFlow(
        if (prefs.hasApiKey()) "standby" else "add your api key in settings"
    )
    val statusText: StateFlow<String> = _statusText

    private val _visualCard = MutableStateFlow<VisualCardData?>(null)
    val visualCard: StateFlow<VisualCardData?> = _visualCard

    private val _isMicMuted = MutableStateFlow(false)
    val isMicMuted: StateFlow<Boolean> = _isMicMuted

    private var voskModel: Model? = null
    private var wakeEngine: WakeWordEngine? = null
    private var liveClient: GeminiLiveClient? = null
    private var micRecorder: MicRecorder? = null
    private var pcmPlayer: PcmPlayer? = null
    private var audioRouter: AudioSessionRouter? = null
    private val overlayManager = JarvisOverlayManager(context)
    private var inactivityJob: Job? = null
    private var errorResetJob: Job? = null
    private var retryCount = 0
    private var sessionActive = false

    private val toolDispatcher = ToolDispatcher(
        context = context,
        onSetVoice = { newVoice ->
            prefs.voiceName = newVoice
            scope.launch {
                while (pcmPlayer?.isIdle() == false) {
                    delay(60)
                }
                if (sessionActive) {
                    endLiveSession(restartWake = false)
                    startLiveSession()
                }
            }
        },
        onShowVisual = { card ->
            _visualCard.value = card
        },
        onScreenImage = { jpeg ->
            liveClient?.sendImageFrame(jpeg)
        },
        onTaskDone = { _ ->
            ChimePlayer.playDone(context)
            JarvisForegroundService.start(context, "listening for hey jarvis", showStop = false)
        }
    )

    init {
        JarvisForegroundService.onStopRequested = {
            toolDispatcher.cancelled = true
            endLiveSession(restartWake = true)
        }
    }

    fun dismissVisual() {
        _visualCard.value = null
    }

    fun toggleMicMute() {
        val next = !_isMicMuted.value
        _isMicMuted.value = next
        micRecorder?.isMuted = next
    }

    fun setAppInBackground(inBackground: Boolean) {
        if (inBackground && sessionActive) {
            overlayManager.show(_statusText.value)
        } else {
            overlayManager.hide()
        }
    }

    fun refreshKeyStatus() {
        if (!sessionActive) {
            _statusText.value = if (prefs.hasApiKey()) "standby" else "add your api key in settings"
        }
    }

    @Synchronized
    fun startWakeWordIfEnabled() {
        if (sessionActive || !prefs.wakeWordEnabled || !prefs.hasApiKey()) return
        JarvisForegroundService.start(context, "listening for hey jarvis", showStop = false)
        scope.launch(Dispatchers.IO) {
            if (voskModel == null) {
                voskModel = VoskModelLoader.loadModel(context)
            }
            val model = voskModel ?: return@launch
            synchronized(this@JarvisController) {
                if (sessionActive || !prefs.wakeWordEnabled) return@launch
                wakeEngine?.stopSync()
                wakeEngine = WakeWordEngine(model) {
                    scope.launch { onOrbTapped() }
                }.also { it.start() }
            }
        }
    }

    @Synchronized
    fun stopWakeWord() {
        wakeEngine?.stopSync()
        wakeEngine = null
        if (!prefs.wakeWordEnabled) {
            JarvisForegroundService.stop(context)
        }
    }

    fun onOrbTapped() {
        if (!prefs.hasApiKey()) {
            _statusText.value = "add your api key in settings"
            return
        }
        if (sessionActive) {
            endLiveSession(restartWake = true)
        } else {
            retryCount = 0
            startLiveSession()
        }
    }

    @Synchronized
    private fun startLiveSession() {
        if (sessionActive) return
        // One mic owner at a time: stop wake word synchronously first
        wakeEngine?.stopSync()
        wakeEngine = null

        sessionActive = true
        toolDispatcher.resetSession()
        _orbState.value = OrbState.THINKING
        _statusText.value = "connecting"
        ChimePlayer.playWake(context)
        JarvisForegroundService.start(context, "jarvis live", showStop = true)

        val router = AudioSessionRouter(context).also { it.startSession() }
        val player = PcmPlayer { level ->
            _audioLevel.value = level
            if (level > 0.02f) {
                _orbState.value = OrbState.SPEAKING
                _statusText.value = "speaking"
                resetInactivityTimer()
            }
        }.also { it.start() }

        audioRouter = router
        pcmPlayer = player

        val client = GeminiLiveClient(
            apiKey = prefs.apiKey,
            voiceName = prefs.voiceName,
            systemInstruction = PromptBuilder.build(prefs.userName, prefs.language, prefs.customSkills),
            toolDeclarations = ToolDeclarations.buildAll(),
            listener = object : GeminiLiveClient.Listener {
                override fun onSetupComplete() {
                    com.jarvis.assistant.audio.ZyronSoundEngine.play(context, com.jarvis.assistant.audio.ZyronSoundEngine.Sfx.VERIFIED)
                    scope.launch {
                        _orbState.value = OrbState.LISTENING
                        _statusText.value = "listening"
                        startMic()
                        resetInactivityTimer()
                    }
                }

                override fun onAudioChunk(pcm24k: ByteArray) {
                    player.enqueue(pcm24k)
                }

                override fun onInterrupted() {
                    player.interrupt()
                    _orbState.value = OrbState.LISTENING
                    _statusText.value = "listening"
                    resetInactivityTimer()
                }

                override fun onTurnComplete() {
                    scope.launch {
                        while (!player.isIdle()) {
                            delay(50)
                        }
                        if (sessionActive) {
                            _orbState.value = OrbState.LISTENING
                            _statusText.value = "listening"
                            _audioLevel.value = 0f
                            resetInactivityTimer()
                        }
                    }
                }

                override fun onToolCall(id: String, name: String, args: JsonObject) {
                    ChimePlayer.playAgent(context)
                    scope.launch(Dispatchers.IO) {
                        _orbState.value = OrbState.THINKING
                        _statusText.value = "thinking"
                        val resp = toolDispatcher.dispatch(name, args)
                        liveClient?.sendToolResponse(id, name, resp)
                    }
                }

                override fun onGoAway() {
                    scope.launch { attemptReconnect() }
                }

                override fun onError(message: String) {
                    scope.launch {
                        if (retryCount < 2 && sessionActive && !message.startsWith("http 40")) {
                            attemptReconnect()
                        } else {
                            showTransientError(message)
                            endLiveSession(restartWake = true)
                        }
                    }
                }

                override fun onClosed(code: Int, reason: String) {
                    scope.launch {
                        if (sessionActive && code != 1000) {
                            showTransientError("closed $code")
                            endLiveSession(restartWake = true)
                        }
                    }
                }
            }
        )
        liveClient = client
        client.connect()
    }

    private fun startMic() {
        micRecorder?.stop()
        micRecorder = MicRecorder(
            onPcmChunk = { pcm, level ->
                if (_orbState.value == OrbState.LISTENING) {
                    _audioLevel.value = level
                    if (level > 0.04f) {
                        resetInactivityTimer()
                    }
                }
                liveClient?.sendAudioChunk(pcm)
            },
            onBossSample = { samples ->
                if (prefs.bossOnlyMode && prefs.bossVoiceEnrolled) {
                    val sig = BossVoiceVerifier.extractSignature(samples)
                    if (sig != null && !BossVoiceVerifier.isBossMatch(sig, prefs.bossPitchHz, prefs.bossZcr)) {
                        scope.launch {
                            showTransientError("boss voice required")
                            endLiveSession(restartWake = true)
                        }
                    }
                }
            },
            onError = { err ->
                scope.launch {
                    showTransientError(err)
                    endLiveSession(restartWake = true)
                }
            }
        ).also { it.start() }
    }

    private fun resetInactivityTimer() {
        inactivityJob?.cancel()
        inactivityJob = scope.launch {
            delay(10_000L)
            if (sessionActive && _orbState.value != OrbState.SPEAKING) {
                endLiveSession(restartWake = true)
            }
        }
    }

    private fun attemptReconnect() {
        if (!sessionActive || retryCount >= 2) {
            endLiveSession(restartWake = true)
            return
        }
        retryCount++
        endLiveSession(restartWake = false)
        startLiveSession()
    }

    private fun showTransientError(msg: String) {
        errorResetJob?.cancel()
        _statusText.value = msg.lowercase().take(48)
        errorResetJob = scope.launch {
            delay(4500L)
            if (!sessionActive) {
                _statusText.value = if (prefs.hasApiKey()) "standby" else "add your api key in settings"
            }
        }
    }

    @Synchronized
    fun endLiveSession(restartWake: Boolean) {
        sessionActive = false
        inactivityJob?.cancel()
        inactivityJob = null
        micRecorder?.stop()
        micRecorder = null
        liveClient?.close()
        liveClient = null
        pcmPlayer?.stop()
        pcmPlayer = null
        audioRouter?.stopSession()
        audioRouter = null
        overlayManager.hide()
        _audioLevel.value = 0f
        _orbState.value = OrbState.STANDBY
        if (errorResetJob?.isActive != true) {
            _statusText.value = if (prefs.hasApiKey()) "standby" else "add your api key in settings"
        }
        if (restartWake) {
            startWakeWordIfEnabled()
        }
    }
}
