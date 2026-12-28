package com.elg.studly.adapters.secondary.repository

import com.elg.studly.domain.model.DisplayOptions
import android.content.Context
import com.elg.studly.adapters.secondary.api.MyGesApiService
import com.elg.studly.adapters.secondary.storage.AbsenceEntity
import com.elg.studly.adapters.secondary.storage.AcademicDocumentEntity
import com.elg.studly.adapters.secondary.storage.AgendaEventEntity
import com.elg.studly.adapters.secondary.storage.CourseEntity
import com.elg.studly.adapters.secondary.storage.DirectoryPersonEntity
import com.elg.studly.adapters.secondary.storage.GradeEntity
import com.elg.studly.adapters.secondary.storage.NewsEntity
import com.elg.studly.adapters.secondary.storage.PracticalEntity
import com.elg.studly.adapters.secondary.storage.ProjectEntity
import com.elg.studly.adapters.secondary.storage.ProjectGroupEntity
import com.elg.studly.adapters.secondary.storage.ProjectStepEntity
import com.elg.studly.adapters.secondary.storage.StudentDao
import com.elg.studly.adapters.secondary.storage.StudentEventEntity
import com.elg.studly.adapters.secondary.storage.StudentProfileEntity
import com.elg.studly.application.ports.NotificationScheduler
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.application.usecase.StudentSyncProgress
import com.elg.studly.application.usecase.SyncPhase
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.AppError
import com.elg.studly.domain.model.AppException
import com.elg.studly.domain.model.Course
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NotificationPreferences
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectGroup
import com.elg.studly.domain.model.ProjectStep
import com.elg.studly.domain.model.ReminderTarget
import com.elg.studly.domain.model.SyncFeature
import com.elg.studly.domain.model.UserSettings
import android.net.Uri
import androidx.core.content.FileProvider
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.spyk
import io.mockk.unmockkStatic
import io.mockk.verify
import okhttp3.Protocol
import okhttp3.Request
import retrofit2.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okhttp3.MediaType.Companion.toMediaType
import retrofit2.Response
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneOffset

class OfflineFirstStudentDataRepositoryTest {
    @Test
    fun cachedGradesRankUndatedScoresLastAndKeepExtendedYearsInChronologicalOrder() {
        val rows = listOf(
            gradeEntity("z"),
            gradeEntity("b").copy(dateIso = "2026-03-16"),
            gradeEntity("a").copy(dateIso = "2026-03-16"),
            gradeEntity("y")
        )
        assertEquals(listOf("b", "a", "z"), rows.cachedDashboardGrades().map { it.id })

        val extended = rows + gradeEntity("future").copy(dateIso = "+10000-01-01")
        assertEquals(listOf("future", "b", "a"), extended.cachedDashboardGrades().map { it.id })
    }

    @Test
    fun dashboardOnlyDecodesTheThreeLatestAssessmentsFromCache() = runTest {
        val latest = gradeEntity("quiz").copy(dateIso = "2026-03-16")
        val dao = RepositoryDao().apply {
            gradeState.value = listOf(
                latest.copy(id = "course", subject = ""),
                latest.copy(id = "average", subject = " ", average = latest.value),
                latest.copy(id = "missing", value = null),
                latest.copy(id = "a"),
                latest.copy(id = "b", value = 0.0),
                latest.copy(id = "c"),
                latest.copy(id = "d", courseName = "TOEIC", value = 850.0),
                latest.copy(id = "course-exam", dateIso = "2026-01-01"),
                latest.copy(id = "unused", dateIso = "2000-02-31"),
                gradeEntity("undated")
            )
        }
        val repository = repository(createTempDir(), RepositoryApi(), dao, RepositoryNotificationScheduler())

        val grades = repository.observeDashboard().first().latestGrades

        assertEquals(listOf("d", "c", "b"), grades.map { it.id })
        assertEquals(990.0, grades.first().scale)
        assertEquals(0.0, grades.last().value)
    }

    @Test
    fun dashboardAdvancesAtEventEndWithoutAnotherDatabaseWrite() = runTest {
        val dao = RepositoryDao().apply {
            agendaState.value = listOf(
                agendaEntity("current"),
                agendaEntity("later").copy(startsAtEpochMillis = 2L, endsAtEpochMillis = 10L)
            )
        }

        val ids = dao.observeDashboardEvent { testScheduler.currentTime }.take(3).map { it?.id }.toList()

        assertEquals(listOf("current", "later", null), ids)
        assertEquals(10L, testScheduler.currentTime)
    }

    @Test
    fun dashboardReplacesAnExpiredStepWithTheNextProjectDeadlineOffline() = runTest {
        val dao = RepositoryDao().apply {
            projectState.value = listOf(
                projectEntity("project").copy(deadlineEpochMillis = 30L),
                projectEntity("other").copy(deadlineEpochMillis = 20L)
            )
            projectStepState.value = listOf(ProjectStepEntity("project", "s", "Step", 10L, null))
        }

        val lists = dao.observeDueProjects { testScheduler.currentTime }.take(4).map { rows -> rows.map { it.id } }.toList()

        assertEquals(listOf(listOf("project", "other"), listOf("other", "project"), listOf("project"), emptyList()), lists)
        assertEquals(30L, testScheduler.currentTime)
    }

    @Test
    fun dashboardLoadsGroupsOnlyForThreeClosestNamedProjectsIncludingStepDeadlines() = runTest {
        val due = 4102444800000L
        val dao = RepositoryDao().apply {
            projectState.value = listOf(
                projectEntity("expired"),
                projectEntity("blank").copy(name = " ", deadlineEpochMillis = due),
                projectEntity("late").copy(deadlineEpochMillis = due + 5),
                projectEntity("step"),
                projectEntity("a").copy(deadlineEpochMillis = due + 1),
                projectEntity("b").copy(deadlineEpochMillis = due + 1)
            )
            projectStepState.value = listOf(ProjectStepEntity("step", "s", "Step", due, null))
            projectGroupState.value = listOf(ProjectGroupEntity("step", "g", "Group", "Student", true))
        }
        val repository = repository(createTempDir(), RepositoryApi(), dao, RepositoryNotificationScheduler())

        val projects = repository.observeDashboard().first().dueProjects

        assertEquals(listOf("step", "a", "b"), projects.map { it.id })
        assertEquals("s", projects.first().steps.single().id)
        assertEquals("g", projects.first().groups.single().id)
        assertEquals(0, dao.fullHistoryReads)
    }

    @Test
    fun collectingTheDashboardOpensOnlyTheCacheOffTheCallingThread() = runTest {
        val caller = Thread.currentThread()
        val dao = RepositoryDao()
        var openedOn: Thread? = null
        val repository = OfflineFirstStudentDataRepository(
            context = mockk(),
            apiProvider = { error("Reading the cache must not initialize the HTTP client") },
            daoProvider = {
                openedOn = Thread.currentThread()
                dao
            },
            settingsRepository = RepositorySettingsRepository(),
            notificationScheduler = RepositoryNotificationScheduler(),
            syncProgress = StudentSyncProgress()
        )

        val dashboard = repository.observeDashboard()
        repository.observeAgenda()
        repository.observeProjects()
        repository.observeGrades()
        assertEquals(null, openedOn)

        dashboard.first()
        assertTrue(openedOn != null && openedOn !== caller)
    }

