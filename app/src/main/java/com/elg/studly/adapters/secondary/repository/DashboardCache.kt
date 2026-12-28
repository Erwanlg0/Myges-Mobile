package com.elg.studly.adapters.secondary.repository

import com.elg.studly.adapters.secondary.storage.GradeEntity
import com.elg.studly.adapters.secondary.storage.ProjectEntity
import com.elg.studly.adapters.secondary.storage.ProjectStepEntity
import com.elg.studly.adapters.secondary.storage.StudentDao
import com.elg.studly.adapters.secondary.storage.toDomain
import com.elg.studly.application.usecase.dashboardAssessments
import com.elg.studly.application.usecase.dashboardTopThree
import com.elg.studly.application.usecase.latestDashboardGrades
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.Project
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

internal fun List<GradeEntity>.cachedDashboardGrades(): List<Grade> {
    // LocalDate.toString() sorts chronologically except for signed, extended years.
    if (any { it.dateIso != null && it.dateIso.length != 10 }) {
        return map { it.toDomain() }.latestDashboardGrades()
    }
    return dashboardAssessments(GradeEntity::id, GradeEntity::subject, GradeEntity::value, GradeEntity::average)
        .dashboardTopThree(compareByDescending<GradeEntity> { it.dateIso }.thenByDescending { it.id })
        .map { it.toDomain() }
}

// Room only invalidates on writes. Advance at the next deadline even when offline.
private fun <T> observeUntilExpiry(
    now: () -> Long,
    query: (Long) -> Flow<T>,
    expiresAt: (T) -> Long?
): Flow<T> = channelFlow {
    val cutoff = MutableStateFlow(now())
    cutoff.collectLatest { after ->
        query(after).distinctUntilChanged().collectLatest { result ->
            val expiry = expiresAt(result)
            if (expiry == null || expiry > now()) send(result)
            if (expiry != null) {
                delay(expiry - now())
                cutoff.value = maxOf(expiry, now())
            }
        }
    }
}

internal fun StudentDao.observeDashboardEvent(now: () -> Long): Flow<AgendaEvent?> =
    observeUntilExpiry(now, ::observeNextEvent) { it?.endsAtEpochMillis }.map { it?.toDomain() }

private data class DueProject(val deadline: Long, val project: Project)

internal fun StudentDao.observeDueProjects(now: () -> Long): Flow<List<Project>> =
    observeUntilExpiry(now, ::dueProjectsAfter) { it.firstOrNull()?.deadline }
        .map { due -> due.map { it.project } }
        .distinctUntilChanged()
        .flatMapLatest { projects ->
            if (projects.isEmpty()) return@flatMapLatest flowOf(emptyList())
            observeGroupsForProjects(projects.map { it.id }).map { groups ->
                val byProject = groups.groupBy { it.projectId }
                projects.map { project ->
                    project.copy(groups = byProject[project.id].orEmpty().map { it.toDomain() })
                }
            }
        }

private fun StudentDao.dueProjectsAfter(cutoff: Long): Flow<List<DueProject>> =
    combine(observeProjects(), observeProjectSteps()) { projects, steps ->
        val stepsByProject = steps.groupBy { it.projectId }
        projects.asSequence().mapNotNull { project ->
            if (project.name.isBlank()) return@mapNotNull null
            project.nextDeadline(stepsByProject[project.id].orEmpty(), cutoff)?.let { it to project }
        }.dashboardTopThree(compareBy { it.first }).map { (deadline, project) ->
            DueProject(deadline, project.toDomain(stepsByProject[project.id].orEmpty()))
        }
    }

private fun ProjectEntity.nextDeadline(steps: List<ProjectStepEntity>, cutoff: Long): Long? {
    var next = deadlineEpochMillis?.takeIf { it > cutoff }
    for (step in steps) {
        val deadline = step.deadlineEpochMillis ?: continue
        if (deadline > cutoff && (next == null || deadline < next)) next = deadline
    }
    return next
}
