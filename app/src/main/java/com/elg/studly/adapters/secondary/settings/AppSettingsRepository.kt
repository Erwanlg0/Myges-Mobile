package com.elg.studly.adapters.secondary.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.domain.model.AgendaColorMode
import com.elg.studly.domain.model.NotificationPreferences
import com.elg.studly.domain.model.RefreshIntervals
import com.elg.studly.domain.model.SyncFeature
import com.elg.studly.domain.model.AgendaMode
import com.elg.studly.domain.model.AppPalette
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.ThemeMode
import com.elg.studly.domain.model.NO_REMINDER_MINUTES
import com.elg.studly.domain.model.UserSettings
import com.elg.studly.domain.model.clampReminderLeadMinutes
import com.elg.studly.domain.model.clampRefreshMinutes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

private val Context.settingsDataStore by preferencesDataStore(name = "myges_settings")

@Singleton
class AppSettingsRepository internal constructor(
    private val dataStore: DataStore<Preferences>
) : SettingsRepository {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.settingsDataStore)

    override val settings: Flow<UserSettings> = dataStore.data.map { preferences ->
        UserSettings(
            languageTag = preferences[LANGUAGE_TAG],
            notifications = NotificationPreferences(
                grades = preferences[NOTIFY_GRADES] ?: true,
                absences = preferences[NOTIFY_ABSENCES] ?: true,
                agenda = preferences[NOTIFY_AGENDA] ?: false,
                projects = preferences[NOTIFY_PROJECTS] ?: false,
                documents = preferences[NOTIFY_DOCUMENTS] ?: false
            ),
            calendarSyncEnabled = preferences[CALENDAR_SYNC] ?: false,
            biometricEnabled = preferences[BIOMETRIC_ENABLED] ?: false,
            themeMode = preferences[THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            dynamicColorEnabled = preferences[DYNAMIC_COLOR] ?: false,
            agendaColorMode = preferences[AGENDA_COLOR_MODE]?.let { runCatching { AgendaColorMode.valueOf(it) }.getOrNull() } ?: AgendaColorMode.Course,
            refreshIntervals = preferences.toRefreshIntervals(),
            classReminderLeadMinutes = clampReminderLeadMinutes(preferences[CLASS_REMINDER_LEAD] ?: NO_REMINDER_MINUTES),
            deadlineReminderLeadMinutes = clampReminderLeadMinutes(preferences[DEADLINE_REMINDER_LEAD] ?: NO_REMINDER_MINUTES),
            lastSyncAt = preferences[LAST_SYNC]?.let(Instant::ofEpochMilli),
            showGradeLetters = preferences[SHOW_GRADE_LETTERS] ?: false,
            estimateGrades = preferences[ESTIMATE_GRADES] ?: false,
            display = preferences.displayOptions()
        )
    }

    private fun Preferences.toRefreshIntervals(): RefreshIntervals {
        val defaults = RefreshIntervals()
        return SyncFeature.entries.fold(defaults) { acc, feature ->
            val stored = this[INTERVAL_KEYS.getValue(feature)] ?: return@fold acc
            acc.with(feature, stored)
        }
    }

    private fun Preferences.displayOptions() = DisplayOptions(
        palette = AppPalette.entries.firstOrNull { it.name == this[PALETTE] } ?: AppPalette.Classic,
        hideDashboardGrades = this[HIDE_DASHBOARD_GRADES] ?: false,
        largeProjectText = this[LARGE_PROJECT_TEXT] ?: false,
        projectMemberPhotos = this[PROJECT_MEMBER_PHOTOS] ?: false,
        hideGpa = this[HIDE_GPA] ?: false,
        hideGradeBreakdown = this[HIDE_GRADE_BREAKDOWN] ?: false,
        hideEventDescriptions = this[HIDE_EVENT_DESCRIPTIONS] ?: false,
        showWeekNumber = this[SHOW_WEEK_NUMBER] ?: false,
        shortCourseNames = this[SHORT_COURSE_NAMES] ?: true,
        showGridRooms = this[SHOW_GRID_ROOMS] ?: true,
        compactAssignments = this[COMPACT_ASSIGNMENTS] ?: false,
        separateEmptyGroups = this[SEPARATE_EMPTY_GROUPS] ?: false,
        showGroupSize = this[SHOW_GROUP_SIZE] ?: false,
        sortGroupMembers = this[SORT_GROUP_MEMBERS] ?: false,
        openTeamFirst = this[OPEN_TEAM_FIRST] ?: false,
        compactAgenda = this[COMPACT_AGENDA] ?: false,
        compactGrades = this[COMPACT_GRADES] ?: false,
        hapticsEnabled = this[HAPTICS_ENABLED] ?: true,
        agendaMode = AgendaMode.entries.firstOrNull { it.name == this[AGENDA_MODE] } ?: AgendaMode.Grid
    )

    override suspend fun updateDisplay(transform: (DisplayOptions) -> DisplayOptions) {
        dataStore.edit { preferences ->
            val display = transform(preferences.displayOptions())
            preferences[PALETTE] = display.palette.name
            preferences[HIDE_DASHBOARD_GRADES] = display.hideDashboardGrades
            preferences[LARGE_PROJECT_TEXT] = display.largeProjectText
            preferences[PROJECT_MEMBER_PHOTOS] = display.projectMemberPhotos
            preferences[HIDE_GPA] = display.hideGpa
            preferences[HIDE_GRADE_BREAKDOWN] = display.hideGradeBreakdown
            preferences[HIDE_EVENT_DESCRIPTIONS] = display.hideEventDescriptions
            preferences[SHOW_WEEK_NUMBER] = display.showWeekNumber
            preferences[SHORT_COURSE_NAMES] = display.shortCourseNames
            preferences[SHOW_GRID_ROOMS] = display.showGridRooms
            preferences[COMPACT_ASSIGNMENTS] = display.compactAssignments
            preferences[SEPARATE_EMPTY_GROUPS] = display.separateEmptyGroups
            preferences[SHOW_GROUP_SIZE] = display.showGroupSize
            preferences[SORT_GROUP_MEMBERS] = display.sortGroupMembers
            preferences[OPEN_TEAM_FIRST] = display.openTeamFirst
            preferences[COMPACT_AGENDA] = display.compactAgenda
            preferences[COMPACT_GRADES] = display.compactGrades
            preferences[HAPTICS_ENABLED] = display.hapticsEnabled
            preferences[AGENDA_MODE] = display.agendaMode.name
        }
    }

    override suspend fun setThemeMode(themeMode: ThemeMode) {
        dataStore.edit { preferences -> preferences[THEME_MODE] = themeMode.name }
    }

    override suspend fun setDynamicColorEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[DYNAMIC_COLOR] = enabled }
    }

    override suspend fun setAgendaColorMode(mode: AgendaColorMode) {
        dataStore.edit { preferences -> preferences[AGENDA_COLOR_MODE] = mode.name }
    }

    override suspend fun setRefreshInterval(feature: SyncFeature, minutes: Int) {
        dataStore.edit { preferences ->
            preferences[INTERVAL_KEYS.getValue(feature)] = clampRefreshMinutes(minutes)
        }
    }

    override suspend fun setClassReminderLeadMinutes(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[CLASS_REMINDER_LEAD] = clampReminderLeadMinutes(minutes)
        }
    }

    override suspend fun setDeadlineReminderLeadMinutes(minutes: Int) {
        dataStore.edit { preferences ->
            preferences[DEADLINE_REMINDER_LEAD] = clampReminderLeadMinutes(minutes)
        }
    }

    override suspend fun lastFetchedAt(feature: SyncFeature): Instant? {
        return dataStore.data.first()[LAST_FETCH_KEYS.getValue(feature)]
            ?.let(Instant::ofEpochMilli)
    }

    override suspend fun markFeatureFetched(feature: SyncFeature) {
        dataStore.edit { preferences ->
            preferences[LAST_FETCH_KEYS.getValue(feature)] = Instant.now().toEpochMilli()
        }
    }

    override suspend fun setLanguageTag(languageTag: String?) {
        dataStore.edit { preferences ->
            if (languageTag == null) preferences.remove(LANGUAGE_TAG) else preferences[LANGUAGE_TAG] = languageTag
        }
    }

    override suspend fun setCalendarSyncEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[CALENDAR_SYNC] = enabled }
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[BIOMETRIC_ENABLED] = enabled }
    }

    override suspend fun setGradeNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[NOTIFY_GRADES] = enabled }
    }

    override suspend fun setAbsenceNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[NOTIFY_ABSENCES] = enabled }
    }

    override suspend fun setAgendaNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[NOTIFY_AGENDA] = enabled }
    }

    override suspend fun setProjectNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[NOTIFY_PROJECTS] = enabled }
    }

    override suspend fun setDocumentNotificationsEnabled(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[NOTIFY_DOCUMENTS] = enabled }
    }

    override suspend fun markSynced() {
        dataStore.edit { preferences -> preferences[LAST_SYNC] = Instant.now().toEpochMilli() }
    }

    override suspend fun clearSyncMetadata() {
        dataStore.edit { preferences ->
            preferences.remove(LAST_SYNC)
            LAST_FETCH_KEYS.values.forEach(preferences::remove)
        }
    }

    override suspend fun setShowGradeLetters(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[SHOW_GRADE_LETTERS] = enabled }
    }

    override suspend fun setEstimateGrades(enabled: Boolean) {
        dataStore.edit { preferences -> preferences[ESTIMATE_GRADES] = enabled }
    }

    private companion object {
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val CALENDAR_SYNC = booleanPreferencesKey("calendar_sync")
        val LANGUAGE_TAG = stringPreferencesKey("language_tag")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val NOTIFY_ABSENCES = booleanPreferencesKey("notify_absences")
        val NOTIFY_AGENDA = booleanPreferencesKey("notify_agenda")
        val NOTIFY_DOCUMENTS = booleanPreferencesKey("notify_documents")
        val NOTIFY_GRADES = booleanPreferencesKey("notify_grades")
        val NOTIFY_PROJECTS = booleanPreferencesKey("notify_projects")
        val CLASS_REMINDER_LEAD = intPreferencesKey("class_reminder_lead_minutes")
        val DEADLINE_REMINDER_LEAD = intPreferencesKey("deadline_reminder_lead_minutes")
        val PALETTE = stringPreferencesKey("palette")
        val HIDE_DASHBOARD_GRADES = booleanPreferencesKey("hide_dashboard_grades")
        val LARGE_PROJECT_TEXT = booleanPreferencesKey("large_project_text")
        val PROJECT_MEMBER_PHOTOS = booleanPreferencesKey("project_member_photos")
        val SEPARATE_EMPTY_GROUPS = booleanPreferencesKey("separate_empty_groups")
        val SHOW_GROUP_SIZE = booleanPreferencesKey("show_group_size")
        val SORT_GROUP_MEMBERS = booleanPreferencesKey("sort_group_members")
        val OPEN_TEAM_FIRST = booleanPreferencesKey("open_team_first")
        val COMPACT_AGENDA = booleanPreferencesKey("compact_agenda")
        val COMPACT_GRADES = booleanPreferencesKey("compact_grades")
        val HIDE_GPA = booleanPreferencesKey("hide_gpa")
        val HIDE_GRADE_BREAKDOWN = booleanPreferencesKey("hide_grade_breakdown")
        val HIDE_EVENT_DESCRIPTIONS = booleanPreferencesKey("hide_event_descriptions")
        val SHOW_WEEK_NUMBER = booleanPreferencesKey("show_week_number")
        val SHORT_COURSE_NAMES = booleanPreferencesKey("short_course_names")
        val SHOW_GRID_ROOMS = booleanPreferencesKey("show_grid_rooms")
        val COMPACT_ASSIGNMENTS = booleanPreferencesKey("compact_assignments")
        val HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val AGENDA_MODE = stringPreferencesKey("default_agenda_mode")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val AGENDA_COLOR_MODE = stringPreferencesKey("agenda_color_mode")
        val SHOW_GRADE_LETTERS = booleanPreferencesKey("show_grade_letters")
        val ESTIMATE_GRADES = booleanPreferencesKey("estimate_grades")

        val INTERVAL_KEYS = SyncFeature.entries.associateWith {
            intPreferencesKey("refresh_interval_${it.name.lowercase()}")
        }
        val LAST_FETCH_KEYS = SyncFeature.entries.associateWith {
            longPreferencesKey("last_fetch_${it.name.lowercase()}")
        }
    }
}
