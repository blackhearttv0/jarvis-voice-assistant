package com.jarvis.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import com.jarvis.assistant.data.JarvisPreferences
import com.jarvis.assistant.live.JarvisController
import com.jarvis.assistant.ui.home.HomeScreen
import com.jarvis.assistant.ui.settings.SettingsScreen
import com.jarvis.assistant.ui.theme.JarvisTheme

class MainActivity : ComponentActivity() {
    private lateinit var prefs: JarvisPreferences
    private lateinit var controller: JarvisController

    private val permLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results[Manifest.permission.RECORD_AUDIO] == true) {
            controller.startWakeWordIfEnabled()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        prefs = JarvisPreferences(this)
        controller = JarvisController(this, prefs)

        requestNeededPermissions()
        promptBatteryExemptionOnce()

        setContent {
            var isDark by remember { mutableStateOf(prefs.isDarkTheme) }
            var showSettings by remember { mutableStateOf(false) }

            val orbState by controller.orbState.collectAsState()
            val audioLevel by controller.audioLevel.collectAsState()
            val statusText by controller.statusText.collectAsState()
            val isMicMuted by controller.isMicMuted.collectAsState()
            val visualCard by controller.visualCard.collectAsState()

            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !isDark
                isAppearanceLightNavigationBars = !isDark
            }

            JarvisTheme(isDark = isDark) {
                Crossfade(
                    targetState = showSettings,
                    animationSpec = tween(durationMillis = if (showSettings) 220 else 180),
                    label = "screen_fade"
                ) { inSettings ->
                    if (inSettings) {
                        SettingsScreen(
                            prefs = prefs,
                            isDark = isDark,
                            onToggleTheme = {
                                isDark = !isDark
                                prefs.isDarkTheme = isDark
                            },
                            onWakeWordChanged = { enabled ->
                                if (enabled) controller.startWakeWordIfEnabled()
                                else controller.stopWakeWord()
                            },
                            onBack = {
                                controller.refreshKeyStatus()
                                showSettings = false
                            }
                        )
                    } else {
                        HomeScreen(
                            orbState = orbState,
                            audioLevel = audioLevel,
                            statusText = statusText,
                            isMicMuted = isMicMuted,
                            onToggleMicMute = { controller.toggleMicMute() },
                            visualCard = visualCard,
                            onDismissVisual = { controller.dismissVisual() },
                            onOrbTap = { controller.onOrbTapped() },
                            onOpenSettings = { showSettings = true }
                        )
                    }
                }
            }
        }
    }

    private fun requestNeededPermissions() {
        val needed = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
        )
        if (Build.VERSION.SDK_INT >= 33) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) {
            controller.startWakeWordIfEnabled()
        } else {
            permLauncher.launch(missing.toTypedArray())
        }
    }

    private fun promptBatteryExemptionOnce() {
        if (prefs.batteryPromptShown) return
        prefs.batteryPromptShown = true
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        if (!pm.isIgnoringBatteryOptimizations(packageName)) {
            try {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onStart() {
        super.onStart()
        controller.setAppInBackground(false)
    }

    override fun onStop() {
        super.onStop()
        controller.setAppInBackground(true)
    }

    override fun onDestroy() {
        controller.endLiveSession(restartWake = false)
        super.onDestroy()
    }
}
