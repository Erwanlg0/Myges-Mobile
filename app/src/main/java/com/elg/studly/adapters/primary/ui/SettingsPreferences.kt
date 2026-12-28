package com.elg.studly.adapters.primary.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.elg.studly.R
import com.elg.studly.domain.model.AgendaColorMode
import com.elg.studly.domain.model.AgendaMode
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.ThemeMode
import com.elg.studly.domain.model.UserSettings

internal val AgendaMode.title: Int
    @StringRes get() = when (this) {
        AgendaMode.Grid -> R.string.agenda_mode_grid
        AgendaMode.Day -> R.string.agenda_mode_day
        AgendaMode.Week7 -> R.string.agenda_mode_week_7
        AgendaMode.Month -> R.string.agenda_mode_month
        AgendaMode.List -> R.string.agenda_mode_list
    }

@Composable
internal fun PreferenceTitle(@StringRes title: Int) {
    Text(
        stringResource(title),
        Modifier.semantics { heading() },
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )
}

internal fun LazyListScope.appearancePreferences(
    settings: UserSettings,
    onTheme: (ThemeMode) -> Unit,
    onDynamic: (Boolean) -> Unit,
    onLanguage: (String?) -> Unit,
    onDisplay: ((DisplayOptions) -> DisplayOptions) -> Unit
) {
    item {
        SettingsCard {
            PreferenceTitle(R.string.settings_theme)
            ThemeSelector(settings.themeMode, onTheme)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                SwitchRow(R.string.settings_dynamic_color, settings.dynamicColorEnabled, onDynamic)
            }
            if (!settings.usesSystemColors) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                PaletteSelector(settings.display.palette) { palette -> onDisplay { it.copy(palette = palette) } }
            }
        }
    }
    item {
        SettingsCard {
            PreferenceTitle(R.string.settings_language)
            LanguageSelector(settings.languageTag, onLanguage)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            SwitchRow(R.string.settings_haptics, settings.display.hapticsEnabled) { enabled ->
                onDisplay { it.copy(hapticsEnabled = enabled) }
            }
            SwitchRow(R.string.settings_hide_event_descriptions, settings.display.hideEventDescriptions) { value ->
                onDisplay { it.copy(hideEventDescriptions = value) }
            }
        }
    }
}

internal val UserSettings.usesSystemColors: Boolean
    get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dynamicColorEnabled

internal fun LazyListScope.studiesPreferences(
    @StringRes section: Int?,
    settings: UserSettings,
    onColor: (AgendaColorMode) -> Unit,
    onLetters: (Boolean) -> Unit,
    onEstimate: (Boolean) -> Unit,
    onRefreshDirectory: () -> Unit,
    onDisplay: ((DisplayOptions) -> DisplayOptions) -> Unit
) {
    if (section == R.string.agenda_title) item {
        SettingsCard {
            PreferenceTitle(R.string.settings_agenda_default)
            FlowRow(
                Modifier.fillMaxWidth().selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                maxItemsInEachRow = 2
            ) {
                AgendaMode.entries.forEach { mode ->
                    val icon = when (mode) {
                        AgendaMode.Grid -> Icons.Rounded.GridView
                        AgendaMode.Day -> Icons.Rounded.Today
                        AgendaMode.Week7 -> Icons.Rounded.ViewWeek
                        AgendaMode.Month -> Icons.Rounded.CalendarMonth
                        AgendaMode.List -> Icons.Rounded.ViewList
                    }
                    FilterChip(
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.medium,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        leadingIcon = { Icon(icon, null, Modifier.size(18.dp)) },
                        selected = mode == settings.display.agendaMode,
                        onClick = { onDisplay { it.copy(agendaMode = mode) } },
                        label = { Text(stringResource(mode.title)) }
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            PreferenceTitle(R.string.settings_agenda_color_mode)
            AgendaColorModeSelector(settings.agendaColorMode, onColor)
            SwitchRow(R.string.settings_compact_agenda, settings.display.compactAgenda) { value ->
                onDisplay { it.copy(compactAgenda = value) }
            }
        }
    }
    if (section == R.string.agenda_title) item {
        SettingsCard {
            PreferenceTitle(R.string.settings_agenda_grid)
            SwitchRow(R.string.settings_show_week_number, settings.display.showWeekNumber) { value ->
                onDisplay { it.copy(showWeekNumber = value) }
            }
            SwitchRow(R.string.settings_short_course_names, settings.display.shortCourseNames) { value ->
                onDisplay { it.copy(shortCourseNames = value) }
            }
            SwitchRow(R.string.settings_show_grid_rooms, settings.display.showGridRooms) { value ->
                onDisplay { it.copy(showGridRooms = value) }
            }
        }
    }
    if (section == R.string.grades_title) {
        item {
            SettingsCard {
                PreferenceTitle(R.string.settings_grades_options)
                SwitchRow(R.string.settings_show_grade_letters, settings.showGradeLetters, onLetters)
                SwitchRow(R.string.settings_estimate_grades, settings.estimateGrades, onEstimate)
                SwitchRow(R.string.settings_compact_grades, settings.display.compactGrades) { value ->
                    onDisplay { it.copy(compactGrades = value) }
                }
            }
        }
        item {
            SettingsCard {
                PreferenceTitle(R.string.settings_grade_visibility)
                SwitchRow(R.string.settings_hide_grades, settings.display.hideDashboardGrades) { hide ->
                    onDisplay { it.copy(hideDashboardGrades = hide) }
                }
                SwitchRow(R.string.settings_hide_gpa, settings.display.hideGpa) { value ->
                    onDisplay { it.copy(hideGpa = value) }
                }
                SwitchRow(R.string.settings_hide_grade_breakdown, settings.display.hideGradeBreakdown) { value ->
                    onDisplay { it.copy(hideGradeBreakdown = value) }
                }
            }
        }
    }
    if (section == R.string.projects_title) item {
        SettingsCard {
            PreferenceTitle(R.string.settings_project_team)
            SwitchRow(R.string.project_member_photos, settings.display.projectMemberPhotos) { photos ->
                onDisplay { it.copy(projectMemberPhotos = photos) }
                if (photos) onRefreshDirectory()
            }
            Text(
                stringResource(R.string.settings_photo_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            SwitchRow(R.string.settings_separate_empty_groups, settings.display.separateEmptyGroups) { value ->
                onDisplay { it.copy(separateEmptyGroups = value) }
            }
            SwitchRow(R.string.settings_show_group_size, settings.display.showGroupSize) { value ->
                onDisplay { it.copy(showGroupSize = value) }
            }
            SwitchRow(R.string.settings_sort_group_members, settings.display.sortGroupMembers) { value ->
                onDisplay { it.copy(sortGroupMembers = value) }
            }
        }
    }
    if (section == R.string.projects_title) item {
        SettingsCard {
            PreferenceTitle(R.string.settings_project_reading)
            SwitchRow(R.string.settings_open_team_first, settings.display.openTeamFirst) { value ->
                onDisplay { it.copy(openTeamFirst = value) }
            }
            SwitchRow(R.string.settings_large_project_text, settings.display.largeProjectText) { large ->
                onDisplay { it.copy(largeProjectText = large) }
            }
            SwitchRow(R.string.settings_compact_assignments, settings.display.compactAssignments) { value ->
                onDisplay { it.copy(compactAssignments = value) }
            }
        }
    }
}