    @Test
    fun dashboardReadsOnlyUpcomingEventAndLatestAbsenceFromCache() = runTest {
        val dao = RepositoryDao().apply {
            agendaState.value = listOf(agendaEntity("past"), agendaEntity("current").copy(endsAtEpochMillis = 4102444800000L))
            absenceState.value = listOf(absenceEntity("old"), absenceEntity("recent").copy(startsAtEpochMillis = 2L))
        }
        val repository = repository(createTempDir(), RepositoryApi(), dao, RepositoryNotificationScheduler())

        val summary = repository.observeDashboard().first()

        assertEquals("current", summary.nextEvent?.id)
        assertEquals("recent", summary.recentAbsences.single().id)
        assertEquals(0, dao.fullHistoryReads)
    }

    @Test
    fun firstSyncPreviewsProfileAndGradesBeforeSlowAbsencesWithoutSavingPartialResults() = runTest {
        val dao = RepositoryDao()
        val progress = StudentSyncProgress()
        val api = object : MyGesApiService by RepositoryApi() {
            override suspend fun absences(year: String): JsonElement {
                assertEquals(SyncPhase.Initial, progress.phase.value)
                assertEquals("student-1", progress.preview.value?.profile?.id)
                assertEquals("grade-1", progress.preview.value?.latestGrades?.single()?.id)
                assertEquals(null, dao.profileState.value)
                assertTrue(dao.gradeState.value.isEmpty())
                throw IOException("offline")
            }
        }
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler(), progress = progress)
        val features = setOf(SyncFeature.Grades, SyncFeature.Absences)

        val failure = runCatching { repository.syncAll(force = true, features = features) }.exceptionOrNull()

