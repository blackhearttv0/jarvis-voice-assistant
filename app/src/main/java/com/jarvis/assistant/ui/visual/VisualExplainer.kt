package com.jarvis.assistant.ui.visual

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.ui.unit.dp
import com.jarvis.assistant.ui.theme.JarvisTypography
import com.jarvis.assistant.ui.theme.LocalJarvisColors

data class VisualCardData(
    val title: String,
    val bullets: List<String>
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
                Spacer(modifier = Modifier.height(10.dp))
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
