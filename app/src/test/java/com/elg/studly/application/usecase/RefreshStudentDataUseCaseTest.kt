package com.elg.studly.application.usecase

import com.elg.studly.domain.model.DisplayOptions
import android.net.Uri
import com.elg.studly.application.ports.CalendarSyncPort
import com.elg.studly.application.ports.NotificationScheduler
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.application.ports.StudentDataRepository
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.AppError
import com.elg.studly.domain.model.AppException
import com.elg.studly.domain.model.Course
import com.elg.studly.domain.model.DashboardSummary
import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NewsItem
import com.elg.studly.domain.model.NotificationPreferences
import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectStep
import com.elg.studly.domain.model.ReminderTarget
import com.elg.studly.domain.model.StudentEvent
import com.elg.studly.domain.model.SyncFeature
import com.elg.studly.domain.model.UserSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.time.Instant

class RefreshStudentDataUseCaseTest {
    @Test
    fun refreshSyncsDataBeforeMarkingSettingsSynced() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingStudentDataRepository(events)
        val settingsRepository = RecordingSettingsRepository(events)
        val calendarSyncPort = RecordingCalendarSyncPort(events)
        val useCase = RefreshStudentDataUseCase(repository, settingsRepository, calendarSyncPort, RefreshStubNotificationScheduler())

        useCase()

