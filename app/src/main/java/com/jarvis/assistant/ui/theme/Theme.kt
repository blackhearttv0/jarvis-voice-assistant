package com.jarvis.assistant.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

data class JarvisColors(
    val background: Color,
    val foreground: Color,
    val secondary: Color,
    val hairline: Color
)

val DarkJarvisColors = JarvisColors(
    background = Color(0xFF000000),
    foreground = Color(0xFFFFFFFF),
    secondary = Color(0xFF808080),
    hairline = Color(0xFF262626)
)

val LightJarvisColors = JarvisColors(
    background = Color(0xFFFFFFFF),
    foreground = Color(0xFF000000),
    secondary = Color(0xFF808080),
    hairline = Color(0xFFD9D9D9)
)

val LocalJarvisColors = staticCompositionLocalOf { DarkJarvisColors }

object JarvisTypography {
    val bodyLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 16.sp,
        lineHeight = 22.sp
    )

    val titleLight = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Light,
        fontSize = 20.sp,
        lineHeight = 26.sp
    )

    val statusMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        letterSpacing = 2.4.sp
    )

    val captionMono = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        letterSpacing = 1.6.sp
    )
}

@Composable
fun JarvisTheme(
    isDark: Boolean,
    content: @Composable () -> Unit
) {
    val colors = if (isDark) DarkJarvisColors else LightJarvisColors
    CompositionLocalProvider(LocalJarvisColors provides colors) {
        content()
    }
}
