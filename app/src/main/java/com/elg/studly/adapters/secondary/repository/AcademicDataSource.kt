package com.elg.studly.adapters.secondary.repository

import com.elg.studly.adapters.secondary.api.MyGesApiService
import com.elg.studly.adapters.secondary.api.toCourseSyllabus
import com.elg.studly.adapters.secondary.api.toCourses
import com.elg.studly.adapters.secondary.api.toDocuments
import com.elg.studly.adapters.secondary.api.toNextProjectStepProjects
import com.elg.studly.adapters.secondary.api.toPracticalDocuments
import com.elg.studly.adapters.secondary.api.toPracticals
import com.elg.studly.adapters.secondary.api.toProjectDocuments
import com.elg.studly.adapters.secondary.api.toProjects
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.Course
import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectGroup
import com.elg.studly.domain.model.SyncFeature
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlin.math.max

internal data class AcademicData(
    val courses: List<Course>,
    val projects: List<Project>,
    val practicals: List<Practical>,
    val documents: List<AcademicDocument>
)

internal class AcademicDataSource(
    private val api: MyGesApiService,
    private val requests: SyncRequests
) {
    suspend fun fetch(years: List<String>, userId: String, due: Set<SyncFeature>): AcademicData = coroutineScope {
        val steps = async {
            if (SyncFeature.Projects in due) {
                optionalRequest { requests.call { api.nextProjectSteps() }?.toNextProjectStepProjects() }.orEmpty()
            } else emptyList()
        }
        val seen = mutableSetOf<String>()
        val courses = mutableListOf<Course>()
        val projects = mutableListOf<Project>()
        val practicals = mutableListOf<Practical>()
        val documents = mutableListOf<AcademicDocument>()
        for (year in years) {
            val data = fetchYear(year, userId, seen, SyncFeature.Documents in due)
            courses.addAll(data.courses)
            projects.addAll(data.projects)
            practicals.addAll(data.practicals)
            documents.addAll(data.documents)
        }
        AcademicData(
            courses.distinctBy { it.id },
            projects.mergeProjects().withNextProjectSteps(steps.await()),
            practicals.distinctBy { it.id },
            documents.distinctBy { it.id }
        )
    }

    private suspend fun fetchYear(
        year: String,
        userId: String,
        seen: MutableSet<String>,
        includeDocuments: Boolean
    ): AcademicData = coroutineScope {
        val annualProjects = async { requests.call { api.projects(year) } }
        val annualPracticals = async { requests.call { api.practicals(year) } }
        val annualFiles = async { if (includeDocuments) annualDocuments(year) else emptyList() }
        val courses = requests.call { api.courses(year) }?.toCourses().orEmpty()
        // A later duplicate can be the only row reporting that a course has files.
        val withFiles = if (includeDocuments) {
            courses.filter { it.fileCount > 0 && it.id !in seen }.distinctBy { it.id }
        } else emptyList()
        val newCourses = courses.filter { seen.add(it.id) }
        val enriched = async { enrichCourses(courses) }
        val projectFiles = async { requests.mapNotNull(newCourses) { api.courseProjects(it.id) } }
        val practicalFiles = async { requests.mapNotNull(newCourses) { api.coursePracticals(it.id) } }
        val files = async { courseDocuments(withFiles) }

        val projectPayloads = listOfNotNull(annualProjects.await()) + projectFiles.await()
        val practicalPayloads = listOfNotNull(annualPracticals.await()) + practicalFiles.await()
        val projects = projectPayloads.flatMap { it.toProjects(userId, year) }.mergeProjects()
        val practicals = practicalPayloads.flatMap { it.toPracticals(userId, year) }.distinctBy { it.id }
        val documents = if (includeDocuments) {
            buildList {
                addAll(annualFiles.await())
                addAll(files.await())
                val mine = projects.filter { it.groups.isEmpty() || it.groups.any { group -> group.isMine } }
                    .mapTo(mutableSetOf()) { it.id }
                val myPracticals = practicals.filter { it.groups.isEmpty() || it.groups.any { group -> group.isMine } }
                    .mapTo(mutableSetOf()) { it.id }
                projectPayloads.forEach { it.toProjectDocuments(year).filterTo(this) { doc -> doc.ownerId in mine } }
                practicalPayloads.forEach { it.toPracticalDocuments(year).filterTo(this) { doc -> doc.ownerId in myPracticals } }
                addAll(syllabusDocuments(enriched.await()))
            }
        } else emptyList()
        AcademicData(enriched.await(), projects, practicals, documents)
    }

    private suspend fun enrichCourses(courses: List<Course>): List<Course> {
        val missing = courses.filter { it.syllabus.isNullOrBlank() }.distinctBy { it.id }
        if (missing.isEmpty()) return courses
        val syllabuses = requests.map(missing) { course ->
            course.id to optionalRequest { api.syllabus(course.id)?.toCourseSyllabus() }
        }.toMap()
        return courses.map { course ->
            val text = syllabuses[course.id]
            if (course.syllabus.isNullOrBlank() && !text.isNullOrBlank()) course.copy(syllabus = text) else course
        }
    }

    private suspend fun annualDocuments(year: String): List<AcademicDocument> =
        requests.call { api.annualDocuments(year) }?.toDocuments(year).orEmpty().map { document ->
            document.copy(id = "annual:$year:${document.id}", downloadUrl = "me/annualDocuments/${document.id}")
        }

    private suspend fun courseDocuments(courses: List<Course>): List<AcademicDocument> =
        requests.map(courses) { course ->
            api.courseFiles(course.id)?.toDocuments().orEmpty().map { document ->
                document.copy(
                    id = "course:${course.id}:${document.id}",
                    downloadUrl = "me/${course.id}/files/${document.id}"
                )
            }
        }.flatten()
}