        assertEquals(listOf("sync", "markSynced"), events)
    }

    @Test
    fun refreshSyncsCalendarWhenPreferenceIsEnabled() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingStudentDataRepository(events)
        val settingsRepository = RecordingSettingsRepository(events, calendarSyncEnabled = true)
        val calendarSyncPort = RecordingCalendarSyncPort(events)
        val useCase = RefreshStudentDataUseCase(repository, settingsRepository, calendarSyncPort, RefreshStubNotificationScheduler())
        val agenda = listOf(sampleAgendaEvent())
        repository.agenda.value = agenda

        useCase()

        assertEquals(listOf("sync", "calendar:1", "markSynced"), events)
        assertEquals(agenda, calendarSyncPort.syncedEvents)
        assertEquals(1, repository.agendaReads)
    }

    @Test
    fun refreshSchedulesReminderTargets() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingStudentDataRepository(events)
        val settingsRepository = RecordingSettingsRepository(events)
        val notificationScheduler = RefreshRecordingNotificationScheduler()
        val useCase = RefreshStudentDataUseCase(repository, settingsRepository, RecordingCalendarSyncPort(events), notificationScheduler)
        repository.agenda.value = listOf(sampleAgendaEvent())
        repository.projects.value = listOf(sampleProject())
        repository.practicals.value = listOf(samplePractical())

        useCase()

        assertEquals(
            listOf("agenda:event-1", "project-step:step-1", "practical:practical-1", "practical-step:practical-step-1"),
            notificationScheduler.targets.map { it.id }
        )
    }

    @Test
    fun refreshReportsCalendarAndReminderFailuresAfterSavingDataSyncTime() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingStudentDataRepository(events)
        val settingsRepository = RecordingSettingsRepository(events, calendarSyncEnabled = true)
        val calendarSyncPort = RecordingCalendarSyncPort(events).apply { failure = IllegalStateException("calendar") }
        val notificationScheduler = RefreshRecordingNotificationScheduler().apply { failure = IllegalStateException("notifications") }
        val useCase = RefreshStudentDataUseCase(repository, settingsRepository, calendarSyncPort, notificationScheduler)

        val failure = runCatching { useCase() }.exceptionOrNull() as AppException

        assertEquals(AppError.SyncIncomplete(calendarFailed = true, remindersFailed = true), failure.error)
        assertEquals(listOf("sync", "markSynced"), events)
    }

    @Test
    fun calendarFailureStillSchedulesReminders() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingStudentDataRepository(events)
        repository.agenda.value = listOf(sampleAgendaEvent())
        val calendar = RecordingCalendarSyncPort(events).apply { failure = IllegalStateException("calendar") }
        val notifications = RefreshRecordingNotificationScheduler()
        val useCase = RefreshStudentDataUseCase(repository, RecordingSettingsRepository(events, true), calendar, notifications)

        val failure = runCatching { useCase() }.exceptionOrNull() as AppException

        assertEquals(AppError.SyncIncomplete(calendarFailed = true, remindersFailed = false), failure.error)
        assertEquals(listOf("agenda:event-1"), notifications.targets.map { it.id })
        assertEquals(listOf("sync", "markSynced"), events)
    }

    @Test
    fun reminderFailureIsReportedWhenCalendarSyncIsDisabled() = runTest {
        val events = mutableListOf<String>()
        val calendar = RecordingCalendarSyncPort(events).apply { failure = IllegalStateException("disabled") }
        val notifications = RefreshRecordingNotificationScheduler().apply { failure = IllegalStateException("reminders") }
        val useCase = RefreshStudentDataUseCase(RecordingStudentDataRepository(events), RecordingSettingsRepository(events), calendar, notifications)

        val failure = runCatching { useCase() }.exceptionOrNull() as AppException

        assertEquals(AppError.SyncIncomplete(calendarFailed = false, remindersFailed = true), failure.error)
        assertEquals(listOf("sync", "markSynced"), events)
    }

    @Test
    fun cancelledCalendarSyncStopsBeforeSchedulingReminders() = runTest {
        val events = mutableListOf<String>()
        val cancellation = CancellationException("cancelled")
        val repository = RecordingStudentDataRepository(events)
        repository.agenda.value = listOf(sampleAgendaEvent())
        val calendar = RecordingCalendarSyncPort(events).apply { failure = cancellation }
        val notifications = RefreshRecordingNotificationScheduler()
        val useCase = RefreshStudentDataUseCase(repository, RecordingSettingsRepository(events, true), calendar, notifications)

        assertSame(cancellation, runCatching { useCase() }.exceptionOrNull())
        assertEquals(emptyList<ReminderTarget>(), notifications.targets)
        assertEquals(listOf("sync"), events)
    }

    @Test
    fun cancelledReminderSchedulingDoesNotMarkSyncComplete() = runTest {
        val events = mutableListOf<String>()
        val cancellation = CancellationException("cancelled")
        val notifications = RefreshRecordingNotificationScheduler().apply { failure = cancellation }
        val useCase = RefreshStudentDataUseCase(RecordingStudentDataRepository(events), RecordingSettingsRepository(events), RecordingCalendarSyncPort(events), notifications)

        assertSame(cancellation, runCatching { useCase() }.exceptionOrNull())
        assertEquals(listOf("sync"), events)
    }

    @Test
    fun buildReminderTargetsUsesProjectDeadlineWhenProjectHasNoStepDeadline() {
        val deadline = Instant.parse("2026-06-30T12:00:00Z")
        val targets = buildReminderTargets(
            agenda = emptyList(),
            projects = listOf(
                Project(
                    id = "project-1",
                    name = "Project",
                    courseName = null,
                    groupName = null,
                    status = null,
                    deadline = deadline,
                    steps = emptyList(),
                    fileCount = 0
                ),
                Project(
                    id = "project-2",
                    name = "Project 2",
                    courseName = null,
                    groupName = null,
                    status = null,
                    deadline = null,
                    steps = listOf(ProjectStep("step-2", "Todo", null, null)),
                    fileCount = 0
                )
            ),
            practicals = listOf(
                Practical(
                    id = "practical-1",
                    name = "Lab",
                    courseName = null,
                    startsAt = null,
                    endsAt = null,
                    room = null,
                    status = null,
                    steps = listOf(ProjectStep("practical-step-2", "Todo", null, null))
                )
            )
        )

        assertEquals(listOf("project:project-1"), targets.map { it.id })
    }

    @Test
    fun clearCacheClearsLocalDataBeforeSyncMetadata() = runTest {
        val events = mutableListOf<String>()
        val repository = RecordingStudentDataRepository(events)
        val settingsRepository = RecordingSettingsRepository(events)
        val useCase = ClearCacheUseCase(repository, settingsRepository)

        useCase()

        assertEquals(listOf("clearCache", "clearSyncMetadata"), events)
    }
}

private class RecordingStudentDataRepository(
    private val events: MutableList<String>
) : StudentDataRepository {
    val agenda = MutableStateFlow(emptyList<AgendaEvent>())
    val projects = MutableStateFlow(emptyList<Project>())
    val practicals = MutableStateFlow(emptyList<Practical>())

    override fun observeDashboard(): Flow<DashboardSummary> = flowOf(DashboardSummary(null, null, emptyList(), emptyList(), emptyList(), null))
    var agendaReads = 0
    override fun observeAgenda(): Flow<List<AgendaEvent>> {
        agendaReads++
        return agenda
    }
    override fun observeGrades(): Flow<List<Grade>> = flowOf(emptyList())
    override fun observeAbsences(): Flow<List<Absence>> = flowOf(emptyList())
    override fun observeCourses(): Flow<List<Course>> = flowOf(emptyList())
    override fun observeProjects(): Flow<List<Project>> = projects
    override fun observePracticals(): Flow<List<Practical>> = practicals
    override fun observeDocuments(): Flow<List<AcademicDocument>> = flowOf(emptyList())
    override fun observeDirectory(): Flow<List<DirectoryPerson>> = flowOf(emptyList())
    override fun observeNews(): Flow<List<NewsItem>> = flowOf(emptyList())
    override fun observeEvents(): Flow<List<StudentEvent>> = flowOf(emptyList())

    override suspend fun syncAll(force: Boolean, features: Set<SyncFeature>?) {
        events += "sync"
    }

    override suspend fun clearCache() {
        events += "clearCache"
    }
    override suspend fun downloadDocument(document: AcademicDocument, onProgress: (Float?) -> Unit): Uri = Uri.EMPTY
    override suspend fun joinGroup(courseId: String, projectId: String, groupId: String) {}
    override suspend fun leaveGroup(courseId: String, projectId: String, groupId: String) {}
    override suspend fun subscribeEvent(eventId: String) {}
    override suspend fun unsubscribeEvent(eventId: String) {}
    override suspend fun projectMessages(groupId: String) = emptyList<com.elg.studly.domain.model.ProjectMessage>()
    override suspend fun sendProjectMessage(groupId: String, message: String) {}
}

