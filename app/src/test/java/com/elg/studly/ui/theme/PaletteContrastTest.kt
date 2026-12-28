package com.elg.studly.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.elg.studly.domain.model.AppPalette
import org.junit.Assert.assertTrue
import org.junit.Test

class PaletteContrastTest {
    @Test
    fun selectedPaletteCarriesThroughToNavigationAndSettingsSurfaces() {
        for (dark in listOf(false, true)) {
            val schemes = AppPalette.entries.map { it.scheme(dark) }
            val classic = AppPalette.Classic.scheme(dark)
            assertTrue(classic.primaryContainer.green > classic.primaryContainer.red)
            assertTrue(classic.surfaceContainer.green > classic.surfaceContainer.red)
            assertTrue(schemes.map { it.primaryContainer }.distinct().size == schemes.size)
            assertTrue(schemes.map { it.secondaryContainer }.distinct().size == schemes.size)
        }
    }

    @Test
    fun textRemainsReadableInEveryLightAndDarkPalette() {
        for (palette in AppPalette.entries) {
            for (dark in listOf(false, true)) {
                val colors = palette.scheme(dark)
                fun checkContrast(foreground: Color, background: Color) {
                    val a = foreground.luminance()
                    val b = background.luminance()
                    val ratio = (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
                    assertTrue("$palette dark=$dark contrast=$ratio", ratio >= 4.5f)
                }
                checkContrast(colors.onSurface, colors.surface)
                for (event in listOf(Color.Black, Color.White, Color.Yellow, Color.Blue)) {
                    checkContrast(colors.onSurface, colors.agendaBackground(event))
                }
                assertTrue(colors.agendaBackground(Color.Red) != colors.agendaBackground(Color.Blue))
                checkContrast(colors.passingGrade, colors.surface)
                checkContrast(colors.passingGrade, colors.background)
                checkContrast(colors.error, colors.surface)
                checkContrast(colors.error, colors.background)
                checkContrast(colors.onSurfaceVariant, colors.surfaceContainerLow)
                checkContrast(colors.primary, colors.surfaceContainerLow)
                checkContrast(colors.onPrimary, colors.primary)
                checkContrast(colors.onPrimaryContainer, colors.primaryContainer)
                checkContrast(colors.onSurface, colors.surfaceContainer)
                checkContrast(colors.onSecondaryContainer, colors.secondaryContainer)
            }
        }
    }
}
