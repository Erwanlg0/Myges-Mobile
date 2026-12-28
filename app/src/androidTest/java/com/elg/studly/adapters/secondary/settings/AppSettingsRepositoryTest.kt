package com.elg.studly.adapters.secondary.settings

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.elg.studly.domain.model.AgendaMode
import com.elg.studly.domain.model.AppPalette
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.SyncFeature
import com.elg.studly.domain.model.ThemeMode
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AppSettingsRepositoryTest {

    @get:Rule
    val temporary = TemporaryFolder()

    private fun TestScope.repository(): AppSettingsRepository {
        val store = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(temporary.root, "studly.preferences_pb")
        }
        return AppSettingsRepository(store)
    }

    @Test
    fun displayChangesPersistIndependently() = runTest {
        val repository = repository()
        assertEquals(DisplayOptions(), repository.settings.first().display)
        repository.updateDisplay { it.copy(palette = AppPalette.Forest) }
        repository.updateDisplay { it.copy(hideDashboardGrades = true) }
        repository.updateDisplay { it.copy(largeProjectText = true) }
        repository.updateDisplay { it.copy(projectMemberPhotos = true) }
        assertEquals(
            DisplayOptions(AppPalette.Forest, hideDashboardGrades = true, largeProjectText = true, projectMemberPhotos = true),
            repository.settings.first().display
        )
    }

    @Test
    fun studyPresentationOptionsPersistAcrossOtherChanges() = runTest {
        val repository = repository()
        val display = DisplayOptions(
            hideGpa = true, hideGradeBreakdown = true, hideEventDescriptions = true,
            showWeekNumber = true, shortCourseNames = false, showGridRooms = false, compactAssignments = true,
            separateEmptyGroups = true, showGroupSize = true, sortGroupMembers = true,
            openTeamFirst = true, compactAgenda = true, compactGrades = true
        )
        repository.updateDisplay { display }
        repository.updateDisplay { it.copy(hapticsEnabled = false) }
        assertEquals(display.copy(hapticsEnabled = false), repository.settings.first().display)
    }

    @Test
    fun agendaAndHapticsHaveIndependentDefaultsAndUpdates() = runTest {
        val repository = repository()
        val defaults = repository.settings.first().display
        assertTrue(defaults.hapticsEnabled)
        assertEquals(AgendaMode.Grid, defaults.agendaMode)

        repository.updateDisplay { it.copy(hapticsEnabled = false) }
        for (mode in AgendaMode.entries) {
            repository.updateDisplay { it.copy(agendaMode = mode) }
            val saved = repository.settings.first().display
            assertEquals(mode, saved.agendaMode)
            assertFalse(saved.hapticsEnabled)
        }
        repository.updateDisplay { it.copy(hapticsEnabled = true) }
        assertEquals(AgendaMode.List, repository.settings.first().display.agendaMode)
    }

    @Test
    fun defaultSettingsAreCorrect() = runTest {
        val repository = repository()
        val settings = repository.settings.first()
        
        assertEquals(null, settings.languageTag)
        assertEquals(ThemeMode.System, settings.themeMode)
        assertFalse(settings.calendarSyncEnabled)
        assertFalse(settings.biometricEnabled)
        assertFalse(settings.dynamicColorEnabled)
        assertTrue(settings.notifications.grades)
        assertTrue(settings.notifications.absences)
        assertFalse(settings.notifications.agenda)
        assertFalse(settings.notifications.projects)
        assertFalse(settings.notifications.documents)
    }

    @Test
    fun updatesAndReadsSettings() = runTest {
        val repository = repository()
        repository.setLanguageTag("en")
        repository.setThemeMode(ThemeMode.Dark)
        repository.setCalendarSyncEnabled(true)
        repository.setBiometricEnabled(true)
        repository.setDynamicColorEnabled(true)
        
        val settings = repository.settings.first()
        
        assertEquals("en", settings.languageTag)
        assertEquals(ThemeMode.Dark, settings.themeMode)
        assertTrue(settings.calendarSyncEnabled)
        assertTrue(settings.biometricEnabled)
        assertTrue(settings.dynamicColorEnabled)
    }

    @Test
    fun handlesSyncMetadata() = runTest {
        val repository = repository()
        repository.markSynced()
        repository.markFeatureFetched(SyncFeature.Agenda)
        
        val settings = repository.settings.first()
        assertTrue(settings.lastSyncAt != null)
        assertTrue(repository.lastFetchedAt(SyncFeature.Agenda) != null)
        
        repository.clearSyncMetadata()
        
        val clearedSettings = repository.settings.first()
        assertEquals(null, clearedSettings.lastSyncAt)
        assertEquals(null, repository.lastFetchedAt(SyncFeature.Agenda))
    }
}