private class RecordingSettingsRepository(
    private val events: MutableList<String>,
    calendarSyncEnabled: Boolean = false
) : SettingsRepository {
    override val settings: Flow<UserSettings> = MutableStateFlow(
        UserSettings(
            languageTag = null,
            notifications = NotificationPreferences(true, true, true, true, true),
            calendarSyncEnabled = calendarSyncEnabled,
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

    override suspend fun markSynced() {
        events += "markSynced"
    }

    override suspend fun clearSyncMetadata() {
        events += "clearSyncMetadata"
    }

    override suspend fun setShowGradeLetters(enabled: Boolean) = Unit
    override suspend fun setEstimateGrades(enabled: Boolean) = Unit
}

private class RecordingCalendarSyncPort(
    private val events: MutableList<String>
) : CalendarSyncPort {
    var syncedEvents = emptyList<AgendaEvent>()
    var failure: Throwable? = null

    override suspend fun sync(events: List<AgendaEvent>) {
        failure?.let { throw it }
        syncedEvents = events
        this.events += "calendar:${events.size}"
    }

    override suspend fun availableCalendars(): List<com.elg.studly.domain.model.CalendarAccount> = emptyList()
    override suspend fun selectedCalendarId(): Long? = null
    override suspend fun selectCalendar(id: Long) = Unit
}

private open class RefreshStubNotificationScheduler : NotificationScheduler {
    override fun ensureChannels() = Unit
    override suspend fun scheduleStudentSync(intervalMinutes: Long) = Unit
    override suspend fun runStudentSyncNow() = Unit
    override suspend fun cancelStudentSync() = Unit
    override suspend fun showSyncFailure() = Unit
    override suspend fun showNewGrade(grade: Grade) = Unit
    override suspend fun showNewAbsence(absence: Absence) = Unit
    override suspend fun showAgendaChange(event: AgendaEvent) = Unit
    override suspend fun showProjectDeadline(project: Project) = Unit
    override suspend fun showNewDocument(document: AcademicDocument) = Unit
    override open suspend fun scheduleReminders(targets: List<ReminderTarget>, classLeadMinutes: Int, deadlineLeadMinutes: Int) = Unit
}

private class RefreshRecordingNotificationScheduler : RefreshStubNotificationScheduler() {
    var targets = emptyList<ReminderTarget>()
    var failure: Throwable? = null

    override suspend fun scheduleReminders(targets: List<ReminderTarget>, classLeadMinutes: Int, deadlineLeadMinutes: Int) {
        failure?.let { throw it }
        this.targets = targets
    }
}

private fun sampleAgendaEvent(): AgendaEvent {
    val startsAt = Instant.parse("2026-06-12T08:00:00Z")
    return AgendaEvent(
        id = "event-1",
        title = "Math",
        startsAt = startsAt,
        endsAt = startsAt.plusSeconds(3600),
        room = "A101",
        teacher = "Teacher",
        type = "Course",
        modality = "Présentiel",
        courseId = "course-1"
    )
}

private fun sampleProject(): Project {
    val deadline = Instant.parse("2026-06-30T12:00:00Z")
    return Project(
        id = "project-1",
        name = "Project",
        courseName = null,
        groupName = null,
        status = null,
        deadline = null,
        steps = listOf(ProjectStep("step-1", "Submit", deadline, null)),
        fileCount = 0
    )
}

private fun samplePractical(): Practical {
    val start = Instant.parse("2026-06-13T08:00:00Z")
    val deadline = Instant.parse("2026-06-20T12:00:00Z")
    return Practical(
        id = "practical-1",
        name = "Lab",
        courseName = null,
        startsAt = start,
        endsAt = start.plusSeconds(3600),
        room = null,
        status = null,
        steps = listOf(ProjectStep("practical-step-1", "", deadline, null))
    )
}
