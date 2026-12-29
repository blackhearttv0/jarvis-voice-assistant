package com.jarvis.assistant.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.jarvis.assistant.ui.orb.FibonacciOrb
import com.jarvis.assistant.ui.orb.OrbState
import com.jarvis.assistant.ui.theme.JarvisTypography
import com.jarvis.assistant.ui.theme.LocalJarvisColors
import com.jarvis.assistant.ui.visual.VisualCardData
import com.jarvis.assistant.ui.visual.VisualExplainerPanel

@Composable
fun HomeScreen(
    orbState: OrbState,
    audioLevel: Float,
    statusText: String,
    isMicMuted: Boolean,
    onToggleMicMute: () -> Unit,
    visualCard: VisualCardData?,
    onDismissVisual: () -> Unit,
    onOrbTap: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val colors = LocalJarvisColors.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var showDebug by remember { mutableStateOf(false) }
    var debugState by remember { mutableStateOf<OrbState?>(null) }
    var debugAudio by remember { mutableFloatStateOf(0.4f) }
    var pulseEnabled by remember { mutableStateOf(true) }
    var telemetry by remember { mutableStateOf("") }

    androidx.compose.runtime.LaunchedEffect(Unit) {
        while (true) {
            val timeStr = java.text.SimpleDateFormat("hh:mm a", java.util.Locale.US).format(java.util.Date())
            val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
            val freeGb = stat.availableBytes / (1024.0 * 1024.0 * 1024.0)
            val bmIntent = context.registerReceiver(null, android.content.IntentFilter(android.content.Intent.ACTION_BATTERY_CHANGED))
            val tempTenths = bmIntent?.getIntExtra(android.os.BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            val tempC = tempTenths / 10.0
            telemetry = String.format(java.util.Locale.US, "%s · %.1fgb · %.1f°c", timeStr, freeGb, tempC)
            kotlinx.coroutines.delay(10_000L)
        }
    }

    val effectiveState = debugState ?: orbState
    val effectiveAudio = if (debugState != null) debugAudio else audioLevel

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .systemBarsPadding()
    ) {
        Text(
            text = telemetry,
            style = JarvisTypography.captionMono,
            color = colors.secondary,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(horizontal = 24.dp, vertical = 20.dp)
        )

        Text(
            text = "settings",
            style = JarvisTypography.statusMono,
            color = colors.secondary,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(horizontal = 24.dp, vertical = 20.dp)
                .clickable { onOpenSettings() }
        )

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            FibonacciOrb(
                state = effectiveState,
                audioLevel = effectiveAudio,
                pulseEnabled = pulseEnabled,
                onTap = onOrbTap,
                modifier = Modifier.size(280.dp)
            )
            Spacer(modifier = Modifier.height(24.dp))
            Text(
                text = if (debugState != null) effectiveState.name.lowercase() else statusText,
                style = JarvisTypography.statusMono,
                color = colors.secondary,
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = {
                            showDebug = !showDebug
                            if (!showDebug) debugState = null
                        }
                    )
                }
            )
            if (orbState != OrbState.STANDBY) {
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = if (isMicMuted) "mic: muted" else "mic: on",
                    style = JarvisTypography.captionMono,
                    color = if (isMicMuted) colors.foreground else colors.secondary,
                    modifier = Modifier.clickable { onToggleMicMute() }
                )
            }
        }

        VisualExplainerPanel(
            data = visualCard,
            onDismiss = onDismissVisual,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp)
        )

        if (showDebug) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(colors.background)
                    .padding(horizontal = 24.dp, vertical = 16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    OrbState.entries.forEach { st ->
                        Text(
                            text = st.name.lowercase(),
                            style = JarvisTypography.captionMono,
                            color = if (effectiveState == st) colors.foreground else colors.secondary,
                            modifier = Modifier.clickable { debugState = st }
                        )
                    }
                    Text(
                        text = if (pulseEnabled) "pulse:on" else "pulse:off",
                        style = JarvisTypography.captionMono,
                        color = colors.foreground,
                        modifier = Modifier.clickable { pulseEnabled = !pulseEnabled }
                    )
                }
                Slider(
                    value = debugAudio,
                    onValueChange = { debugAudio = it },
                    colors = SliderDefaults.colors(
                        thumbColor = colors.foreground,
                        activeTrackColor = colors.foreground,
                        inactiveTrackColor = colors.hairline
                    )
                )
            }
        }
    }
}
