package com.jarvis.assistant.ui.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.jarvis.assistant.data.JarvisPreferences
import com.jarvis.assistant.data.JarvisVoices
import com.jarvis.assistant.live.GeminiLiveClient
import com.jarvis.assistant.live.VoicePreviewPlayer
import com.jarvis.assistant.service.JarvisAccessibilityService
import com.jarvis.assistant.ui.theme.JarvisTypography
import com.jarvis.assistant.ui.theme.LocalJarvisColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SettingsSubPage {
    MAIN, API_KEY, VOICE_PICKER, ACCESSIBILITY_EXPLAINER
}

@Composable
fun SettingsScreen(
    prefs: JarvisPreferences,
    isDark: Boolean,
    onToggleTheme: () -> Unit,
    onWakeWordChanged: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalJarvisColors.current
    var subPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
    var accessibilityOn by remember { mutableStateOf(JarvisAccessibilityService.isEnabled(context)) }
    var wakeOn by remember { mutableStateOf(prefs.wakeWordEnabled) }
    var selectedVoice by remember { mutableStateOf(prefs.voiceName) }
    var maskedKey by remember { mutableStateOf(prefs.maskedApiKey()) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                accessibilityOn = JarvisAccessibilityService.isEnabled(context)
                maskedKey = prefs.maskedApiKey()
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    when (subPage) {
        SettingsSubPage.API_KEY -> {
            ApiKeyEntryView(
                prefs = prefs,
                onDone = {
                    maskedKey = prefs.maskedApiKey()
                    subPage = SettingsSubPage.MAIN
                }
            )
            return
        }
        SettingsSubPage.VOICE_PICKER -> {
            VoicePickerScreen(
                prefs = prefs,
                selectedVoice = selectedVoice,
                onSelect = { v ->
                    selectedVoice = v
                    prefs.voiceName = v
                },
                onBack = { subPage = SettingsSubPage.MAIN }
            )
            return
        }
        SettingsSubPage.ACCESSIBILITY_EXPLAINER -> {
            AccessibilityExplainerView(
                onBack = { subPage = SettingsSubPage.MAIN }
            )
            return
        }
        SettingsSubPage.MAIN -> Unit
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "settings",
                style = JarvisTypography.statusMono,
                color = colors.foreground
            )
            Text(
                text = "back",
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.clickable { onBack() }
            )
        }

        Spacer(modifier = Modifier.height(32.dp))

        SettingsRow(
            label = "api key",
            value = maskedKey,
            onClick = { subPage = SettingsSubPage.API_KEY }
        )
        Hairline()
        SettingsRow(
            label = "voice",
            value = selectedVoice.lowercase(),
            onClick = { subPage = SettingsSubPage.VOICE_PICKER }
        )
        Hairline()
        SettingsRow(
            label = "wake word",
            value = if (wakeOn) "on" else "off",
            onClick = {
                wakeOn = !wakeOn
                prefs.wakeWordEnabled = wakeOn
                onWakeWordChanged(wakeOn)
            }
        )
        Hairline()
        SettingsRow(
            label = "theme",
            value = if (isDark) "black" else "white",
            onClick = onToggleTheme
        )
        Hairline()
        SettingsRow(
            label = "phone control",
            value = if (accessibilityOn) "on" else "off",
            onClick = {
                if (!accessibilityOn) {
                    subPage = SettingsSubPage.ACCESSIBILITY_EXPLAINER
                } else {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            }
        )
        Hairline()
    }
}

@Composable
private fun SettingsRow(label: String, value: String, onClick: () -> Unit) {
    val colors = LocalJarvisColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = JarvisTypography.bodyLight, color = colors.foreground)
        Text(text = value, style = JarvisTypography.statusMono, color = colors.secondary)
    }
}

@Composable
private fun Hairline() {
    val colors = LocalJarvisColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(colors.hairline)
    )
}

