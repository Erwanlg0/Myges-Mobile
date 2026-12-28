package com.elg.studly.application.usecase

import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.application.ports.NotificationScheduler
import com.elg.studly.application.ports.SessionRepository
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NotificationPreferences
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ReminderTarget
import com.elg.studly.domain.model.Session
import com.elg.studly.domain.model.SyncFeature
import com.elg.studly.domain.model.UserSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class CompleteOAuthLoginUseCaseTest {
    @Test
    fun completeOAuthLoginStoresTokenAndSchedulesSync() = runTest {
        val sessionRepository = RecordingSessionRepository()
        val notificationScheduler = RecordingNotificationScheduler()
        val useCase = CompleteOAuthLoginUseCase(sessionRepository, StubSettingsRepository(), notificationScheduler)
        val expiresAt = Instant.parse("2026-06-12T12:00:00Z")

        useCase("oauth-token", expiresAt)

        assertEquals("oauth-token", sessionRepository.accessToken)
        assertEquals(expiresAt, sessionRepository.expiresAt)
        assertTrue(sessionRepository.enableBiometric)
        assertTrue(notificationScheduler.channelsEnsured)
        assertTrue(notificationScheduler.syncScheduled)
    }
}

private class RecordingSessionRepository : SessionRepository {
    var accessToken: String? = null
    var expiresAt: Instant? = null
    var enableBiometric: Boolean = false
    override val session: StateFlow<Session?> = MutableStateFlow(null)
    override val hasLockedBiometricSession: StateFlow<Boolean> = MutableStateFlow(false)

    override fun currentSession(): Session? = null
    override fun invalidateSession() = Unit

    override suspend fun authenticateWithToken(accessToken: String, expiresAt: Instant?, enableBiometric: Boolean) {
        this.accessToken = accessToken
        this.expiresAt = expiresAt
        this.enableBiometric = enableBiometric
    }

    override suspend fun unlockWithBiometrics() = Unit
    override suspend fun logout() = Unit
}

private class RecordingNotificationScheduler : NotificationScheduler {
    var channelsEnsured = false
    var syncScheduled = false

    override fun ensureChannels() {
        channelsEnsured = true
    }

    override suspend fun scheduleStudentSync(intervalMinutes: Long) {
        syncScheduled = true
    }

    override suspend fun runStudentSyncNow() = Unit
    override suspend fun cancelStudentSync() = Unit
    override suspend fun showSyncFailure() = Unit
    override suspend fun showNewGrade(grade: Grade) = Unit
    override suspend fun showNewAbsence(absence: Absence) = Unit
    override suspend fun showAgendaChange(event: AgendaEvent) = Unit
    override suspend fun showProjectDeadline(project: Project) = Unit
    override suspend fun showNewDocument(document: AcademicDocument) = Unit
    override suspend fun scheduleReminders(targets: List<ReminderTarget>, classLeadMinutes: Int, deadlineLeadMinutes: Int) = Unit
}

private class StubSettingsRepository : SettingsRepository {
    override val settings = MutableStateFlow(
        UserSettings(
            languageTag = null,
            notifications = NotificationPreferences(true, true, true, true, true),
            calendarSyncEnabled = false,
            biometricEnabled = true,
            lastSyncAt = null
        )
    )

    override suspend fun setLanguageTag(languageTag: String?) = Unit
    override suspend fun setCalendarSyncEnabled(enabled: Boolean) = Unit
    override suspend fun setBiometricEnabled(enabled: Boolean) = Unit
    override suspend fun setGradeNotificationsEnabled(enabled: Boolean) = Unit
    override suspend fun setAbsenceNotificationsEnabled(enabled: Boolean) = Unit
    override suspend fun setAgendaNotificationsEnabled(enabled: Boolean) = Unit
    override suspend fun setProjectNotificationsEnabled(enabled: Boolean) = Unit
    override suspend fun setDocumentNotificationsEnabled(enabled: Boolean) = Unit
    override suspend fun updateDisplay(transform: (DisplayOptions) -> DisplayOptions) = Unit
    override suspend fun setThemeMode(themeMode: com.elg.studly.domain.model.ThemeMode) = Unit
    override suspend fun setDynamicColorEnabled(enabled: Boolean) = Unit
    override suspend fun setAgendaColorMode(mode: com.elg.studly.domain.model.AgendaColorMode) = Unit
    override suspend fun setRefreshInterval(feature: SyncFeature, minutes: Int) = Unit
    override suspend fun setClassReminderLeadMinutes(minutes: Int) = Unit
    override suspend fun setDeadlineReminderLeadMinutes(minutes: Int) = Unit
    override suspend fun lastFetchedAt(feature: SyncFeature): Instant? = null
    override suspend fun markFeatureFetched(feature: SyncFeature) = Unit
    override suspend fun markSynced() = Unit
    override suspend fun clearSyncMetadata() = Unit
    override suspend fun setShowGradeLetters(enabled: Boolean) = Unit
    override suspend fun setEstimateGrades(enabled: Boolean) = Unit
}
