package com.elg.studly.application.usecase

import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.DashboardSummary
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.StudentProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncPhase { Idle, Initial, Updating }

// WorkManager and the visible screen share a preview, never a partial database snapshot.
@Singleton
class StudentSyncProgress @Inject constructor() {
    private val currentPhase = MutableStateFlow(SyncPhase.Idle)
    private val pending = MutableStateFlow<DashboardSummary?>(null)
    val phase = currentPhase.asStateFlow()
    val preview = pending.asStateFlow()

    internal fun start(firstSync: Boolean) {
        currentPhase.value = if (firstSync) SyncPhase.Initial else SyncPhase.Updating
        if (firstSync) pending.value = DashboardSummary(null, null, emptyList(), emptyList(), emptyList(), null)
    }

    internal fun showProfile(profile: StudentProfile) {
        pending.update { it?.copy(profile = profile) }
    }

    internal fun showAgenda(events: List<AgendaEvent>, now: Instant) {
        if (pending.value == null) return
        val next = events.asSequence().filter { it.endsAt > now }.minByOrNull { it.startsAt }
        pending.update { it?.copy(nextEvent = next) }
    }

    internal fun showGrades(grades: List<Grade>) {
        if (pending.value == null) return
        val latest = grades.latestDashboardGrades()
        pending.update { it?.copy(latestGrades = latest) }
    }

    internal fun finish() {
        pending.value = null
        currentPhase.value = SyncPhase.Idle
    }
}

internal fun List<Grade>.latestDashboardGrades(): List<Grade> =
    dashboardAssessments(Grade::id, Grade::subject, Grade::value, Grade::average)
        .dashboardTopThree(compareByDescending<Grade> { it.date }.thenByDescending { it.id })

internal fun <T> List<T>.dashboardAssessments(
    id: (T) -> String,
    subject: (T) -> String,
    value: (T) -> Double?,
    average: (T) -> Double?
): Sequence<T> {
    // A calculated course average may have no average field when only its assessments were supplied.
    val courseIds by lazy {
        mapNotNullTo(mutableSetOf()) { grade ->
            val key = id(grade)
            when {
                key.endsWith("-exam") -> key.removeSuffix("-exam")
                "-cc-" in key -> key.substringBeforeLast("-cc-")
                else -> null
            }
        }
    }
    return asSequence().filter { grade ->
        val score = value(grade) ?: return@filter false
        subject(grade).isNotBlank() || (score != average(grade) && id(grade) !in courseIds)
    }
}

internal fun <T> Sequence<T>.dashboardTopThree(order: Comparator<T>): List<T> {
    val result = ArrayList<T>(3)
    for (item in this) {
        var index = result.size
        while (index > 0 && order.compare(item, result[index - 1]) < 0) index--
        if (index == 3) continue
        if (result.size == 3) result.removeAt(2)
        result.add(index, item)
    }
    return result
}
