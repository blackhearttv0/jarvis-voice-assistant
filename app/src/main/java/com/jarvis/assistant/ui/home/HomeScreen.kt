package com.jarvis.assistant.ui.home

import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jarvis.assistant.ui.orb.OrbState
import com.jarvis.assistant.ui.orb.ZyronReactorCore
import com.jarvis.assistant.ui.theme.ChromeHudCard
import com.jarvis.assistant.ui.theme.JarvisTypography
import com.jarvis.assistant.ui.theme.ZyronColors
import com.jarvis.assistant.ui.visual.VisualCardData
import com.jarvis.assistant.ui.visual.VisualExplainerPanel
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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
    val context = LocalContext.current
    var clockText by remember { mutableStateOf("12:00 PM") }
    var dateText by remember { mutableStateOf("") }
    var freeGb by remember { mutableDoubleStateOf(0.0) }
    var storageUsedRatio by remember { mutableDoubleStateOf(0.5) }
    var tempC by remember { mutableDoubleStateOf(0.0) }

    LaunchedEffect(Unit) {
        while (true) {
            val now = Date()
            clockText = SimpleDateFormat("hh:mm a", Locale.US).format(now)
            dateText = SimpleDateFormat("EEEE, dd MMM", Locale.US).format(now)
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes.toDouble().coerceAtLeast(1.0)
            val avail = stat.availableBytes.toDouble()
            freeGb = avail / (1024.0 * 1024.0 * 1024.0)
            storageUsedRatio = ((total - avail) / total).coerceIn(0.05, 0.98)
            val bmIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val tempTenths = bmIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
            tempC = tempTenths / 10.0
            delay(5_000L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZyronColors.BG_VOID)
            .systemBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // 1. TOP CHROME FRAME RAIL
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ChromeHudCard(cutSize = 8.dp) {
                    val micLabel = when {
                        orbState == OrbState.STANDBY -> "MIC CLOSED"
                        isMicMuted -> "MIC MUTED"
                        else -> "MIC LIVE"
                    }
                    Text(
                        text = micLabel,
                        style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                        color = if (orbState != OrbState.STANDBY && !isMicMuted) ZyronColors.CHROME_WHITE else ZyronColors.TEXT_SECONDARY,
                        modifier = Modifier
                            .clickable { if (orbState != OrbState.STANDBY) onToggleMicMute() else onOrbTap() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                ChromeHudCard(cutSize = 12.dp) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "ZYRON",
                            style = JarvisTypography.captionMono.copy(fontSize = 9.sp),
                            color = ZyronColors.TEXT_SECONDARY
                        )
                        Text(
                            text = clockText,
                            style = JarvisTypography.titleLight.copy(fontSize = 18.sp),
                            color = ZyronColors.TEXT_PRIMARY
                        )
                        Text(
                            text = dateText,
                            style = JarvisTypography.captionMono.copy(fontSize = 9.sp),
                            color = ZyronColors.TEXT_SECONDARY
                        )
                    }
                }

                ChromeHudCard(cutSize = 8.dp) {
                    Text(
                        text = "GUARDIAN ON",
                        style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                        color = ZyronColors.TEXT_SECONDARY,
                        modifier = Modifier
                            .clickable { onOpenSettings() }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            // 2. CENTERPIECE REACTOR CORE
            ZyronReactorCore(
                state = orbState,
                audioLevel = audioLevel,
                onTap = onOrbTap,
                modifier = Modifier.size(250.dp)
            )

            // 3. TWO-COLUMN SHINY GLASS CARD ROW
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChromeHudCard(
                    cutSize = 12.dp,
                    showHatchNotch = true,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "SYSTEM STATUS",
                            style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                            color = ZyronColors.TEXT_SECONDARY
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = String.format(Locale.US, "STORAGE  %.1f GB FREE", freeGb),
                            style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                            color = ZyronColors.TEXT_PRIMARY
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SegmentedBlockBar(ratio = storageUsedRatio.toFloat())
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = String.format(Locale.US, "TEMP  %.1f°C", tempC),
                            style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                            color = ZyronColors.TEXT_PRIMARY
                        )
                    }
                }

                ChromeHudCard(
                    cutSize = 12.dp,
                    showHatchNotch = true,
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "VOICE CORE",
                            style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                            color = ZyronColors.TEXT_SECONDARY
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = statusText.uppercase(),
                            style = JarvisTypography.captionMono.copy(fontSize = 10.sp),
                            color = ZyronColors.TEXT_PRIMARY
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (orbState == OrbState.STANDBY) "TAP CORE TO TALK" else if (isMicMuted) "MIC: MUTED" else "MIC: ACTIVE",
                            style = JarvisTypography.captionMono.copy(fontSize = 9.sp),
                            color = ZyronColors.TEXT_SECONDARY
                        )
                    }
                }
            }

            // 4. BOTTOM CHROME DOCK BAR
            ChromeHudCard(
                cutSize = 14.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DockItem("TALK") {
                        com.jarvis.assistant.audio.ZyronSoundEngine.play(context, com.jarvis.assistant.audio.ZyronSoundEngine.Sfx.CORE_WAKE)
                        onOrbTap()
                    }
                    DockItem(if (isMicMuted) "UNMUTE" else "MUTE") {
                        com.jarvis.assistant.audio.ZyronSoundEngine.play(
                            context,
                            if (isMicMuted) com.jarvis.assistant.audio.ZyronSoundEngine.Sfx.MIC_OPEN
                            else com.jarvis.assistant.audio.ZyronSoundEngine.Sfx.MIC_CLOSE
                        )
                        if (orbState != OrbState.STANDBY) onToggleMicMute() else onOrbTap()
                    }
                    DockItem("SETTINGS") {
                        com.jarvis.assistant.audio.ZyronSoundEngine.play(context, com.jarvis.assistant.audio.ZyronSoundEngine.Sfx.GLASS_TAP)
                        onOpenSettings()
                    }
                    DockItem("STOP") {
                        com.jarvis.assistant.audio.ZyronSoundEngine.play(context, com.jarvis.assistant.audio.ZyronSoundEngine.Sfx.STOP_ABORT)
                        if (orbState != OrbState.STANDBY) onOrbTap()
                    }
                }
            }
        }

        VisualExplainerPanel(
            data = visualCard,
            onDismiss = onDismissVisual,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 64.dp)
        )
    }
}

@Composable
private fun DockItem(label: String, onClick: () -> Unit) {
    Text(
        text = label,
        style = JarvisTypography.captionMono.copy(fontSize = 11.sp),
        color = ZyronColors.TEXT_PRIMARY,
        modifier = Modifier.clickable { onClick() }
    )
}

@Composable
private fun SegmentedBlockBar(ratio: Float, blocks: Int = 12) {
    val filled = (ratio * blocks).toInt().coerceIn(1, blocks)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        for (i in 0 until blocks) {
            Box(
                modifier = Modifier
                    .width(7.dp)
                    .height(6.dp)
                    .background(
                        if (i < filled) ZyronColors.CHROME_LIGHT else ZyronColors.CHROME_DARK
                    )
            )
        }
    }
}
