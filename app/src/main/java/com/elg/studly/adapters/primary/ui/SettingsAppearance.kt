package com.elg.studly.adapters.primary.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.AppPalette
import com.elg.studly.domain.model.ThemeMode
import com.elg.studly.domain.model.UserSettings
import com.elg.studly.ui.theme.scheme

private fun ThemeMode.label() = when (this) {
    ThemeMode.System -> R.string.settings_theme_system
    ThemeMode.Light -> R.string.settings_theme_light
    ThemeMode.Dark -> R.string.settings_theme_dark
}

private fun AppPalette.label() = when (this) {
    AppPalette.Classic -> R.string.palette_classic
    AppPalette.Ocean -> R.string.palette_ocean
    AppPalette.Forest -> R.string.palette_forest
    AppPalette.Sunset -> R.string.palette_sunset
    AppPalette.Lavender -> R.string.palette_lavender
}

@Composable
internal fun AppearanceBanner(settings: UserSettings?, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(26.dp)
    val gradient = Brush.linearGradient(listOf(colors.primary, lerp(colors.primary, colors.onPrimary, 0.1f)))
    Row(
        Modifier.fillMaxWidth().clip(shape).background(gradient)
            .selectable(selected, role = Role.Button, onClick = onClick)
            .padding(start = 20.dp, end = 12.dp, top = 18.dp, bottom = 18.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleLarge,
                color = colors.onPrimary,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.settings_appearance_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onPrimary
            )
            if (settings != null) {
                val palette = if (settings.usesSystemColors) R.string.settings_dynamic_color else settings.display.palette.label()
                Text(
                    stringResource(
                        R.string.settings_appearance_summary,
                        stringResource(settings.themeMode.label()), stringResource(palette)
                    ),
                    Modifier.padding(top = 6.dp)
                        .background(colors.onPrimary.copy(alpha = 0.16f), CircleShape)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.onPrimary
                )
            }
        }
        if (LocalDensity.current.fontScale < 1.3f) PaletteFan()
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = colors.onPrimary)
    }
}

@Composable
private fun PaletteFan() {
    val accent = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(86.dp)) {
        val unit = size.width / 100f
        val pivot = Offset(34 * unit, 80 * unit)
        drawCircle(Color.White.copy(alpha = 0.11f))
        listOf(Color(0xFFFF9E76), Color(0xFF42C6B3), Color(0xFFAD99FF)).forEachIndexed { index, color ->
            rotate(76f - 47f * index, pivot) {
                val origin = Offset(19 * unit, 8 * unit)
                val card = Size(30 * unit, 86 * unit)
                drawRoundRect(Color.Black.copy(alpha = 0.12f), origin + Offset(2 * unit, 3 * unit), card, CornerRadius(6 * unit))
                drawRoundRect(Color.White, origin, card, CornerRadius(6 * unit))
                repeat(3) { step ->
                    drawRoundRect(
                        lerp(color, Color.White, step * 0.28f),
                        origin + Offset(4 * unit, (4 + 19 * step) * unit),
                        Size(22 * unit, 18 * unit), CornerRadius(2 * unit)
                    )
                }
            }
        }
        drawCircle(accent, 5 * unit, pivot)
    }
}

@Composable
internal fun ThemeSelector(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val feedback = LocalHapticFeedback.current
    val large = LocalDensity.current.fontScale >= 1.3f
    FlowRow(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = if (large) 1 else 3
    ) {
        ThemeMode.entries.forEach { mode ->
            val active = mode == selected
            val shape = RoundedCornerShape(16.dp)
            Column(
                Modifier.weight(1f).clip(shape)
                    .background(if (active) colors.primary.copy(alpha = 0.1f) else colors.background)
                    .border(if (active) 2.dp else 1.dp, if (active) colors.primary else colors.outlineVariant, shape)
                    .selectable(active, role = Role.RadioButton) {
                        feedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onSelect(mode)
                    }
                    .padding(horizontal = 4.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (!large) ThemeThumbnail(mode)
                Text(
                    stringResource(mode.label()),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) colors.primary else colors.onSurface
                )
            }
        }
    }
}

@Composable
private fun ThemeThumbnail(mode: ThemeMode) {
    val primary = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(46.dp, 40.dp).clip(RoundedCornerShape(8.dp))) {
        val split = when (mode) {
            ThemeMode.Light -> size.width
            ThemeMode.System -> size.width / 2
            ThemeMode.Dark -> 0f
        }
        val ink = Color(0xFF1E2534)
        val paper = Color(0xFFF9FAFF)
        for (dark in listOf(false, true)) {
            clipRect(left = if (dark) split else 0f, right = if (dark) size.width else split) {
                val foreground = if (dark) paper else ink
                drawRect(if (dark) ink else paper)
                drawCircle(lerp(primary, foreground, 0.25f), 4.dp.toPx(), Offset(10.dp.toPx(), 10.dp.toPx()))
                repeat(2) { row ->
                    drawRoundRect(
                        foreground.copy(alpha = 0.36f),
                        Offset(6.dp.toPx(), (20 + row * 8).dp.toPx()),
                        Size((34 - row * 12).dp.toPx(), 4.dp.toPx()), CornerRadius(2.dp.toPx())
                    )
                }
            }
        }
    }
}

@Composable
internal fun PaletteSelector(selected: AppPalette, onSelect: (AppPalette) -> Unit) {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(stringResource(R.string.settings_palette), style = MaterialTheme.typography.titleSmall)
        Text(stringResource(selected.label()), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleSmall)
    }
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceBetween) {
        AppPalette.entries.forEach { palette ->
            val colors = palette.scheme(dark)
            val label = stringResource(palette.label())
            val active = selected == palette
            Box(
                Modifier.size(48.dp).clip(CircleShape)
                    .selectable(active, role = Role.RadioButton) { onSelect(palette) }
                    .semantics { contentDescription = label }
                    .then(if (active) Modifier.border(2.dp, colors.primary, CircleShape) else Modifier),
                contentAlignment = Alignment.Center
            ) {
                Box(Modifier.size(38.dp).background(colors.primary, CircleShape), contentAlignment = Alignment.Center) {
                    if (active) Icon(Icons.Rounded.Check, null, tint = colors.onPrimary)
                }
            }
        }
    }
}