@Composable
private fun ApiKeyEntryView(prefs: JarvisPreferences, onDone: () -> Unit) {
    val colors = LocalJarvisColors.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf(prefs.apiKey) }
    var testStatus by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Text(text = "gemini api key", style = JarvisTypography.statusMono, color = colors.foreground)
        Spacer(modifier = Modifier.height(24.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, colors.hairline)
                .padding(16.dp)
        ) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                textStyle = JarvisTypography.bodyLight.copy(color = colors.foreground),
                cursorBrush = SolidColor(colors.foreground),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(
                text = "paste",
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.clickable {
                    clipboard.getText()?.text?.let { input = it.trim() }
                }
            )
            Text(
                text = "clear",
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.clickable { input = "" }
            )
            Text(
                text = "test",
                style = JarvisTypography.statusMono,
                color = colors.foreground,
                modifier = Modifier.clickable {
                    val key = input.trim()
                    if (key.isEmpty()) {
                        testStatus = "failed"
                        return@clickable
                    }
                    testStatus = "testing..."
                    var resolved = false
                    var client: GeminiLiveClient? = null
                    client = GeminiLiveClient(
                        apiKey = key,
                        voiceName = prefs.voiceName,
                        systemInstruction = "Test",
                        toolDeclarations = JsonArray(),
                        listener = object : GeminiLiveClient.Listener {
                            override fun onSetupComplete() {
                                if (!resolved) {
                                    resolved = true
                                    testStatus = "ok"
                                    client?.close()
                                }
                            }
                            override fun onAudioChunk(pcm24k: ByteArray) {}
                            override fun onInterrupted() {}
                            override fun onTurnComplete() {}
                            override fun onToolCall(id: String, name: String, args: JsonObject) {}
                            override fun onGoAway() {}
                            override fun onError(message: String) {
                                if (!resolved) {
                                    resolved = true
                                    testStatus = "failed"
                                    client?.close()
                                }
                            }
                            override fun onClosed(code: Int, reason: String) {}
                        }
                    )
                    client.connect()
                    scope.launch {
                        delay(9000L)
                        if (!resolved) {
                            resolved = true
                            testStatus = "failed"
                            client.close()
                        }
                    }
                }
            )
        }

        if (testStatus.isNotEmpty()) {
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = testStatus, style = JarvisTypography.statusMono, color = colors.secondary)
        }

        Spacer(modifier = Modifier.weight(1f))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "cancel",
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.clickable { onDone() }
            )
            Text(
                text = "save",
                style = JarvisTypography.statusMono,
                color = colors.foreground,
                modifier = Modifier.clickable {
                    prefs.apiKey = input.trim()
                    onDone()
                }
            )
        }
    }
}

@Composable
private fun VoicePickerScreen(
    prefs: JarvisPreferences,
    selectedVoice: String,
    onSelect: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalJarvisColors.current
    val previewPlayer = remember { VoicePreviewPlayer(context) }
    var playingVoice by remember { mutableStateOf<String?>(null) }

    DisposableEffect(Unit) {
        onDispose { previewPlayer.stop() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "voice", style = JarvisTypography.statusMono, color = colors.foreground)
            Text(
                text = "back",
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.clickable { onBack() }
            )
        }
        Spacer(modifier = Modifier.height(20.dp))

        JarvisVoices.ALL.forEach { voice ->
            val isSelected = voice.equals(selectedVoice, ignoreCase = true)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(voice) }
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isSelected) "> ${voice.lowercase()}" else voice.lowercase(),
                    style = JarvisTypography.bodyLight,
                    color = if (isSelected) colors.foreground else colors.secondary
                )
                Text(
                    text = if (playingVoice == voice) "playing" else "play",
                    style = JarvisTypography.statusMono,
                    color = colors.foreground,
                    modifier = Modifier.clickable {
                        onSelect(voice)
                        playingVoice = voice
                        previewPlayer.preview(prefs.apiKey, voice) {
                            playingVoice = null
                        }
                    }
                )
            }
            Hairline()
        }
    }
}

@Composable
private fun AccessibilityExplainerView(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalJarvisColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
            .padding(horizontal = 24.dp, vertical = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "phone control", style = JarvisTypography.statusMono, color = colors.foreground)
            Text(
                text = "back",
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.clickable { onBack() }
            )
        }
        Spacer(modifier = Modifier.height(28.dp))
        Text(
            text = "Jarvis needs Accessibility access to read screen labels and tap, type, or scroll when you ask.",
            style = JarvisTypography.bodyLight,
            color = colors.foreground
        )
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = "On Android 13+ sideloaded APKs:\n1. Open App info\n2. Tap the three dots (top-right)\n3. Tap Allow restricted settings\n4. Open Accessibility and enable Jarvis",
            style = JarvisTypography.bodyLight,
            color = colors.secondary
        )
        Spacer(modifier = Modifier.height(36.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Text(
                text = "app info",
                style = JarvisTypography.statusMono,
                color = colors.foreground,
                modifier = Modifier.clickable {
                    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.fromParts("package", context.packageName, null)
                    }
                    context.startActivity(intent)
                }
            )
            Text(
                text = "open accessibility",
                style = JarvisTypography.statusMono,
                color = colors.foreground,
                modifier = Modifier.clickable {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            )
        }
    }
}
