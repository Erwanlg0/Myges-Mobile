package com.elg.studly.adapters.primary.ui

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.elg.studly.domain.model.AppPalette
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.NotificationPreferences
import com.elg.studly.domain.model.ThemeMode
import com.elg.studly.domain.model.UserSettings
import com.elg.studly.ui.theme.MygesTheme

@Preview(name = "Réglages", locale = "fr", widthDp = 360, heightDp = 740)
@Preview(name = "Tablette", locale = "fr", widthDp = 960, heightDp = 720)
@Preview(name = "Large text", locale = "en", widthDp = 360, heightDp = 800, fontScale = 1.5f)
@Composable
internal fun SettingsOverviewPreview() = SettingsPreview(null)

@Preview(name = "Apparence", locale = "fr", widthDp = 360, heightDp = 740)
@Composable
private fun AppearancePreview() = SettingsPreview(SettingsCategory.Appearance)

@Preview(name = "Vie étudiante", locale = "fr", widthDp = 360, heightDp = 740)
@Composable
private fun StudiesPreview() = SettingsPreview(SettingsCategory.Studies, dark = true)

@Preview(name = "À propos", locale = "fr", widthDp = 360, heightDp = 740)
@Composable
private fun AboutPreview() = SettingsPreview(SettingsCategory.About)

@Composable
private fun SettingsPreview(category: SettingsCategory?, dark: Boolean = false) {
    val settings = UserSettings(
        languageTag = "fr",
        notifications = NotificationPreferences(true, true, true, true, true),
        calendarSyncEnabled = false,
        themeMode = if (dark) ThemeMode.Dark else ThemeMode.Light,
        lastSyncAt = null,
        display = DisplayOptions(palette = AppPalette.Forest)
    )
    MygesTheme(darkTheme = dark, palette = settings.display.palette) {
        Surface {
            SettingsLayout(settings, category) { current, section ->
                when (current) {
                    SettingsCategory.Appearance -> appearancePreferences(settings, {}, {}, {}, {})
                    SettingsCategory.Studies -> studiesPreferences(section, settings, {}, {}, {}, {}, {})
                    SettingsCategory.About -> aboutPreferences()
                    else -> Unit
                }
            }
        }
    }
}