        assertEquals(AppError.Network, (failure as AppException).error)
        assertEquals(SyncPhase.Idle, progress.phase.value)
        assertEquals(null, progress.preview.value)
        assertEquals(null, dao.profileState.value)
    }

    @Test
    fun laterSyncNeverPreviewsUncommittedDataEvenWhenTheRequestedListIsEmpty() = runTest {
        val progress = StudentSyncProgress()
        val settings = RepositorySettingsRepository()
        settings.settings.value = settings.settings.value.copy(lastSyncAt = Instant.EPOCH)
        val api = object : MyGesApiService by RepositoryApi() {
            override suspend fun grades(year: String): JsonElement {
                assertEquals(SyncPhase.Updating, progress.phase.value)
                assertEquals(null, progress.preview.value)
                return jsonElement("""{"result":[]}""")
            }
        }
        val repository = repository(createTempDir(), api, RepositoryDao(), RepositoryNotificationScheduler(), settings, progress)

        repository.syncAll(force = true, features = setOf(SyncFeature.Grades))
        assertEquals(SyncPhase.Idle, progress.phase.value)
    }

    @Test
    fun duplicateCourseCanAnnounceFilesOnlyOnItsSecondOccurrence() = runTest {
        val source = RepositoryApi()
        val api = object : MyGesApiService by source {
            override suspend fun courses(year: String) = jsonElement(
                """{"result":[{"id":"a","name":"A"},{"id":"a","name":"A","has_documents":true}]}"""
            )
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        repository.syncAll(force = true, features = setOf(SyncFeature.Documents))

        assertEquals(listOf("a"), source.courseFileRequests)
        assertTrue(dao.documentState.value.any { it.id == "course:a:course-doc-1" })
    }

    @Test
    fun documentsSkipProjectDeadlinesAndFetchEachCourseOnlyOnce() = runTest {
        val requests = java.util.concurrent.ConcurrentLinkedQueue<String>()
        val api = object : MyGesApiService by RepositoryApi() {
            override suspend fun courses(year: String) = jsonElement(
                """{"result":[{"id":"a","name":"A","has_documents":true},{"id":"a","name":"A","has_documents":true}]}"""
            )

            override suspend fun nextProjectSteps(): JsonElement? {
                requests.add("deadlines")
                return null
            }

            override suspend fun courseFiles(rcId: String): JsonElement? {
                requests.add("files:$rcId")
                return null
            }

            override suspend fun syllabus(rcId: String): JsonElement? {
                requests.add("syllabus:$rcId")
                return null
            }
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        repository.syncAll(force = true, features = setOf(SyncFeature.Documents))

        assertEquals(listOf("files:a", "syllabus:a"), requests.sorted())
        assertTrue(dao.documentState.value.any { it.id == "project:project-1:file:project-doc-1" })
    }

    @Test
    fun cancellationOfClassLookupNeverRetriesOrPublishesPartialDirectory() = runTest {
        val cancellation = CancellationException("cancelled")
        val api = object : MyGesApiService by RepositoryApi() {
            override suspend fun classes(year: String) = jsonElement("""{"result":[{"puid":"class-1","name":"A"}]}""")
            override suspend fun classStudents(puid: String): JsonElement = throw cancellation
            override suspend fun classStudents(puid: String, year: String): JsonElement = error("Unexpected retry")
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        val failure = runCatching { repository.syncAll(force = true, features = setOf(SyncFeature.Directory)) }
            .exceptionOrNull()

        assertTrue(failure is CancellationException)
        assertEquals(null, dao.profileState.value)
    }

    @Test
    fun syncAllPersistsRemotePayloadAndPurgesExpiredDocumentCache() = runTest {
        val cacheDir = createTempDir()
        val documentCache = File(cacheDir, "documents").apply { mkdirs() }
        val expired = File(documentCache, "expired.pdf").apply {
            writeText("expired")
            setLastModified(Instant.now().minus(Duration.ofDays(31)).toEpochMilli())
        }
        val current = File(documentCache, "current.pdf").apply {
            writeText("current")
            setLastModified(Instant.now().minus(Duration.ofDays(2)).toEpochMilli())
        }
        val api = RepositoryApi()
        val dao = RepositoryDao()
        val repository = repository(cacheDir, api, dao, RepositoryNotificationScheduler())

        repository.syncAll()

        assertEquals("student-1", dao.profileState.value?.id)
        assertEquals(listOf("agenda-1"), dao.agendaState.value.map { it.id })
        assertEquals(listOf("grade-1"), dao.gradeState.value.map { it.id })
        assertEquals(listOf("absence-1"), dao.absenceState.value.map { it.id })
        assertEquals(listOf("course-1"), dao.courseState.value.map { it.id })
        assertEquals("Algorithms\n\nDetailed syllabus", dao.courseState.value.first().syllabus)
        assertEquals(listOf("project-1"), dao.projectState.value.map { it.id })
        assertEquals(setOf("step-1", "upcoming-step-1"), dao.projectStepState.value.map { it.id }.toSet())
        assertEquals(listOf("practical-1"), dao.practicalState.value.map { it.id })
        assertEquals(setOf("annual:2026:annual-doc-1", "course:course-1:course-doc-1", "project:project-1:file:project-doc-1", "syllabus-course-1"), dao.documentState.value.map { it.id }.toSet())
        assertEquals("me/course-1/files/course-doc-1", dao.documentState.value.first { it.id == "course:course-1:course-doc-1" }.downloadUrl)
        assertEquals(5, dao.newsState.value.size)
        assertTrue(dao.newsState.value.map { it.id }.containsAll(listOf("news-1", "banner-1", "partner-1", "speed-1")))
        assertEquals(listOf("course-1"), api.courseFileRequests)
        assertFalse(expired.exists())
        assertTrue(current.exists())
    }

    @Test
    fun syncAllNotifiesOnlyNewRemoteItemsWhenPreviousLocalIdsExist() = runTest {
        val dao = RepositoryDao().apply {
            agendaState.value = listOf(agendaEntity("old-agenda"))
            gradeState.value = listOf(gradeEntity("old-grade"))
            absenceState.value = listOf(absenceEntity("old-absence"))
            projectState.value = listOf(projectEntity("old-project"))
            documentState.value = listOf(documentEntity("old-document"))
        }
        val notifications = RepositoryNotificationScheduler()
        val today = LocalDate.now(ZoneOffset.UTC)
        val api = RepositoryApi().apply {
            academicYear = today.year.toString()
            gradeDate = today.toString()
            absenceDate = today.toString()
        }
        val repository = repository(createTempDir(), api, dao, notifications)

        repository.syncAll()

        assertEquals(listOf("agenda-1"), notifications.agendaChanges)
        assertEquals(listOf("grade-1"), notifications.grades)
        assertEquals(listOf("absence-1"), notifications.absences)
        assertEquals(listOf("project-1"), notifications.projects)
        assertEquals(setOf("annual:${today.year}:annual-doc-1", "course:course-1:course-doc-1", "project:project-1:file:project-doc-1", "syllabus-course-1"), notifications.documents.toSet())
    }

    @Test
    fun syncAllKeepsCachedDataWhenNetworkFailsBeforeRemoteSnapshot() = runTest {
        val dao = RepositoryDao().apply {
            profileState.value = StudentProfileEntity("cached-profile", "Cached Student", null, null, null, null, null)
            agendaState.value = listOf(agendaEntity("cached-agenda"))
            gradeState.value = listOf(gradeEntity("cached-grade"))
            documentState.value = listOf(documentEntity("cached-document"))
        }
        val api = RepositoryApi().apply {
            profileFailure = IOException("offline")
        }
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        val failure = runCatching { repository.syncAll() }.exceptionOrNull()

        assertEquals(AppError.Network, (failure as AppException).error)
        assertEquals("cached-profile", dao.profileState.value?.id)
        assertEquals(listOf("cached-agenda"), dao.agendaState.value.map { it.id })
        assertEquals(listOf("cached-grade"), dao.gradeState.value.map { it.id })
        assertEquals(listOf("cached-document"), dao.documentState.value.map { it.id })
    }

    @Test
    fun observesStoredEntitiesAndSyncsRequestedFeatureOnly() = runTest {
        val dao = RepositoryDao().apply {
            agendaState.value = listOf(agendaEntity("agenda"))
            gradeState.value = listOf(gradeEntity("grade"))
            absenceState.value = listOf(absenceEntity("absence"))
            courseState.value = listOf(CourseEntity("course", "Course", null, null, null, null, 0, null))
            projectState.value = listOf(projectEntity("project"))
            practicalState.value = listOf(PracticalEntity("practical", "Practical", null, null, null, null, null, null, null))
            documentState.value = listOf(documentEntity("document"))
        }
        val repository = repository(createTempDir(), RepositoryApi(), dao, RepositoryNotificationScheduler())

        assertEquals("agenda", repository.observeAgenda().first().single().id)
        assertEquals("grade", repository.observeGrades().first().single().id)
        assertEquals("absence", repository.observeAbsences().first().single().id)
        assertEquals("course", repository.observeCourses().first().single().id)
        assertEquals("project", repository.observeProjects().first().single().id)
        assertEquals("practical", repository.observePracticals().first().single().id)
        assertEquals("document", repository.observeDocuments().first().single().id)

        repository.syncAll(force = true, features = setOf(SyncFeature.Agenda))

        assertEquals(setOf("agenda", "agenda-1"), dao.agendaState.value.map { it.id }.toSet())
        assertEquals(listOf("grade"), dao.gradeState.value.map { it.id })
    }

    @Test
    fun observesDashboardAndEmptyFeatureCollections() = runTest {
        val repository = repository(createTempDir(), RepositoryApi(), RepositoryDao(), RepositoryNotificationScheduler())

        assertEquals(null, repository.observeDashboard().first().profile)
        assertTrue(repository.observeDirectory().first().isEmpty())
        assertTrue(repository.observeNews().first().isEmpty())
        assertTrue(repository.observeEvents().first().isEmpty())
    }

    @Test
    fun projectMessagesAndGroupCommandsUseApiResponses() = runTest {
        val api = RepositoryApi().apply {
            projectMessagesResponse = jsonElement(
                """{"result":[{"id":"message","uid":"student","message":"Hello","date":"2026-06-12"}]}"""
            )
        }
        val dao = RepositoryDao().apply {
            profileState.value = StudentProfileEntity("student", "Student", null, null, null, null, null)
            projectGroupState.value = listOf(
                ProjectGroupEntity("project", "group", "Group", "Student\nOther", false),
                ProjectGroupEntity("project", "other", "Other", "Student\nOther", true)
            )
        }
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        assertEquals("message", repository.projectMessages("group").single().id)
        repository.sendProjectMessage("group", "Hello")
        repository.joinGroup("course", "project", "group")
        assertEquals(true, dao.projectGroupState.value.first { it.id == "group" }.isMine)
        assertEquals(false, dao.projectGroupState.value.first { it.id == "other" }.isMine)
        repository.leaveGroup("course", "project", "group")

        assertEquals(listOf("{\"message\":\"Hello\"}"), api.sentMessages)
        assertEquals(false, dao.projectGroupState.value.first { it.id == "group" }.isMine)

        api.groupResponse = Response.error(500, "{\"message\":\"unavailable\"}".toResponseBody())
        val messageFailure = runCatching { repository.sendProjectMessage("group", "Hello again") }.exceptionOrNull() as AppException
        assertEquals(AppError.Remote(500, "unavailable"), messageFailure.error)

        api.groupResponse = Response.error(401, "denied".toResponseBody())
        val failure = runCatching { repository.joinGroup("course", "project", "group") }.exceptionOrNull() as AppException
        assertEquals(AppError.Unauthorized, failure.error)

        api.groupResponse = Response.error(500, "{\"message\":\"unavailable\"}".toResponseBody())
        val remoteFailure = runCatching { repository.leaveGroup("course", "project", "group") }.exceptionOrNull() as AppException
        assertEquals(AppError.Remote(500, "unavailable"), remoteFailure.error)
    }

    @Test
    fun agendaWindowsAndAcademicYearCandidatesUseExpectedBounds() {
        val day = java.time.LocalDate.of(2026, 6, 12)

        assertEquals(java.time.LocalDate.of(2023, 9, 1).atStartOfDay().toInstant(java.time.ZoneOffset.UTC).toEpochMilli(), AgendaWindow.firstSync(day).start)
        assertEquals(day.minusDays(1).atStartOfDay().toInstant(java.time.ZoneOffset.UTC).toEpochMilli(), AgendaWindow.subsequentSync(day).start)
        assertEquals(day.atStartOfDay().toInstant(java.time.ZoneOffset.UTC).toEpochMilli(), AgendaWindow.fromToday(day).start)
        assertEquals(listOf("2026", "2025", "2024", "2023", "2022", "2021", "2020", "2019", "2018", "2017", "2016", "2026-2027", "2020-2021"), academicYearCandidates(listOf("2020-2021"), "2026-2027", 2025))
    }

    @Test
    fun documentHelpersNormalizeNamesUrlsMimeTypesAndErrors() {
        val repository = repository(createTempDir(), RepositoryApi(), RepositoryDao(), RepositoryNotificationScheduler())

        with(repository) {
            assertEquals("me/annualDocuments/document", AcademicDocument("document", "Document", null, null, null, "doc", null, null).normalizedDownloadUrl())
            assertEquals("me/course/files/document", AcademicDocument("document", "Document", null, null, null, "doc", "https://ges-dl.example/file?courseId=course", null).normalizedDownloadUrl())
            assertEquals("remote", AcademicDocument("document", "Document", null, null, null, "doc", "remote", null).normalizedDownloadUrl())
            assertEquals("unsafe_name_.pdf", "unsafe name?.pdf".sanitizedFileName())
            assertEquals("document", "".sanitizedFileName())
            assertEquals("document.pdf", "document".withExtension("application/pdf".toMediaType()))
            assertEquals("reportpdf.pdf", "reportpdf".withExtension("application/pdf".toMediaType()))
            assertEquals("document.pdf.txt", "document.pdf".withExtension("text/plain".toMediaType()))
            assertEquals("zip", "application/zip".toMediaType().toFileExtension())
            assertEquals(null, "application/octet-stream".toMediaType().toFileExtension())
            assertEquals("report name.pdf", "attachment; filename*=UTF-8''report%20name.pdf".contentDispositionFileName())
            assertEquals("report.pdf", "attachment; filename=\"report.pdf\"".contentDispositionFileName())
            assertEquals(null, "attachment".contentDispositionFileName())
            assertEquals(AppError.Network, IOException().toRepositoryException().error)
            assertEquals(AppError.Unexpected("broken"), IllegalStateException("broken").toRepositoryException().error)
            val cancellation = CancellationException("cancelled")
            assertSame(cancellation, runCatching { cancellation.toRepositoryException() }.exceptionOrNull())
        }
    }

    @Test
    fun projectAndSyllabusHelpersMergeRemoteData() {
        val base = Project("project", "", null, null, null, null, listOf(ProjectStep("one", "One", null, null)), 1)
        val upcoming = Project("project", "Project", "Course", "Group", "open", Instant.now(), listOf(ProjectStep("two", "Two", null, null)), 2, "2026", "course", listOf(ProjectGroup("group", "Group", listOf("Student"), true)))
        val added = upcoming.copy(id = "added")

        val merged = listOf(base).withNextProjectSteps(listOf(upcoming, added))
        assertEquals(setOf("one", "two"), merged.first { it.id == "project" }.steps.map { it.id }.toSet())
        assertEquals(setOf("project", "added"), merged.map { it.id }.toSet())
        assertEquals(2, listOf(base, upcoming).mergeProjects().single().fileCount)
        assertEquals(true, mergeGroups(emptyList(), upcoming.groups).single().isMine)
        assertEquals("syllabus-course", syllabusDocuments(listOf(Course("course", "Course", null, "2026", null, "Text", 0))).single().id)
    }

    @Test
    fun dueFeaturesSkipFreshFeaturesUnlessForced() = runTest {
        val api = RepositoryApi()
        val dao = RepositoryDao()
        val settings = RepositorySettingsRepository().apply { lastFetched = Instant.now() }
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler(), settings)

        repository.syncAll()
        assertEquals(null, dao.profileState.value)

        repository.syncAll(force = true)
        assertEquals("student-1", dao.profileState.value?.id)
    }

    @Test
    fun automaticSyncKeepsSnapshotsFromPreviousAcademicYears() = runTest {
        val currentYear = Year.now().value.toString()
        val previousYear = (currentYear.toInt() - 2).toString()
        val years = setOf(currentYear, previousYear)
        val api = object : MyGesApiService by RepositoryApi() {
            override suspend fun profile() = jsonElement("""{"result":{"id":"student-1","academicYear":"$currentYear"}}""")
            override suspend fun years() = jsonElement("""{"result":["$currentYear","$previousYear"]}""")
            override suspend fun trimesterYears() = jsonElement("""{"result":[]}""")
            override suspend fun nextProjectSteps() = jsonElement("""{"result":[]}""")
            override suspend fun courses(year: String) = jsonElement(
                """{"result":[{"id":"course-$year","name":"Course $year","year":"$year"}]}"""
            )
            override suspend fun projects(year: String) = jsonElement(
                """{"result":[{"id":"project-$year","name":"Project $year","steps":[{"id":"step-$year","title":"Submit"}]}]}"""
            )
            override suspend fun practicals(year: String) = jsonElement(
                """{"result":[{"id":"practical-$year","name":"Lab $year"}]}"""
            )
            override suspend fun annualDocuments(year: String) = jsonElement(
                """{"result":[{"id":"document-$year","title":"Certificate $year","year":"$year"}]}"""
            )
        }
        val dao = spyk(RepositoryDao())
        val settings = RepositorySettingsRepository()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler(), settings)
        val features = setOf(SyncFeature.Projects, SyncFeature.Documents)

        repository.syncAll(force = true, features = features)
        settings.settings.value = settings.settings.value.copy(lastSyncAt = Instant.now())
        repository.syncAll(features = features)

        coVerify(exactly = 2) {
            dao.syncCourses(match { courses -> courses.map { it.id }.toSet() == years.map { "course-$it" }.toSet() })
            dao.syncProjectsAndPracticals(
                match { projects -> projects.map { it.id }.toSet() == years.map { "project-$it" }.toSet() },
                any(),
                match { steps -> steps.map { it.id }.toSet() == years.map { "step-$it" }.toSet() },
                match { practicals -> practicals.map { it.id }.toSet() == years.map { "practical-$it" }.toSet() }
            )
            dao.syncDocuments(match { documents ->
                documents.map { it.id }.containsAll(years.map { "annual:$it:document-$it" })
            })
        }
    }

    @Test
    fun futureLastFetchedTimestampMakesFeaturesDue() = runTest {
        val dao = RepositoryDao()
        val settings = RepositorySettingsRepository().apply {
            lastFetched = Instant.now().plus(Duration.ofDays(1))
        }
        val repository = repository(createTempDir(), RepositoryApi(), dao, RepositoryNotificationScheduler(), settings)

        repository.syncAll()

        assertEquals("student-1", dao.profileState.value?.id)
    }

    @Test
    fun authoritativeEndpointFailuresKeepCachedFeatureSnapshots() = runTest {
        suspend fun verifyFailure(
            feature: SyncFeature,
            seed: RepositoryDao.() -> Unit,
            fail: RepositoryApi.() -> Unit,
            cachedIds: (RepositoryDao) -> List<String>
        ) {
            val dao = RepositoryDao().apply(seed)
            val api = RepositoryApi().apply(fail)
            val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

            val failure = runCatching {
                repository.syncAll(force = true, features = setOf(feature))
            }.exceptionOrNull() as AppException

            assertEquals(AppError.Network, failure.error)
            assertEquals(listOf("cached"), cachedIds(dao))
        }

        verifyFailure(
            SyncFeature.Grades,
            { gradeState.value = listOf(gradeEntity("cached")) },
            { gradesFailure = IOException("offline") },
            { it.gradeState.value.map(GradeEntity::id) }
        )
        verifyFailure(
            SyncFeature.Absences,
            { absenceState.value = listOf(absenceEntity("cached")) },
            { absencesFailure = IOException("offline") },
            { it.absenceState.value.map(AbsenceEntity::id) }
        )
        verifyFailure(
            SyncFeature.Events,
            { eventState.value = listOf(eventEntity("cached")) },
            { eventsFailure = IOException("offline") },
            { it.eventState.value.map(StudentEventEntity::id) }
        )
        verifyFailure(
            SyncFeature.Directory,
            { directoryState.value = listOf(directoryEntity("cached")) },
            { teachersFailure = IOException("offline") },
            { it.directoryState.value.map(DirectoryPersonEntity::id) }
        )
        verifyFailure(
            SyncFeature.Documents,
            { documentState.value = listOf(documentEntity("cached")) },
            { coursesFailure = IOException("offline") },
            { it.documentState.value.map(AcademicDocumentEntity::id) }
        )
    }

    @Test
    fun concurrentSyncsAreSerialized() = runTest {
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val api = RepositoryApi().apply {
            agendaStarted = started
            agendaRelease = release
        }
        val repository = repository(createTempDir(), api, RepositoryDao(), RepositoryNotificationScheduler())

        val first = async { repository.syncAll(force = true, features = setOf(SyncFeature.Agenda)) }
        started.await()
        val second = async { repository.syncAll(force = true, features = setOf(SyncFeature.Agenda)) }
        yield()

        assertEquals(1, api.agendaCalls)
        release.complete(Unit)
        first.await()
        second.await()
        assertEquals(2, api.agendaCalls)
    }

    @Test
    fun documentIdsAreNamespacedByRemoteSource() = runTest {
        val api = RepositoryApi().apply {
            annualDocumentRemoteId = "7"
            courseDocumentRemoteId = "7"
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        repository.syncAll(force = true, features = setOf(SyncFeature.Documents))

        val annual = dao.documentState.value.first { it.id == "annual:2026:7" }
        val course = dao.documentState.value.first { it.id == "course:course-1:7" }
        assertEquals("me/annualDocuments/7", annual.downloadUrl)
        assertEquals("me/course-1/files/7", course.downloadUrl)
    }

    @Test
    fun directoryAggregatesTeachersStudentsAndRecoversClassStudents() = runTest {
        val api = RepositoryApi().apply {
            teachersJson = """{"result":[{"teacher_id":"t1","firstname":"Ada","name":"Lovelace"}]}"""
            studentsJson = """{"result":[{"student_id":"s1","firstname":"Alan","name":"Turing"}]}"""
            classesJson = """{"result":[{"puid":"class-1"}]}"""
            classStudentsJson = """{"result":[{"student_id":"s2","firstname":"Grace","name":"Hopper"}]}"""
            classStudentsSingleFailure = IOException("legacy endpoint")
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        repository.syncAll(force = true, features = setOf(SyncFeature.Directory))

        val ids = dao.directoryState.value.map { it.id }
        assertTrue(ids.any { it.endsWith("t1") })
        assertTrue(ids.any { it.endsWith("s1") })
        assertTrue(ids.any { it.endsWith("s2") })
    }

    @Test
    fun directoryKeepsClassAndRecoversPhotoFromTheFullStudentRecord() = runTest {
        val api = RepositoryApi().apply {
            classesJson = """{"result":[{"puid":"class-1","name":"3AL1"}]}"""
            classStudentsJson = """{"result":[{"student_id":"s2","firstname":"Grace","name":"Hopper"}]}"""
            studentsJson = """{"result":[{"student_id":"s2","firstname":"Grace","name":"Hopper","photo":{"href":"https://example.org/grace.jpg"}}]}"""
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())
        repository.syncAll(force = true, features = setOf(SyncFeature.Directory))
        val person = dao.directoryState.value.single { it.id.endsWith(":s2") }
        assertEquals("3AL1", person.groupName)
        assertEquals("https://example.org/grace.jpg", person.avatarUrl)
    }

    @Test
    fun directoryPopulatesGroupNameFromClassNameWhenMissing() = runTest {
        val api = RepositoryApi().apply {
            classesJson = """{"result":[{"puid":"class-1","name":"3AL1"}]}"""
            classStudentsJson = """{"result":[{"student_id":"s2","firstname":"Grace","name":"Hopper"}]}"""
        }
        val dao = RepositoryDao()
        val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

        repository.syncAll(force = true, features = setOf(SyncFeature.Directory))

        val person = dao.directoryState.value.first { it.id.endsWith("s2") }
        assertEquals("3AL1", person.groupName)
    }

    @Test
    fun toRepositoryExceptionParsesHttpErrorBodies() {
        val repository = repository(createTempDir(), RepositoryApi(), RepositoryDao(), RepositoryNotificationScheduler())
        fun httpError(code: Int, body: String) =
            HttpException(Response.error<ResponseBody>(code, body.toResponseBody("application/json".toMediaType())))

        with(repository) {
            assertEquals(AppError.Unauthorized, httpError(403, "{}").toRepositoryException().error)
            assertEquals(AppError.Remote(400, "boom"), httpError(400, """{"error":"boom"}""").toRepositoryException().error)
            assertEquals(AppError.Remote(400, "bad field"), httpError(400, """{"detail":"bad field"}""").toRepositoryException().error)
            assertEquals(AppError.Remote(422, """{"foo":"bar"}"""), httpError(422, """{"foo":"bar"}""").toRepositoryException().error)
            assertEquals(AppError.Remote(500, "nope"), httpError(500, "<html>nope</html>").toRepositoryException().error)
            assertEquals(
                AppError.Remote(502, "Site en maintenance"),
                httpError(
                    502,
                    "<!DOCTYPE html><html><head><title>Site en maintenance</title></head><body><h1>Le site est en maintenance</h1></body></html>"
                ).toRepositoryException().error
            )
            // HTML body with nothing extractable falls back to the HTTP status message
            assertEquals(
                AppError.Remote(502, "Response.error()"),
                httpError(502, "<html><head></head><body></body></html>").toRepositoryException().error
            )
        }
    }

    @Test
    fun toFileExtensionMapsAllSupportedMediaTypes() {
        val repository = repository(createTempDir(), RepositoryApi(), RepositoryDao(), RepositoryNotificationScheduler())
        val expected = mapOf(
            "application/pdf" to "pdf", "application/zip" to "zip", "text/plain" to "txt",
            "text/markdown" to "md", "text/csv" to "csv", "text/html" to "html",
            "image/png" to "png", "image/jpeg" to "jpg", "image/gif" to "gif",
            "application/msword" to "doc",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document" to "docx",
            "application/vnd.ms-excel" to "xls",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet" to "xlsx",
            "application/vnd.ms-powerpoint" to "ppt",
            "application/vnd.openxmlformats-officedocument.presentationml.presentation" to "pptx"
        )
        with(repository) {
            expected.forEach { (mime, ext) ->
                assertEquals(ext, mime.toMediaType().toFileExtension())
            }
        }
    }

    @Test
    fun downloadDocumentHandlesInlineRemoteAndUnavailablePaths() = runTest {
        mockkStatic(FileProvider::class)
        every { FileProvider.getUriForFile(any(), any(), any()) } returns mockk<Uri>()
        try {
            val api = RepositoryApi()
            val dao = RepositoryDao()
            val repository = repository(createTempDir(), api, dao, RepositoryNotificationScheduler())

            val inlineDoc = AcademicDocument("inline", "Notes", null, null, "text/plain", "notes.txt", null, null, null, null, "Hello body")
            val progress = mutableListOf<Float?>()
            repository.downloadDocument(inlineDoc) { progress += it }
            assertEquals(listOf(0f, 1f), progress)

            val remoteDoc = AcademicDocument("remote", "Doc", null, null, null, "doc", "remote", null)
            val remoteBody = spyk("data".toResponseBody("application/pdf".toMediaType()))
            api.downloadResponse = Response.success(
                remoteBody,
                rawResponse("https://example.com/file.pdf")
            )
            repository.downloadDocument(remoteDoc) {}
            verify { remoteBody.close() }

            val updates = mutableListOf<Float?>()
            api.downloadResponse = Response.success(
                ByteArray(2 * 1024 * 1024).toResponseBody("application/pdf".toMediaType()),
                rawResponse("https://example.com/large.pdf")
            )
            repository.downloadDocument(remoteDoc) { updates += it }
            assertEquals(0f, updates.first())
            assertEquals(1f, updates.last())
            assertTrue(updates.size in 3..101)
            assertTrue(updates.filterNotNull().zipWithNext().all { (left, right) -> left < right })

            val redirectBody = spyk("x".toResponseBody("application/pdf".toMediaType()))
            api.downloadResponse = Response.success(
                redirectBody,
                rawResponse("https://cas.example.com/login")
            )
            assertEquals(
                AppError.DocumentUnavailable,
                (runCatching { repository.downloadDocument(remoteDoc) {} }.exceptionOrNull() as AppException).error
            )
            verify { redirectBody.close() }

            api.downloadResponse = Response.success(
                "<html></html>".toResponseBody("text/html".toMediaType()),
                rawResponse("https://example.com/file")
            )
            assertEquals(
                AppError.DocumentUnavailable,
                (runCatching { repository.downloadDocument(remoteDoc) {} }.exceptionOrNull() as AppException).error
            )

            api.downloadResponse = Response.success(null, rawResponse("https://example.com/file"))
            assertEquals(
                AppError.EmptyResponse,
                (runCatching { repository.downloadDocument(remoteDoc) {} }.exceptionOrNull() as AppException).error
            )

            api.downloadResponse = Response.error(404, "missing".toResponseBody("text/plain".toMediaType()))
            assertEquals(
                AppError.Remote(404, "missing"),
                (runCatching { repository.downloadDocument(remoteDoc) {} }.exceptionOrNull() as AppException).error
            )
        } finally {
            unmockkStatic(FileProvider::class)
        }
    }

    @Test
    fun downloadDocumentIsolatesHomonymousFilesByDocumentId() = runTest {
        mockkStatic(FileProvider::class)
        every { FileProvider.getUriForFile(any(), any(), any()) } returns mockk<Uri>()
        val cacheDir = createTempDir()
        try {
            val api = RepositoryApi()
            val repository = repository(cacheDir, api, RepositoryDao(), RepositoryNotificationScheduler())
            val first = AcademicDocument("first", "First", null, null, "application/pdf", "shared.pdf", "first", null)
            val second = AcademicDocument("second", "Second", null, null, "application/pdf", "shared.pdf", "second", null)

            api.downloadResponse = Response.success(
                "first".toResponseBody("application/pdf".toMediaType()),
                rawResponse("https://example.com/first")
            )
            repository.downloadDocument(first) {}
            api.downloadResponse = Response.success(
                "second".toResponseBody("application/pdf".toMediaType()),
                rawResponse("https://example.com/second")
            )
            repository.downloadDocument(second) {}

            val cachedFiles = File(cacheDir, "documents").walkTopDown()
                .filter { it.isFile && it.name == "shared.pdf" }
                .toList()
            assertEquals(2, cachedFiles.size)
            assertEquals(setOf("first", "second"), cachedFiles.map { it.readText() }.toSet())
            assertTrue(File(cacheDir, "documents").walkTopDown().none { it.name.endsWith(".tmp") })
        } finally {
            unmockkStatic(FileProvider::class)
        }
    }

    private fun rawResponse(url: String, headers: Map<String, String> = emptyMap()): okhttp3.Response =
        okhttp3.Response.Builder()
            .request(Request.Builder().url(url).build())
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .apply { headers.forEach { (key, value) -> header(key, value) } }
            .build()

    private fun repository(
        cacheDir: File,
        api: MyGesApiService,
        dao: RepositoryDao,
        notificationScheduler: RepositoryNotificationScheduler,
        settings: RepositorySettingsRepository = RepositorySettingsRepository(),
        progress: StudentSyncProgress = StudentSyncProgress()
    ): OfflineFirstStudentDataRepository {
        val context = mockk<Context> {
            every { this@mockk.cacheDir } returns cacheDir
            every { packageName } returns "com.elg.studly"
        }
        return OfflineFirstStudentDataRepository(
            context = context,
            apiProvider = { api },
            daoProvider = { dao },
            settingsRepository = settings,
            notificationScheduler = notificationScheduler,
            syncProgress = progress
        )
    }
}

private class RepositoryApi : MyGesApiService {
    var academicYear = "2026"
    var gradeDate = "2026-06-10"
    var absenceDate = "2026-06-11"
    val courseFileRequests = mutableListOf<String>()
    var profileFailure: Throwable? = null
    var coursesFailure: Throwable? = null
    var gradesFailure: Throwable? = null
    var absencesFailure: Throwable? = null
    var teachersFailure: Throwable? = null
    var eventsFailure: Throwable? = null
    var annualDocumentRemoteId = "annual-doc-1"
    var courseDocumentRemoteId = "course-doc-1"
    var agendaStarted: CompletableDeferred<Unit>? = null
    var agendaRelease: CompletableDeferred<Unit>? = null
    var agendaCalls = 0
    var groupResponse: Response<ResponseBody> = Response.success(null)
    var projectMessagesResponse: JsonElement = jsonElement("""{"result":[]}""")
    val sentMessages = mutableListOf<String>()
    var teachersJson = """{"result":[]}"""
    var studentsJson = """{"result":[]}"""
    var classesJson = """{"result":[]}"""
    var classStudentsJson = """{"result":[]}"""
    var classStudentsSingleFailure: Throwable? = null
    var downloadResponse: Response<ResponseBody>? = null

    override suspend fun profile(): JsonElement {
        profileFailure?.let { throw it }
        return jsonElement(
            """{"result":{"id":"student-1","displayName":"Student One","email":"student@example.com","academicYear":"$academicYear"}}"""
        )
    }

    override suspend fun minimumVersion(): JsonElement = jsonElement(
        """{"result":{"type":"skolae_app_version","label":"Minimum app version","value":"3.5.0"}}"""
    )

    override suspend fun years(): JsonElement = jsonElement("""{"result":["$academicYear"]}""")

    override suspend fun trimesterYears(): JsonElement = jsonElement(
        """{"result":[{"tri_describe":"Semestre 1","tri_id":21,"tri_name":"S1","year":$academicYear}]}"""
    )

    override suspend fun agenda(start: Long?, end: Long?): JsonElement {
        agendaCalls += 1
        agendaStarted?.complete(Unit)
        agendaRelease?.await()
        return jsonElement(
            """{"result":[{"id":"agenda-1","title":"Math","start_date":"2026-06-12T08:00:00Z","end_date":"2026-06-12T10:00:00Z","room":"A101","teacher":"Teacher","type":"Course","rc_id":"course-1"}]}"""
        )
    }

    override suspend fun courses(year: String): JsonElement {
        coursesFailure?.let { throw it }
        return jsonElement(
            """{"result":[{"id":"course-1","name":"Algorithms","teacher":"Teacher","year":"$academicYear","has_documents":true}]}"""
        )
    }

    override suspend fun classes(year: String): JsonElement = jsonElement(classesJson)

    override suspend fun students(year: String): JsonElement = jsonElement(studentsJson)

    override suspend fun teachers(year: String): JsonElement {
        teachersFailure?.let { throw it }
        return jsonElement(teachersJson)
    }

    override suspend fun classStudents(puid: String, year: String): JsonElement = jsonElement(classStudentsJson)

    override suspend fun classStudents(puid: String): JsonElement {
        classStudentsSingleFailure?.let { throw it }
        return jsonElement(classStudentsJson)
    }

    override suspend fun courseFiles(rcId: String): JsonElement {
        courseFileRequests += rcId
        return jsonElement(
            """{"result":[{"oc_id":"$courseDocumentRemoteId","title":"Course file","fileName":"course.pdf","extension":"pdf","links":[{"rel":"url","href":"https://example.com/doc.pdf"}]}]}"""
        )
    }

    override suspend fun syllabus(rcId: String): JsonElement = jsonElement(
        """{"result":{"syllabus_name":"Algorithms","detail_plan":"Detailed syllabus"}}"""
    )

    override suspend fun grades(year: String): JsonElement {
        gradesFailure?.let { throw it }
        return jsonElement(
            """{"result":[{"id":"grade-1","courseName":"Algorithms","subject":"Exam","value":15.5,"scale":20,"date":"$gradeDate"}]}"""
        )
    }

    override suspend fun absences(year: String): JsonElement {
        absencesFailure?.let { throw it }
        return jsonElement(
            """{"result":[{"id":"absence-1","courseName":"Algorithms","start":"${absenceDate}T08:00:00Z","end":"${absenceDate}T10:00:00Z","justified":false,"status":"pending"}]}"""
        )
    }

    override suspend fun annualDocuments(year: String): JsonElement = jsonElement(
        """{"result":[{"id":"$annualDocumentRemoteId","title":"Certificate","fileName":"certificate.pdf","extension":"pdf","year":"$academicYear","updatedAt":"2026-06-01T12:00:00Z"}]}"""
    )

    override suspend fun projects(year: String): JsonElement = jsonElement(
        """{"result":[{"id":"project-1","name":"Project","courseName":"Algorithms","deadline":"2026-06-30T23:59:00Z","steps":[{"id":"step-1","title":"Submit","deadline":"2026-06-30T23:59:00Z"}],"project_files":[{"pf_id":"project-doc-1","pf_title":"Project brief","pf_file":"brief.pdf","extension":"pdf"}]}]}"""
    )

    override suspend fun nextProjectSteps(): JsonElement = jsonElement(
        """{"result":[{"pro_id":"project-1","pro_name":"Project","course_name":"Algorithms","psp_id":"upcoming-step-1","psp_desc":"Oral","psp_limit_date":"2026-06-25T12:00:00Z"}]}"""
    )

    override suspend fun courseProjects(rcId: String): JsonElement = jsonElement("""{"result":[]}""")

    override suspend fun practicals(year: String): JsonElement = jsonElement(
        """{"result":[{"id":"practical-1","name":"Lab","courseName":"Algorithms","start":"2026-06-13T08:00:00Z","end":"2026-06-13T10:00:00Z","room":"B201"}]}"""
    )

    override suspend fun coursePracticals(rcId: String): JsonElement = jsonElement("""{"result":[]}""")

    override suspend fun news(): JsonElement = jsonElement(
        """{"result":[{"id":"news-1","title":"News","body":"Body","publishedAt":"2026-06-01T08:00:00Z"}]}"""
    )

    override suspend fun newsBanners(): JsonElement = jsonElement(
        """{"result":[{"id":"banner-1","title":"Banner","body":"Important","publishedAt":"2026-06-02T08:00:00Z"}]}"""
    )

    override suspend fun partners(): JsonElement = jsonElement(
        """{"result":[{"partner_id":"partner-1","name":"Partner","content":"Student offer"}]}"""
    )

    override suspend fun speedMeetingAppointments(): JsonElement = jsonElement(
        """{"result":[{"ss_id":"speed-1","title":"Speed meeting","corporate_name":"Company","location":"ONLINE","appointment_start":"2026-06-03T08:00:00Z"}]}"""
    )

    override suspend fun events(): JsonElement {
        eventsFailure?.let { throw it }
        return jsonElement("""{"result":[]}""")
    }

    override suspend fun download(url: String): Response<ResponseBody> {
        return downloadResponse ?: error("unused")
    }

    override suspend fun joinGroup(rcId: String, projectId: String, groupId: String): Response<ResponseBody> {
        return groupResponse
    }

    override suspend fun leaveGroup(rcId: String, projectId: String, groupId: String): Response<ResponseBody> {
        return groupResponse
    }

    override suspend fun subscribeEvent(eventId: String): Response<ResponseBody> = groupResponse

    override suspend fun unsubscribeEvent(eventId: String): Response<ResponseBody> = groupResponse

    override suspend fun projectGroupMessages(projectGroupId: String): JsonElement = projectMessagesResponse

    override suspend fun sendProjectGroupMessage(
        projectGroupId: String,
        message: JsonElement
    ): Response<ResponseBody> {
        sentMessages += message.toString()
        return groupResponse
    }
}

private class RepositoryDao : StudentDao() {
    val profileState = MutableStateFlow<StudentProfileEntity?>(null)
    val agendaState = MutableStateFlow(emptyList<AgendaEventEntity>())
    val gradeState = MutableStateFlow(emptyList<GradeEntity>())
    val absenceState = MutableStateFlow(emptyList<AbsenceEntity>())
    val courseState = MutableStateFlow(emptyList<CourseEntity>())
    val projectState = MutableStateFlow(emptyList<ProjectEntity>())
    val projectGroupState = MutableStateFlow(emptyList<ProjectGroupEntity>())
    val projectStepState = MutableStateFlow(emptyList<ProjectStepEntity>())
    val practicalState = MutableStateFlow(emptyList<PracticalEntity>())
    val documentState = MutableStateFlow(emptyList<AcademicDocumentEntity>())
    val directoryState = MutableStateFlow(emptyList<DirectoryPersonEntity>())
    val newsState = MutableStateFlow(emptyList<NewsEntity>())
    val eventState = MutableStateFlow(emptyList<StudentEventEntity>())

    override fun observeProfile(): Flow<StudentProfileEntity?> = profileState
    var fullHistoryReads = 0
    override fun observeAgenda(): Flow<List<AgendaEventEntity>> = agendaState.also { fullHistoryReads++ }
    override fun observeNextEvent(now: Long) = agendaState.map { events ->
        events.filter { it.endsAtEpochMillis > now }.minByOrNull { it.startsAtEpochMillis }
    }
    override fun observeLatestAbsence() = absenceState.map { rows -> rows.maxByOrNull { it.startsAtEpochMillis } }
    override fun observeGrades(): Flow<List<GradeEntity>> = gradeState
    override fun observeAbsences(): Flow<List<AbsenceEntity>> = absenceState.also { fullHistoryReads++ }
    override fun observeCourses(): Flow<List<CourseEntity>> = courseState
    override fun observeProjects(): Flow<List<ProjectEntity>> = projectState
    override fun observeProjectGroups(): Flow<List<ProjectGroupEntity>> = projectGroupState.also { fullHistoryReads++ }
    override fun observeGroupsForProjects(ids: List<String>) =
        projectGroupState.map { groups -> groups.filter { it.projectId in ids } }
    override fun observeProjectSteps(): Flow<List<ProjectStepEntity>> = projectStepState
    override fun observePracticals(): Flow<List<PracticalEntity>> = practicalState
    override fun observeDocuments(): Flow<List<AcademicDocumentEntity>> = documentState
    override fun observeDirectory(): Flow<List<DirectoryPersonEntity>> = directoryState
    override fun observeNews(): Flow<List<NewsEntity>> = newsState
    override fun observeEvents(): Flow<List<StudentEventEntity>> = eventState
    override suspend fun agendaIds(): List<String> = agendaState.value.map { it.id }
    override suspend fun gradeIds(): List<String> = gradeState.value.map { it.id }
    override suspend fun absenceIds(): List<String> = absenceState.value.map { it.id }
    override suspend fun projectIds(): List<String> = projectState.value.map { it.id }
    override suspend fun documentIds(): List<String> = documentState.value.map { it.id }
    override suspend fun profile(): StudentProfileEntity? = profileState.value
    override suspend fun agenda(): List<AgendaEventEntity> = agendaState.value
    override suspend fun agendaWindow(start: Long, end: Long) =
        agendaState.value.filter { it.endsAtEpochMillis >= start && it.startsAtEpochMillis <= end }
    override suspend fun grades(): List<GradeEntity> = gradeState.value
    override suspend fun absences(): List<AbsenceEntity> = absenceState.value
    override suspend fun courses(): List<CourseEntity> = courseState.value
    override suspend fun projects(): List<ProjectEntity> = projectState.value
    override suspend fun projectGroups(): List<ProjectGroupEntity> = projectGroupState.value
    override suspend fun projectSteps(): List<ProjectStepEntity> = projectStepState.value
    override suspend fun practicals(): List<PracticalEntity> = practicalState.value
    override suspend fun documents(): List<AcademicDocumentEntity> = documentState.value
    override suspend fun documentInlineContent(id: String): String? =
        documentState.value.firstOrNull { it.id == id }?.inlineContent
    override suspend fun directoryPeople(): List<DirectoryPersonEntity> = directoryState.value
    override suspend fun news(): List<NewsEntity> = newsState.value
    override suspend fun events(): List<StudentEventEntity> = eventState.value
    override suspend fun updateEventSubscribed(eventId: String, subscribed: Boolean) {
        eventState.value = eventState.value.map {
            if (it.id == eventId) it.copy(subscribed = subscribed) else it
        }
    }
    override suspend fun upsertProfile(profile: StudentProfileEntity) {
        profileState.value = profile
    }
    override suspend fun upsertAgenda(events: List<AgendaEventEntity>) {
        val incomingIds = events.map { it.id }.toSet()
        agendaState.value = agendaState.value.filter { it.id !in incomingIds } + events
    }
    override suspend fun upsertGrades(grades: List<GradeEntity>) {
        gradeState.value = grades
    }
    override suspend fun upsertAbsences(absences: List<AbsenceEntity>) {
        absenceState.value = absences
    }
    override suspend fun upsertCourses(courses: List<CourseEntity>) {
        courseState.value = courses
    }
    override suspend fun upsertProjects(projects: List<ProjectEntity>) {
        projectState.value = projects
    }
    override suspend fun upsertProjectGroups(groups: List<ProjectGroupEntity>) {
        projectGroupState.value = groups
    }
    override suspend fun deleteGroupsForProject(projectId: String) {
        projectGroupState.value = projectGroupState.value.filterNot { it.projectId == projectId }
    }
    override suspend fun upsertProjectSteps(steps: List<ProjectStepEntity>) {
        projectStepState.value = steps
    }
    override suspend fun upsertPracticals(practicals: List<PracticalEntity>) {
        practicalState.value = practicals
    }
    override suspend fun upsertDocuments(documents: List<AcademicDocumentEntity>) {
        documentState.value = documents
    }
    override suspend fun upsertDirectoryPeople(people: List<DirectoryPersonEntity>) {
        directoryState.value = people
    }
    override suspend fun upsertNews(news: List<NewsEntity>) {
        newsState.value = news
    }
    override suspend fun upsertEvents(events: List<StudentEventEntity>) {
        eventState.value = events
    }
    override suspend fun deleteAgenda(events: List<AgendaEventEntity>) = Unit
    override suspend fun deleteGrades(grades: List<GradeEntity>) = Unit
    override suspend fun deleteAbsences(absences: List<AbsenceEntity>) = Unit
    override suspend fun deleteCourses(courses: List<CourseEntity>) = Unit
    override suspend fun deleteProjects(projects: List<ProjectEntity>) = Unit
    override suspend fun deleteProjectGroups(groups: List<ProjectGroupEntity>) = Unit
    override suspend fun deleteProjectSteps(steps: List<ProjectStepEntity>) = Unit
    override suspend fun deletePracticals(practicals: List<PracticalEntity>) = Unit
    override suspend fun deleteDocuments(documents: List<AcademicDocumentEntity>) = Unit
    override suspend fun deleteDirectoryPeople(people: List<DirectoryPersonEntity>) = Unit
    override suspend fun deleteNews(news: List<NewsEntity>) = Unit
    override suspend fun deleteEvents(events: List<StudentEventEntity>) = Unit
    override suspend fun clearProfile() {
        profileState.value = null
    }
    override suspend fun clearAgenda() {
        agendaState.value = emptyList()
    }
    override suspend fun clearGrades() {
        gradeState.value = emptyList()
    }
    override suspend fun clearAbsences() {
        absenceState.value = emptyList()
    }
    override suspend fun clearCourses() {
        courseState.value = emptyList()
    }
    override suspend fun clearProjects() {
        projectState.value = emptyList()
    }
    override suspend fun clearProjectGroups() {
        projectGroupState.value = emptyList()
    }
    override suspend fun clearProjectSteps() {
        projectStepState.value = emptyList()
    }
    override suspend fun clearPracticals() {
        practicalState.value = emptyList()
    }
    override suspend fun clearDocuments() {
        documentState.value = emptyList()
    }
    override suspend fun clearDirectoryPeople() {
        directoryState.value = emptyList()
    }
    override suspend fun clearNews() {
        newsState.value = emptyList()
    }
    override suspend fun clearEvents() {
        eventState.value = emptyList()
    }
}

private class RepositorySettingsRepository : SettingsRepository {
    override val settings = MutableStateFlow(
        UserSettings(
            languageTag = null,
            notifications = NotificationPreferences(true, true, true, true, true),
            calendarSyncEnabled = false,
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
    var lastFetched: Instant? = null
    override suspend fun lastFetchedAt(feature: SyncFeature): Instant? = lastFetched
    override suspend fun markFeatureFetched(feature: SyncFeature) = Unit
    override suspend fun markSynced() = Unit
    override suspend fun clearSyncMetadata() = Unit
    override suspend fun setShowGradeLetters(enabled: Boolean) = Unit
    override suspend fun setEstimateGrades(enabled: Boolean) = Unit
}

private class RepositoryNotificationScheduler : NotificationScheduler {
    val agendaChanges = mutableListOf<String>()
    val grades = mutableListOf<String>()
    val absences = mutableListOf<String>()
    val projects = mutableListOf<String>()
    val documents = mutableListOf<String>()

    override fun ensureChannels() = Unit
    override suspend fun scheduleStudentSync(intervalMinutes: Long) = Unit
    override suspend fun runStudentSyncNow() = Unit
    override suspend fun cancelStudentSync() = Unit
    override suspend fun scheduleReminders(targets: List<ReminderTarget>, classLeadMinutes: Int, deadlineLeadMinutes: Int) = Unit
    override suspend fun showSyncFailure() = Unit
    override suspend fun showNewGrade(grade: Grade) {
        grades += grade.id
    }
    override suspend fun showNewAbsence(absence: Absence) {
        absences += absence.id
    }
    override suspend fun showAgendaChange(event: AgendaEvent) {
        agendaChanges += event.id
    }
    override suspend fun showProjectDeadline(project: Project) {
        projects += project.id
    }
    override suspend fun showNewDocument(document: AcademicDocument) {
        documents += document.id
    }
}

private fun jsonElement(value: String): JsonElement {
    return Json.parseToJsonElement(value)
}

private fun agendaEntity(id: String) = AgendaEventEntity(id, "Old", 1L, 2L, null, null, null, null, null)
private fun gradeEntity(id: String) = GradeEntity(id, "Old", "Old", 10.0, 20.0, null, null, null, null)
private fun absenceEntity(id: String) = AbsenceEntity(id, "Old", 1L, 2L, false, null, null)
private fun projectEntity(id: String) = ProjectEntity(id, "Old", null, null, null, null, 0, null, null)
private fun documentEntity(id: String) = AcademicDocumentEntity(id, "Old", null, null, null, "old.pdf", null, null, null, null, null)
private fun directoryEntity(id: String) = DirectoryPersonEntity(id, "Old", null, "student", null, null, null)
private fun eventEntity(id: String) = StudentEventEntity(id, "Old", null, null, null, null, null, null, null, false)
