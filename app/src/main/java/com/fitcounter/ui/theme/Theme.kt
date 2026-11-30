package com.fitcounter.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object Fc {
    val Bg = Color(0xFF0D0F14)
    val Surface = Color(0xFF161922)
    val Surface2 = Color(0xFF1E2230)
    val Outline = Color(0xFF2A2F3D)
    val Accent = Color(0xFFA6F25C)      // limonkowy – kalorie
    val Protein = Color(0xFF5CC8FF)
    val Fat = Color(0xFFFFB547)
    val Carbs = Color(0xFFB98CFF)
    val Fiber = Color(0xFF4FE0B0)
    val Danger = Color(0xFFFF5C7A)
    val Given = Color(0xFFFF8FB1)
    val TextDim = Color(0xFF8A90A2)
}

private val scheme = darkColorScheme(
    primary = Fc.Accent,
    onPrimary = Color(0xFF0D1400),
    primaryContainer = Color(0xFF2B3A17),
    onPrimaryContainer = Fc.Accent,
    secondary = Fc.Protein,
    onSecondary = Color(0xFF001A26),
    secondaryContainer = Color(0xFF1B2C3A),
    onSecondaryContainer = Fc.Protein,
    tertiary = Fc.Carbs,
    background = Fc.Bg,
    onBackground = Color(0xFFE9ECF3),
    surface = Fc.Bg,
    onSurface = Color(0xFFE9ECF3),
    surfaceVariant = Fc.Surface2,
    onSurfaceVariant = Fc.TextDim,
    surfaceContainer = Fc.Surface,
    surfaceContainerLow = Fc.Surface,
    surfaceContainerHigh = Fc.Surface2,
    surfaceContainerHighest = Color(0xFF262B3A),
    outline = Fc.Outline,
    outlineVariant = Fc.Outline,
    error = Fc.Danger,
)

private val typography = Typography().let { t ->
    t.copy(
        headlineLarge = t.headlineLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.5).sp),
        headlineMedium = t.headlineMedium.copy(fontWeight = FontWeight.Bold),
        titleLarge = t.titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = t.titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = TextStyle(fontSize = 11.sp, letterSpacing = 0.6.sp, fontWeight = FontWeight.Medium),
    )
}

@Composable
fun FitTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = scheme,
        typography = typography,
        shapes = Shapes(
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
        ),
        content = content,
    )
}
