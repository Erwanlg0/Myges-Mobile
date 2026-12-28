package com.elg.studly.adapters.primary.ui

import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectGroup
import com.elg.studly.domain.model.ProjectProgress
import com.elg.studly.domain.model.ProjectStep
import com.elg.studly.domain.model.progress
import java.time.Instant

internal data class AssignmentUi(
    val id: String,
    val name: String,
    val courseName: String?,
    val status: String?,
    val steps: List<ProjectStep>,
    val groups: List<ProjectGroup>,
    val progress: ProjectProgress,
    val year: String?,
    val deadline: Instant? = null,
    val fileCount: Int? = null,
    val groupName: String? = null,
    val groupMode: String? = null,
    val maxStudents: Int? = null,
    val minStudents: Int? = null,
    val session: PracticalSession? = null
)

internal data class PracticalSession(val start: Instant?, val end: Instant?, val room: String?)

internal fun Project.toAssignment() = AssignmentUi(
    id, name, courseName, status, steps, groups, progress(), year,
    deadline, fileCount, groupName, groupMode, maxStudents, minStudents
)

internal fun Practical.toAssignment() = AssignmentUi(
    id, name, courseName, status, steps, groups, progress(), year,
    session = PracticalSession(startsAt, endsAt, room)
)