internal fun List<Project>.withNextProjectSteps(nextProjectStepProjects: List<Project>): List<Project> {
    if (nextProjectStepProjects.isEmpty()) return this
    val upcomingByProjectId = nextProjectStepProjects.associateBy { it.id }
    val mergedProjects = map { project ->
        val upcoming = upcomingByProjectId[project.id] ?: return@map project
        project.copy(
            name = project.name.ifBlank { upcoming.name },
            courseName = project.courseName ?: upcoming.courseName,
            groupName = project.groupName ?: upcoming.groupName,
            status = project.status ?: upcoming.status,
            deadline = listOfNotNull(project.deadline, upcoming.deadline).minOrNull(),
            steps = (project.steps + upcoming.steps).distinctBy { it.id },
            year = project.year ?: upcoming.year,
            courseId = project.courseId ?: upcoming.courseId,
            groups = (project.groups + upcoming.groups).distinctBy { it.id }
        )
    }
    val existingProjectIds = map { it.id }.toSet()
    return mergedProjects + nextProjectStepProjects.filter { it.id !in existingProjectIds }
}

internal fun syllabusDocuments(courses: List<Course>): List<AcademicDocument> {
    return courses.mapNotNull { course ->
        val syllabus = course.syllabus?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        AcademicDocument(
            id = "syllabus-${course.id}",
            title = "${course.name} syllabus",
            category = "Syllabus",
            year = course.year,
            mimeType = "application/pdf",
            fileName = "${course.name}_syllabus.pdf",
            downloadUrl = null,
            updatedAt = null,
            ownerId = course.id,
            inlineContent = syllabus
        )
    }
}

internal fun List<Project>.mergeProjects(): List<Project> {
    return groupBy { it.id }.values.map { projects ->
        projects.reduce { current, next ->
            current.copy(
                name = current.name.ifBlank { next.name },
                courseName = current.courseName ?: next.courseName,
                groupName = current.groupName ?: next.groupName,
                status = current.status ?: next.status,
                deadline = listOfNotNull(current.deadline, next.deadline).minOrNull(),
                steps = (current.steps + next.steps).distinctBy { it.id },
                fileCount = max(current.fileCount, next.fileCount),
                year = current.year ?: next.year,
                courseId = current.courseId ?: next.courseId,
                groups = mergeGroups(current.groups, next.groups),
                groupMode = current.groupMode ?: next.groupMode,
                maxStudents = current.maxStudents ?: next.maxStudents,
                minStudents = current.minStudents ?: next.minStudents
            )
        }
    }
}

internal fun mergeGroups(a: List<ProjectGroup>, b: List<ProjectGroup>): List<ProjectGroup> {
    return (a + b).groupBy { it.id }.values.map { duplicates ->
        duplicates.reduce { current, next ->
            current.copy(
                name = current.name.ifBlank { next.name },
                students = if (current.students.size >= next.students.size) current.students else next.students,
                isMine = current.isMine || next.isMine
            )
        }
    }
}
