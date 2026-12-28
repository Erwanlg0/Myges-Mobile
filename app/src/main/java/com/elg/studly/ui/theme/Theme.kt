package com.elg.studly.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.elg.studly.domain.model.AppPalette

private val DarkColorScheme = darkColorScheme(
    primary = Blue80,
    secondary = Teal80,
    tertiary = Amber80,
    background = Neutral10,
    surface = Neutral20
)

private val LightColorScheme = lightColorScheme(
    primary = Blue40,
    secondary = Teal40,
    tertiary = Amber40,
    background = Neutral96,
    surface = Neutral99
)

internal fun AppPalette.scheme(dark: Boolean): ColorScheme {
    val base = if (dark) DarkColorScheme else LightColorScheme
    val accent = when (this) {
        AppPalette.Classic -> base.primary
        AppPalette.Ocean -> if (dark) Color(0xFF72D7ED) else Color(0xFF006779)
        AppPalette.Forest -> if (dark) Color(0xFF8FD9AB) else Color(0xFF196440)
        AppPalette.Sunset -> if (dark) Color(0xFFFFB399) else Color(0xFFA33E21)
        AppPalette.Lavender -> if (dark) Color(0xFFD4B9FF) else Color(0xFF6940A4)
    }
    val paper = if (dark) Color(0xFF111214) else Color.White
    val ink = if (dark) Color(0xFFF4F4F6) else Color(0xFF191A1E)
    fun tint(amount: Float) = lerp(paper, accent, amount)
    val container = tint(if (dark) 0.21f else 0.12f)
    val secondary = if (this == AppPalette.Classic) base.secondary else accent
    return base.copy(
        primary = accent, onPrimary = paper, surfaceTint = accent,
        primaryContainer = container, onPrimaryContainer = ink,
        secondary = secondary, onSecondary = paper,
        secondaryContainer = lerp(paper, secondary, if (dark) 0.21f else 0.12f), onSecondaryContainer = ink,
        background = if (this == AppPalette.Classic) base.background else tint(0.035f),
        onBackground = ink,
        surface = if (this == AppPalette.Classic) base.surface else tint(0.02f),
        onSurface = ink, surfaceVariant = tint(0.09f),
        onSurfaceVariant = lerp(ink, paper, 0.23f),
        surfaceContainerLowest = paper, surfaceContainerLow = tint(0.045f),
        surfaceContainer = tint(0.065f), surfaceContainerHigh = tint(0.09f),
        surfaceContainerHighest = tint(0.12f), outlineVariant = tint(0.26f)
    )
}

internal fun ColorScheme.agendaBackground(eventColor: Color): Color =
    lerp(surface, eventColor, 0.18f)

internal val ColorScheme.passingGrade: Color
    get() = if (surface.luminance() < 0.5f) Color(0xFF91D69D) else Color(0xFF206B36)

private object SilentHaptics : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) = Unit
}

@Composable
fun MygesTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    palette: AppPalette = AppPalette.Classic,
    hapticsEnabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        else -> androidx.compose.runtime.remember(palette, darkTheme) { palette.scheme(darkTheme) }
    }

    val feedback = if (hapticsEnabled) LocalHapticFeedback.current else SilentHaptics
    CompositionLocalProvider(LocalHapticFeedback provides feedback) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            content = content
        )
    }
}
