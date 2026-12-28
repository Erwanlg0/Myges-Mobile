package com.elg.studly.application.usecase

import com.elg.studly.application.ports.CalendarSyncPort
import com.elg.studly.application.ports.NotificationScheduler
import com.elg.studly.application.ports.SessionRepository
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.application.ports.StudentDataRepository
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.AppError
import com.elg.studly.domain.model.AppException
import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.RefreshIntervals
import com.elg.studly.domain.model.ReminderKind
import com.elg.studly.domain.model.ReminderTarget
import com.elg.studly.domain.model.SyncFeature
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

class CompleteOAuthLoginUseCase @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val settingsRepository: SettingsRepository,
    private val notificationScheduler: NotificationScheduler
) {
    suspend operator fun invoke(accessToken: String, expiresAt: Instant?) {
        val settings = settingsRepository.settings.first()
        sessionRepository.authenticateWithToken(accessToken, expiresAt, settings.biometricEnabled)
        notificationScheduler.ensureChannels()
        val intervalMinutes = settings.refreshIntervals.smallestIntervalMinutes().toLong()
        notificationScheduler.scheduleStudentSync(intervalMinutes)
        notificationScheduler.runStudentSyncNow()
    }
}

class LogoutUseCase @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val notificationScheduler: NotificationScheduler,
    private val studentDataRepository: StudentDataRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke() {
        notificationScheduler.cancelStudentSync()
        studentDataRepository.clearCache()
        settingsRepository.clearSyncMetadata()
        sessionRepository.logout()
    }
}

internal suspend fun SettingsRepository.isFeatureDue(
    feature: SyncFeature,
    intervals: RefreshIntervals,
    now: Instant
): Boolean {
    val last = lastFetchedAt(feature) ?: return true
    return last.isAfter(now) || Duration.between(last, now).toMinutes() >= intervals.minutesFor(feature)
}

class RefreshStudentDataUseCase @Inject constructor(
    private val repository: StudentDataRepository,
    private val settingsRepository: SettingsRepository,
    private val calendarSyncPort: CalendarSyncPort,
    private val notificationScheduler: NotificationScheduler
) {

    internal suspend fun isCacheFresh(now: Instant = Instant.now()): Boolean {
        val settings = settingsRepository.settings.first()
        if (settings.lastSyncAt == null) return false
        return SyncFeature.entries.none { settingsRepository.isFeatureDue(it, settings.refreshIntervals, now) }
    }

    suspend operator fun invoke(force: Boolean = false, features: Set<SyncFeature>? = null) {
        repository.syncAll(force, features)
        val settings = settingsRepository.settings.first()
        var calendarFailed = false
        var cachedAgenda: List<AgendaEvent>? = null
        suspend fun agenda(): List<AgendaEvent> =
            cachedAgenda ?: repository.observeAgenda().first().also { cachedAgenda = it }

        if (settings.calendarSyncEnabled) {
            runCatching { calendarSyncPort.sync(agenda()) }
                .onFailure {
                    if (it is CancellationException) throw it
                    calendarFailed = true
                }
        }
        val remindersFailed = runCatching {
            notificationScheduler.scheduleReminders(
                buildReminderTargets(
                    agenda = agenda(),
                    projects = repository.observeProjects().first(),
                    practicals = repository.observePracticals().first()
                ),
                classLeadMinutes = settings.classReminderLeadMinutes,
                deadlineLeadMinutes = settings.deadlineReminderLeadMinutes
            )
        }.onFailure { if (it is CancellationException) throw it }.isFailure
        settingsRepository.markSynced()
        if (calendarFailed || remindersFailed) {
            throw AppException(AppError.SyncIncomplete(calendarFailed, remindersFailed))
        }
    }
}


internal fun buildReminderTargets(
    agenda: List<AgendaEvent>,
    projects: List<Project>,
    practicals: List<Practical>
): List<ReminderTarget> = buildList {
    agenda.forEach { event ->
        add(ReminderTarget("agenda:${event.id}", event.title, event.startsAt, ReminderKind.Class, "agenda?id=${event.id}"))
    }
    projects.forEach { project ->
        val beforeSteps = size
        for (step in project.steps) {
            val deadline = step.deadline ?: continue
            add(ReminderTarget("project-step:${step.id}", stepLabel(project.name, step.title), deadline, ReminderKind.Deadline, "projects?id=${project.id}"))
        }
        if (size == beforeSteps) {
            project.deadline?.let { due ->
                add(ReminderTarget("project:${project.id}", project.name, due, ReminderKind.Deadline, "projects?id=${project.id}"))
            }
        }
    }
    practicals.forEach { practical ->
        practical.startsAt?.let { start ->
            add(ReminderTarget("practical:${practical.id}", practical.name, start, ReminderKind.Class, "practicals"))
        }
        for (step in practical.steps) {
            val deadline = step.deadline ?: continue
            add(ReminderTarget("practical-step:${step.id}", stepLabel(practical.name, step.title), deadline, ReminderKind.Deadline, "practicals"))
        }
    }
}

private fun stepLabel(parent: String, step: String): String =
    listOf(parent, step).filter { it.isNotBlank() }.joinToString(" · ")

class ClearCacheUseCase @Inject constructor(
    private val repository: StudentDataRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend operator fun invoke() {
        repository.clearCache()
        settingsRepository.clearSyncMetadata()
    }
}

class UpdateReminderLeadUseCase @Inject constructor(
    private val repository: SettingsRepository,
    private val studentDataRepository: StudentDataRepository,
    private val notificationScheduler: NotificationScheduler
) {
    suspend fun classReminderLead(minutes: Int) {
        repository.setClassReminderLeadMinutes(minutes)
        rescheduleReminders()
    }

    suspend fun deadlineReminderLead(minutes: Int) {
        repository.setDeadlineReminderLeadMinutes(minutes)
        rescheduleReminders()
    }

    private suspend fun rescheduleReminders() {
        val settings = repository.settings.first()
        runCatching {
            notificationScheduler.scheduleReminders(
                buildReminderTargets(
                    agenda = studentDataRepository.observeAgenda().first(),
                    projects = studentDataRepository.observeProjects().first(),
                    practicals = studentDataRepository.observePracticals().first()
                ),
                classLeadMinutes = settings.classReminderLeadMinutes,
                deadlineLeadMinutes = settings.deadlineReminderLeadMinutes
            )
        }.onFailure {
            if (it is CancellationException) throw it
            throw AppException(AppError.SyncIncomplete(calendarFailed = false, remindersFailed = true))
        }
    }
}


class RescheduleSyncUseCase @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val notificationScheduler: NotificationScheduler
) {
    suspend operator fun invoke() {
        val intervalMinutes = settingsRepository.settings.first().refreshIntervals.smallestIntervalMinutes().toLong()
        notificationScheduler.scheduleStudentSync(intervalMinutes)
    }
}
