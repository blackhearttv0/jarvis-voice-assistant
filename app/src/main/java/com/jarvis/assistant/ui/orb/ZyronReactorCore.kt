package com.jarvis.assistant.ui.orb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.jarvis.assistant.ui.theme.ChromeHudCard
import com.jarvis.assistant.ui.theme.JarvisTypography
import com.jarvis.assistant.ui.theme.ZyronColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ZyronReactorCore(
    state: OrbState,
    audioLevel: Float,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentState by rememberUpdatedState(state)
    val currentAudio by rememberUpdatedState(audioLevel.coerceIn(0f, 1f))

    var angle1 by remember { mutableFloatStateOf(0f) }
    var angle2 by remember { mutableFloatStateOf(120f) }
    var angle3 by remember { mutableFloatStateOf(240f) }
    var smoothAudio by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos
                smoothAudio += (currentAudio - smoothAudio) * (dt * 14f).coerceAtMost(1f)

                val speedMul = when (currentState) {
                    OrbState.STANDBY -> 1f
                    OrbState.LISTENING -> 2.2f + smoothAudio * 2f
                    OrbState.THINKING -> 4.5f
                    OrbState.SPEAKING -> 3.0f + smoothAudio * 3f
                }
                angle1 = (angle1 + 15f * speedMul * dt) % 360f
                angle2 = (angle2 - 22f * speedMul * dt) % 360f
                angle3 = (angle3 + 30f * speedMul * dt) % 360f
            }
        }
    }

    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(onTap = { onTap() })
        },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width * 0.5f
            val cy = size.height * 0.5f
            val rMax = size.minDimension * 0.46f

            // 1. Outer 4 corner L-brackets
            val bLen = rMax * 0.16f
            val bOff = rMax * 0.96f
            val bracketColor = Color.White.copy(alpha = 0.75f)
            val bStroke = 1.5.dp.toPx()
            // Top-Left
            drawLine(bracketColor, Offset(cx - bOff, cy - bOff), Offset(cx - bOff + bLen, cy - bOff), bStroke)
            drawLine(bracketColor, Offset(cx - bOff, cy - bOff), Offset(cx - bOff, cy - bOff + bLen), bStroke)
            // Top-Right
            drawLine(bracketColor, Offset(cx + bOff, cy - bOff), Offset(cx + bOff - bLen, cy - bOff), bStroke)
            drawLine(bracketColor, Offset(cx + bOff, cy - bOff), Offset(cx + bOff, cy - bOff + bLen), bStroke)
            // Bottom-Left
            drawLine(bracketColor, Offset(cx - bOff, cy + bOff), Offset(cx - bOff + bLen, cy + bOff), bStroke)
            drawLine(bracketColor, Offset(cx - bOff, cy + bOff), Offset(cx - bOff, cy + bOff - bLen), bStroke)
            // Bottom-Right
            drawLine(bracketColor, Offset(cx + bOff, cy + bOff), Offset(cx + bOff - bLen, cy + bOff), bStroke)
            drawLine(bracketColor, Offset(cx + bOff, cy + bOff), Offset(cx + bOff, cy + bOff - bLen), bStroke)

            // 2. 96 radial precision ticks
            val tickOuter = rMax * 0.90f
            for (i in 0 until 96) {
                val rad = (i * 360.0 / 96.0) * PI / 180.0
                val isMajor = i % 8 == 0
                val len = if (isMajor) rMax * 0.08f else rMax * 0.04f
                val alpha = if (isMajor) 0.75f else 0.28f
                val x1 = cx + (tickOuter - len) * cos(rad).toFloat()
                val y1 = cy + (tickOuter - len) * sin(rad).toFloat()
                val x2 = cx + tickOuter * cos(rad).toFloat()
                val y2 = cy + tickOuter * sin(rad).toFloat()
                drawLine(
                    color = Color.White.copy(alpha = alpha),
                    start = Offset(x1, y1),
                    end = Offset(x2, y2),
                    strokeWidth = if (isMajor) 1.5.dp.toPx() else 0.9.dp.toPx()
                )
            }

            // 3. Middle segmented rotating chrome arcs
            val arcR1 = rMax * 0.76f
            val arcR2 = rMax * 0.65f
            val arcR3 = rMax * 0.54f
            val arcAlpha = if (currentState == OrbState.SPEAKING) (0.7f + smoothAudio * 0.3f) else 0.75f

            drawArc(
                color = ZyronColors.CHROME_LIGHT.copy(alpha = arcAlpha),
                startAngle = angle1,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = Offset(cx - arcR1, cy - arcR1),
                size = Size(arcR1 * 2, arcR1 * 2),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Butt)
            )
            drawArc(
                color = ZyronColors.CHROME_MID.copy(alpha = arcAlpha),
                startAngle = angle1 + 180f,
                sweepAngle = 95f,
                useCenter = false,
                topLeft = Offset(cx - arcR1, cy - arcR1),
                size = Size(arcR1 * 2, arcR1 * 2),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Butt)
            )

            drawArc(
                color = ZyronColors.CHROME_WHITE.copy(alpha = 0.65f + smoothAudio * 0.35f),
                startAngle = angle2,
                sweepAngle = 140f,
                useCenter = false,
                topLeft = Offset(cx - arcR2, cy - arcR2),
                size = Size(arcR2 * 2, arcR2 * 2),
                style = Stroke(width = 2.dp.toPx())
            )

            drawArc(
                color = ZyronColors.CHROME_LIGHT.copy(alpha = 0.5f + smoothAudio * 0.4f),
                startAngle = angle3,
                sweepAngle = 200f,
                useCenter = false,
                topLeft = Offset(cx - arcR3, cy - arcR3),
                size = Size(arcR3 * 2, arcR3 * 2),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // 4. Full 3D Convex Glass Bubble Core
            val lensR = rMax * 0.48f * (1f + smoothAudio * 0.06f)

            // 4a. Outer 3D drop depth shadow ring
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = lensR * 1.18f
                ),
                radius = lensR * 1.18f,
                center = Offset(cx, cy)
            )

            // 4b. Deep convex dome
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF1E2228), Color(0xFF08090B), Color(0xFF010101)),
                    center = Offset(cx, cy + lensR * 0.14f),
                    radius = lensR * 1.15f
                ),
                radius = lensR,
                center = Offset(cx, cy)
            )

            // 4c. Top-half glossy bubble crescent (signature 3D shine)
            val crescentW = lensR * 1.48f
            val crescentH = lensR * 0.78f
            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.62f), Color.White.copy(alpha = 0.04f)),
                    startY = cy - lensR * 0.88f,
                    endY = cy - lensR * 0.08f
                ),
                topLeft = Offset(cx - crescentW / 2f, cy - lensR * 0.88f),
                size = Size(crescentW, crescentH)
            )

            // 4d. Secondary specular glint dot near upper-left (~220 deg)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.75f), Color.Transparent),
                    center = Offset(cx - lensR * 0.42f, cy - lensR * 0.42f),
                    radius = lensR * 0.18f
                ),
                radius = lensR * 0.18f,
                center = Offset(cx - lensR * 0.42f, cy - lensR * 0.42f)
            )

            // 4e. Lower internal caustic bounce arc
            drawArc(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.28f)),
                    startY = cy + lensR * 0.3f,
                    endY = cy + lensR * 0.95f
                ),
                startAngle = 25f,
                sweepAngle = 130f,
                useCenter = false,
                topLeft = Offset(cx - lensR * 0.88f, cy - lensR * 0.88f),
                size = Size(lensR * 1.76f, lensR * 1.76f),
                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
            )

            drawCircle(
                color = ZyronColors.CHROME_MID.copy(alpha = 0.55f),
                radius = lensR,
                center = Offset(cx, cy),
                style = Stroke(width = 1.4.dp.toPx())
            )
        }

        // 5. Center overlay pill with state + live waveform
        ChromeHudCard(
            cutSize = 10.dp,
            modifier = Modifier.padding(horizontal = 12.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val label = when (state) {
                    OrbState.STANDBY -> "standby"
                    OrbState.LISTENING -> "listening..."
                    OrbState.THINKING -> "thinking..."
                    OrbState.SPEAKING -> "speaking..."
                }
                Text(
                    text = label,
                    style = JarvisTypography.captionMono,
                    color = ZyronColors.TEXT_PRIMARY
                )
                if (state != OrbState.STANDBY) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Canvas(modifier = Modifier.height(10.dp)) {
                        val bars = 12
                        val w = 72.dp.toPx()
                        val step = w / bars
                        for (i in 0 until bars) {
                            val dist = kotlin.math.abs(i - bars / 2f) / (bars / 2f)
                            val h = (2.dp.toPx() + 8.dp.toPx() * smoothAudio * (1f - dist * 0.6f))
                            val x = -w / 2f + i * step + step / 2f
                            drawLine(
                                color = Color.White,
                                start = Offset(x, size.height / 2f - h / 2f),
                                end = Offset(x, size.height / 2f + h / 2f),
                                strokeWidth = 2.dp.toPx()
                            )
                        }
                    }
                }
            }
        }
    }
}
