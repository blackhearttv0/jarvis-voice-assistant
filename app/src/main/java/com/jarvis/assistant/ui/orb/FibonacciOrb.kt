package com.jarvis.assistant.ui.orb

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import com.jarvis.assistant.ui.theme.LocalJarvisColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class SpherePoint(val x: Float, val y: Float, val z: Float)

private fun buildFibonacciSphere(count: Int = 700): List<SpherePoint> {
    val goldenAngle = PI * (3.0 - sqrt(5.0))
    return List(count) { i ->
        val y = 1.0 - (i.toDouble() / (count - 1)) * 2.0
        val r = sqrt((1.0 - y * y).coerceAtLeast(0.0))
        val theta = goldenAngle * i
        SpherePoint(
            x = (cos(theta) * r).toFloat(),
            y = y.toFloat(),
            z = (sin(theta) * r).toFloat()
        )
    }
}

@Composable
fun FibonacciOrb(
    state: OrbState,
    audioLevel: Float,
    pulseEnabled: Boolean = true,
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalJarvisColors.current
    val points = remember { buildFibonacciSphere(700) }

    val currentState by rememberUpdatedState(state)
    val currentAudio by rememberUpdatedState(audioLevel.coerceIn(0f, 1f))
    val currentPulse by rememberUpdatedState(pulseEnabled)

    var rotY by remember { mutableFloatStateOf(0f) }
    var rotX by remember { mutableFloatStateOf(0.22f) }
    var smoothAudio by remember { mutableFloatStateOf(0f) }
    var breathPhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { nanos ->
                val dt = if (lastNanos == 0L) 0.016f else ((nanos - lastNanos) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
                lastNanos = nanos

                val targetAudio = if (currentPulse) currentAudio else 0f
                smoothAudio += (targetAudio - smoothAudio) * (dt * 14f).coerceAtMost(1f)
                breathPhase += dt * 1.6f

                val ySpeed = when (currentState) {
                    OrbState.STANDBY -> 0.16f
                    OrbState.LISTENING -> 0.35f + smoothAudio * 0.45f
                    OrbState.THINKING -> 1.65f
                    OrbState.SPEAKING -> 0.45f + smoothAudio * 0.65f
                }
                rotY += ySpeed * dt
                rotX = 0.22f + sin(breathPhase * 0.5f) * 0.06f
            }
        }
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(onTap = { onTap() })
        }
    ) {
        val cx = size.width * 0.5f
        val cy = size.height * 0.5f
        val baseRadius = size.minDimension * 0.34f

        val stateScale = when (currentState) {
            OrbState.STANDBY -> 1f + sin(breathPhase) * 0.025f
            OrbState.LISTENING -> 1f + smoothAudio * 0.28f
            OrbState.THINKING -> 0.94f
            OrbState.SPEAKING -> 1f + smoothAudio * 0.34f
        }

        val dotScale = when (currentState) {
            OrbState.STANDBY -> 0.92f
            OrbState.LISTENING -> 1f + smoothAudio * 0.25f
            OrbState.THINKING -> 0.72f
            OrbState.SPEAKING -> 1f + smoothAudio * 0.48f
        }

        val baseAlpha = when (currentState) {
            OrbState.STANDBY -> 0.42f
            OrbState.LISTENING -> 0.85f
            OrbState.THINKING -> 0.90f
            OrbState.SPEAKING -> 1.0f
        }

        val cosY = cos(rotY)
        val sinY = sin(rotY)
        val cosX = cos(rotX)
        val sinX = sin(rotX)

        val rSphere = baseRadius * stateScale

        for (p in points) {
            val x1 = p.x * cosY + p.z * sinY
            val z1 = -p.x * sinY + p.z * cosY
            val y2 = p.y * cosX - z1 * sinX
            val z2 = p.y * sinX + z1 * cosX

            val perspective = 2.8f / (2.8f - z2 * 0.6f)
            val sx = cx + x1 * rSphere * perspective
            val sy = cy + y2 * rSphere * perspective

            val depthNorm = ((z2 + 1f) * 0.5f).coerceIn(0f, 1f)
            val dotRadius = (0.9f + depthNorm * 1.65f) * dotScale * perspective
            val alpha = (baseAlpha * (0.22f + depthNorm * 0.78f)).coerceIn(0.05f, 1f)

            drawCircle(
                color = colors.foreground.copy(alpha = alpha),
                radius = dotRadius,
                center = Offset(sx, sy)
            )
        }
    }
}
