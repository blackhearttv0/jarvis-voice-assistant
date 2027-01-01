package com.jarvis.assistant.ui.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private fun buildChamferPath(w: Float, h: Float, cut: Float): Path {
    val c = cut.coerceAtMost(minOf(w, h) * 0.45f)
    return Path().apply {
        moveTo(c, 0f)
        lineTo(w - c, 0f)
        lineTo(w, c)
        lineTo(w, h - c)
        lineTo(w - c, h)
        lineTo(c, h)
        lineTo(0f, h - c)
        lineTo(0f, c)
        close()
    }
}

@Composable
fun ChromeHudCard(
    modifier: Modifier = Modifier,
    cutSize: Dp = 14.dp,
    showHatchNotch: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(stiffness = 600f),
        label = "hud_press"
    )

    val pressModifier = if (onClick != null) {
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .pointerInput(onClick) {
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                    },
                    onTap = { onClick() }
                )
            }
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .then(pressModifier)
            .drawWithCache {
                val w = size.width
                val h = size.height
                val cutPx = cutSize.toPx()
                val outerPath = buildChamferPath(w, h, cutPx)

                val glassBrush = Brush.verticalGradient(
                    colors = listOf(ZyronColors.GLASS_TOP, ZyronColors.GLASS_BOTTOM)
                )

                val chromeBorderBrush = Brush.linearGradient(
                    colors = listOf(
                        ZyronColors.CHROME_WHITE,
                        ZyronColors.CHROME_MID,
                        ZyronColors.CHROME_DARK,
                        ZyronColors.CHROME_LIGHT,
                        ZyronColors.CHROME_WHITE
                    ),
                    start = Offset.Zero,
                    end = Offset(w, h)
                )

                val glareBandA = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.07f),
                        Color.Transparent
                    ),
                    start = Offset(0f, h * 0.85f),
                    end = Offset(w * 0.75f, 0f)
                )

                val glareBandB = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    start = Offset(w * 0.25f, h),
                    end = Offset(w * 0.9f, h * 0.15f)
                )

                onDrawBehind {
                    // Layer 1: Smoked glass fill
                    drawPath(outerPath, brush = glassBrush)

                    // Layer 2: 42-deg diagonal glass reflection clipped to chamfered path
                    clipPath(outerPath) {
                        drawRect(brush = glareBandA)
                        drawRect(brush = glareBandB)
                    }

                    // Layer 3: Dual metallic chrome bevel border (1.8dp outer + 0.75dp inner rim)
                    drawPath(
                        outerPath,
                        brush = chromeBorderBrush,
                        style = Stroke(width = 1.8.dp.toPx())
                    )
                    drawPath(
                        outerPath,
                        color = Color.White.copy(alpha = 0.18f),
                        style = Stroke(width = 0.75.dp.toPx())
                    )

                    // Optional top-edge angled hatch notch accent
                    if (showHatchNotch) {
                        val startX = cutPx + 12.dp.toPx()
                        val tickW = 3.dp.toPx()
                        val gap = 2.dp.toPx()
                        for (i in 0 until 5) {
                            val x = startX + i * (tickW + gap)
                            drawLine(
                                color = ZyronColors.CHROME_LIGHT.copy(alpha = 0.7f),
                                start = Offset(x, 2.dp.toPx()),
                                end = Offset(x + tickW, 6.dp.toPx()),
                                strokeWidth = 1.2.dp.toPx()
                            )
                        }
                    }
                }
            },
        content = content
    )
}
