package com.jarvis.assistant.ui.visual

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.jarvis.assistant.ui.theme.JarvisTypography
import com.jarvis.assistant.ui.theme.LocalJarvisColors

data class VisualCardData(
    val title: String,
    val bullets: List<String>,
    val imageUrl: String? = null,
    val diagramType: String = "flow"
)

@Composable
fun VisualExplainerPanel(
    data: VisualCardData?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalJarvisColors.current
    AnimatedVisibility(
        visible = data != null,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier
    ) {
        if (data != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .background(colors.background)
                    .border(1.dp, colors.hairline)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = data.title.lowercase(),
                        style = JarvisTypography.statusMono,
                        color = colors.foreground
                    )
                    Text(
                        text = "close",
                        style = JarvisTypography.captionMono,
                        color = colors.secondary,
                        modifier = Modifier.clickable { onDismiss() }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(colors.hairline)
                )
                Spacer(modifier = Modifier.height(12.dp))

                if (data.imageUrl != null) {
                    val bmpState = androidx.compose.runtime.remember(data.imageUrl) {
                        androidx.compose.runtime.mutableStateOf<android.graphics.Bitmap?>(null)
                    }
                    androidx.compose.runtime.LaunchedEffect(data.imageUrl) {
                        bmpState.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                            try {
                                java.net.URL(data.imageUrl).openStream().use {
                                    android.graphics.BitmapFactory.decodeStream(it)
                                }
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }
                    val loaded = bmpState.value
                    if (loaded != null) {
                        androidx.compose.foundation.Image(
                            bitmap = loaded.asImageBitmap(),
                            contentDescription = data.title,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .border(1.dp, colors.hairline)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                }

                // Monochrome visual diagram representing the steps/flow
                val nodeCount = data.bullets.size.coerceIn(2, 4)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    val stepW = size.width / nodeCount
                    val cy = size.height / 2f
                    val boxW = (stepW * 0.62f).coerceAtMost(72f)
                    val boxH = 26f
                    for (i in 0 until nodeCount) {
                        val cx = stepW * i + stepW / 2f
                        drawRect(
                            color = colors.foreground,
                            topLeft = Offset(cx - boxW / 2f, cy - boxH / 2f),
                            size = Size(boxW, boxH),
                            style = Stroke(width = 2f)
                        )
                        if (i < nodeCount - 1) {
                            val nextCx = stepW * (i + 1) + stepW / 2f
                            drawLine(
                                color = colors.secondary,
                                start = Offset(cx + boxW / 2f + 4f, cy),
                                end = Offset(nextCx - boxW / 2f - 4f, cy),
                                strokeWidth = 2f
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                data.bullets.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = "${idx + 1}. ",
                            style = JarvisTypography.captionMono,
                            color = colors.secondary
                        )
                        Text(
                            text = item,
                            style = JarvisTypography.bodyLight,
                            color = colors.foreground
                        )
                    }
                }
            }
        }
    }
}
