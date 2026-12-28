package com.elg.studly.adapters.primary.viewmodel

import android.net.Uri
import com.elg.studly.application.ports.CalendarSyncPort
import com.elg.studly.application.ports.NetworkMonitor
import com.elg.studly.application.ports.StudentDataRepository
import com.elg.studly.application.usecase.LogoutUseCase
import com.elg.studly.application.usecase.RefreshStudentDataUseCase
import com.elg.studly.application.usecase.StudentSyncProgress
import com.elg.studly.application.usecase.SyncPhase
import com.elg.studly.domain.model.*
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class StudentViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private lateinit var repository: StudentDataRepository
    private lateinit var calendarSyncPort: CalendarSyncPort
    private lateinit var refreshStudentDataUseCase: RefreshStudentDataUseCase
    private lateinit var logoutUseCase: LogoutUseCase
    private lateinit var networkMonitor: NetworkMonitor

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        repository = mockk(relaxed = true) {
            every { observeDashboard() } returns MutableStateFlow(mockk<DashboardSummary>(relaxed = true))
            every { observeAgenda() } returns MutableStateFlow(emptyList())
            every { observeGrades() } returns MutableStateFlow(emptyList())
            every { observeAbsences() } returns MutableStateFlow(emptyList())
            every { observeCourses() } returns MutableStateFlow(emptyList())
            every { observeProjects() } returns MutableStateFlow(emptyList())
            every { observePracticals() } returns MutableStateFlow(emptyList())
            every { observeDocuments() } returns MutableStateFlow(emptyList())
            every { observeDirectory() } returns MutableStateFlow(emptyList())
            every { observeNews() } returns MutableStateFlow(emptyList())
            every { observeEvents() } returns MutableStateFlow(emptyList())
        }
        calendarSyncPort = mockk(relaxed = true)
        refreshStudentDataUseCase = mockk(relaxed = true)
        logoutUseCase = mockk(relaxed = true)
        networkMonitor = mockk {
            every { isOnline } returns MutableStateFlow(true)
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun createViewModel(progress: StudentSyncProgress = StudentSyncProgress()): StudentViewModel {
        return StudentViewModel(
            repository = repository,
            calendarSyncPort = calendarSyncPort,
            refreshStudentDataUseCase = refreshStudentDataUseCase,
            logoutUseCase = logoutUseCase,
            networkMonitor = networkMonitor,
            syncProgress = progress
        )
    }

    @Test
    fun returningToForegroundRefreshesOnceWithoutForcingOrOverlapping() = runTest(dispatcher) {
        val viewModel = createViewModel()
        runCurrent()
        viewModel.onForeground()
        runCurrent()
        io.mockk.coVerify(exactly = 1) { refreshStudentDataUseCase(false, null) }

        val release = CompletableDeferred<Unit>()
        coEvery { refreshStudentDataUseCase(any(), any()) } coAnswers { release.await() }
        viewModel.onForeground()
        runCurrent()
        viewModel.onForeground()
        runCurrent()
        release.complete(Unit)
        runCurrent()
        io.mockk.coVerify(exactly = 2) { refreshStudentDataUseCase(false, null) }
    }

    @Test
    fun cachedDashboardIsVisibleBeforeConnectivityAndRefreshComplete() = runTest(dispatcher) {
        val connectivity = MutableSharedFlow<Boolean>()
        every { networkMonitor.isOnline } returns connectivity
        val profile = StudentProfile("student", "Ada", null, null, null, null, null)
        val saved = DashboardSummary(profile, null, emptyList(), emptyList(), emptyList(), Instant.EPOCH)
        val dashboard = MutableStateFlow(saved)
        every { repository.observeDashboard() } returns dashboard
        val release = CompletableDeferred<Unit>()
        coEvery { refreshStudentDataUseCase(any(), any()) } coAnswers { release.await() }
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.dashboard.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.grades.collect {} }
        runCurrent()

        assertEquals(saved, viewModel.dashboard.value.data)
        assertFalse(viewModel.dashboard.value.loading)
        assertTrue(viewModel.dashboard.value.refreshing)
        assertEquals(1, connectivity.subscriptionCount.value)
        connectivity.emit(false)
        runCurrent()
        assertFalse(viewModel.dashboard.value.online)
        assertEquals(saved, viewModel.dashboard.value.data)

        val updated = saved.copy(
            profile = profile.copy(displayName = "Ada Lovelace"),
            lastSyncAt = Instant.EPOCH.plusSeconds(1)
        )
        dashboard.value = updated
        release.complete(Unit)
        runCurrent()
        assertEquals(updated, viewModel.dashboard.value.data)
        assertFalse(viewModel.dashboard.value.refreshing)
    }

    @Test
    fun backgroundSyncShowsReadOnlyPreviewThenRevertsToStoredDashboard() = runTest(dispatcher) {
        val saved = DashboardSummary(null, null, emptyList(), emptyList(), emptyList(), null)
        val dashboard = MutableStateFlow(saved)
        every { repository.observeDashboard() } returns dashboard
        val progress = StudentSyncProgress()
        val viewModel = createViewModel(progress)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.dashboard.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.grades.collect {} }
        advanceUntilIdle()

        val profile = StudentProfile("student", "Ada", null, null, null, null, null)
        progress.start(firstSync = true)
        progress.showProfile(profile)
        advanceUntilIdle()
        assertEquals(profile, viewModel.dashboard.value.data?.profile)
        assertTrue(viewModel.dashboard.value.refreshing)
        assertEquals(SyncPhase.Initial, viewModel.grades.value.syncPhase)

        progress.finish()
        advanceUntilIdle()
        assertEquals(saved, viewModel.dashboard.value.data)
        assertFalse(viewModel.dashboard.value.refreshing)
        dashboard.value = saved.copy(profile = profile, lastSyncAt = Instant.EPOCH)
        progress.start(firstSync = false)
        advanceUntilIdle()
        assertEquals(SyncPhase.Updating, viewModel.grades.value.syncPhase)
        assertEquals(profile, viewModel.dashboard.value.data?.profile)
    }

    @Test
    fun cancelledRefreshReleasesIndicatorWithoutReportingAnError() = runTest(dispatcher) {
        coEvery { refreshStudentDataUseCase(any(), any()) } throws kotlinx.coroutines.CancellationException()
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.dashboard.collect {} }
        advanceUntilIdle()

        assertNull(viewModel.dashboard.value.error)
        assertFalse(viewModel.dashboard.value.refreshing)
        viewModel.refresh()
        advanceUntilIdle()
        io.mockk.coVerify(exactly = 1) { refreshStudentDataUseCase(true) }
    }

    @Test
    fun overlappingCalendarAndRefreshKeepIndicatorUntilBothFinish() = runTest(dispatcher) {
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        coEvery { refreshStudentDataUseCase(any(), any()) } coAnswers { release.await() }
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.dashboard.collect {} }

        viewModel.syncAgendaToCalendar(emptyList())
        advanceUntilIdle()
        assertTrue(viewModel.dashboard.value.refreshing)
        release.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.dashboard.value.refreshing)
    }

    @Test
    fun repeatedDownloadSharesPendingRequestAndClearsProgressOnCancellation() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val document = AcademicDocument("id", "Doc", null, null, "application/pdf", "doc.pdf", "url", null)
        val release = kotlinx.coroutines.CompletableDeferred<Unit>()
        coEvery { repository.downloadDocument(document, any()) } coAnswers {
            release.await()
            throw kotlinx.coroutines.CancellationException()
        }
        repeat(2) { viewModel.downloadDocument(document) }
        advanceUntilIdle()
        assertEquals(setOf("id"), viewModel.downloadingDocumentIds.value)
        io.mockk.coVerify(exactly = 1) { repository.downloadDocument(document, any()) }
        release.complete(Unit)
        advanceUntilIdle()
        assertTrue(viewModel.downloadingDocumentIds.value.isEmpty())
        assertTrue(viewModel.documentDownloadProgress.value.isEmpty())
        assertNull(viewModel.documentError.value)
    }

    @Test
    fun refreshTriggersUseCase() = runTest(dispatcher) {
        val viewModel = createViewModel()
        
        viewModel.refresh()
        advanceUntilIdle()

        io.mockk.coVerify { refreshStudentDataUseCase(true) }
    }

    @Test
    fun partialSyncFailureKeepsDataVisibleAndClearsAfterRetry() = runTest(dispatcher) {
        val cachedDashboard = mockk<DashboardSummary>(relaxed = true)
        every { repository.observeDashboard() } returns MutableStateFlow(cachedDashboard)
        val partialError = AppError.SyncIncomplete(calendarFailed = true, remindersFailed = false)
        coEvery { refreshStudentDataUseCase(any(), any()) } throws AppException(partialError)
        val viewModel = createViewModel()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.dashboard.collect {} }
        var successes = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.refreshSucceeded.collect { successes++ } }

        advanceUntilIdle()

        assertSame(cachedDashboard, viewModel.dashboard.value.data)
        assertEquals(partialError, viewModel.dashboard.value.error)
        assertFalse(viewModel.dashboard.value.refreshing)
        assertEquals(0, successes)
        io.mockk.coVerify(exactly = 0) { logoutUseCase() }

        coEvery { refreshStudentDataUseCase(any(), any()) } returns Unit
        viewModel.refresh()
        advanceUntilIdle()

        assertNull(viewModel.dashboard.value.error)
        assertSame(cachedDashboard, viewModel.dashboard.value.data)
        assertEquals(1, successes)
    }

    @Test
    fun syncAgendaToCalendarTriggersUseCase() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val events = listOf(mockk<AgendaEvent>())
        
        viewModel.syncAgendaToCalendar(events)
        advanceUntilIdle()

        io.mockk.coVerify { calendarSyncPort.sync(events) }
    }

    @Test
    fun openDocumentTriggersDownloadAndEmitsUri() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val document = AcademicDocument("id", "Doc", null, null, "application/pdf", "doc.pdf", "url", Instant.now())
        val uri = mockk<Uri>()
        coEvery { repository.downloadDocument(document, any()) } returns uri

        val requests = mutableListOf<DocumentOpenRequest>()
        val job = backgroundScope.launch {
            viewModel.documentOpenRequests.collect { requests.add(it) }
        }

        viewModel.openDocument(document)
        advanceUntilIdle()

        assertEquals(1, requests.size)
        assertEquals(uri, requests[0].uri)
        assertEquals("application/pdf", requests[0].mimeType)
        
        job.cancel()
    }

    @Test
    fun joinGroupTriggersUseCaseWithoutFullRefresh() = runTest(dispatcher) {
        val viewModel = createViewModel()
        coEvery { repository.joinGroup("courseId", "projectId", "groupId") } returns Unit

        viewModel.joinGroup("courseId", "projectId", "groupId")
        advanceUntilIdle()

        io.mockk.coVerify { repository.joinGroup("courseId", "projectId", "groupId") }
    }

    @Test
    fun reportOpenDocumentFailureSetsError() = runTest(dispatcher) {
        val viewModel = createViewModel()
        
        viewModel.reportOpenDocumentFailure()

        assertEquals(AppError.Storage, viewModel.documentError.value)
    }



    @Test
    fun leaveGroupTriggersUseCaseWithoutFullRefresh() = runTest(dispatcher) {
        val viewModel = createViewModel()
        coEvery { repository.leaveGroup("courseId", "projectId", "groupId") } returns Unit

        viewModel.leaveGroup("courseId", "projectId", "groupId")
        advanceUntilIdle()

        io.mockk.coVerify { repository.leaveGroup("courseId", "projectId", "groupId") }
    }



    @Test
    fun navigateToGradesPeriodUpdatesFlow() = runTest(dispatcher) {
        val viewModel = createViewModel()
        
        viewModel.navigateToGradesPeriod("2023-2024")
        
        assertEquals("2023-2024", viewModel.gradesPeriodToNavigate.first())
    }

    @Test
    fun navigateToAbsencesPeriodUpdatesFlow() = runTest(dispatcher) {
        val viewModel = createViewModel()
        
        viewModel.navigateToAbsencesPeriod("2023-2024")
        
        assertEquals("2023-2024", viewModel.absencesPeriodToNavigate.first())
    }

    @Test
    fun navigateToAgendaDateUpdatesFlow() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val date = LocalDate.of(2023, 10, 15)
        
        viewModel.navigateToAgendaDate(date)
        
        assertEquals(date, viewModel.agendaDateToNavigate.first())
        assertNull(withTimeoutOrNull(1) { viewModel.agendaDateToNavigate.first() })
    }

    @Test
    fun requestDepositEmitsGroupId() = runTest(dispatcher) {
        val viewModel = createViewModel()

        viewModel.requestDeposit("groupId")

        assertEquals("groupId", viewModel.depositRequests.first())
    }

    @Test
    fun downloadDocumentEmitsDownloadRequest() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val document = AcademicDocument("id", "Doc", null, null, "application/pdf", "doc.pdf", "url", Instant.now())
        val uri = mockk<Uri>()
        coEvery { repository.downloadDocument(document, any()) } returns uri
        val requests = mutableListOf<DocumentOpenRequest>()
        val job = backgroundScope.launch { viewModel.documentOpenRequests.collect { requests += it } }

        viewModel.downloadDocument(document)
        advanceUntilIdle()

        assertEquals(true, requests.single().downloadOnly)
        assertTrue(viewModel.downloadingDocumentIds.value.isEmpty())
        assertTrue(viewModel.documentDownloadProgress.value.isEmpty())
        job.cancel()
    }

    @Test
    fun downloadDocumentReportsNonAuthenticationFailure() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val document = AcademicDocument("id", "Doc", null, null, null, "doc.pdf", "url", Instant.now())
        coEvery { repository.downloadDocument(document, any()) } throws AppException(AppError.Network)

        viewModel.openDocument(document)
        advanceUntilIdle()

        assertEquals(AppError.Network, viewModel.documentError.value)
    }

    @Test
    fun downloadDocumentLogsOutForUnauthorizedFailure() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val document = AcademicDocument("id", "Doc", null, null, null, "doc.pdf", "url", Instant.now())
        coEvery { repository.downloadDocument(document, any()) } throws AppException(AppError.Unauthorized)

        viewModel.openDocument(document)
        advanceUntilIdle()

        io.mockk.coVerify { logoutUseCase() }
    }

    @Test
    fun syncAgendaToCalendarEmitsCompletion() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val events = listOf(mockk<AgendaEvent>())
        val completions = mutableListOf<Unit>()
        val job = backgroundScope.launch { viewModel.calendarSyncCompleted.collect { completions += it } }

        viewModel.syncAgendaToCalendar(events)
        advanceUntilIdle()

        assertEquals(1, completions.size)
        job.cancel()
    }

    @Test
    fun projectMessagesLoadAndSendCoverSuccessAndFailure() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val message = ProjectMessage("message", "Alice", "Hello", Instant.now(), false)
        coEvery { repository.projectMessages("group") } returns listOf(message)

        viewModel.loadProjectMessages("group")
        advanceUntilIdle()

        assertEquals(listOf(message), viewModel.projectMessages.value.getValue("group").data)
        viewModel.sendProjectMessage("group", "  hello  ")
        advanceUntilIdle()
        io.mockk.coVerify { repository.sendProjectMessage("group", "hello") }
        viewModel.sendProjectMessage("group", "   ")
        advanceUntilIdle()
        io.mockk.coVerify(exactly = 1) { repository.sendProjectMessage(any(), any()) }

        coEvery { repository.projectMessages("failure") } throws AppException(AppError.Network)
        viewModel.loadProjectMessages("failure")
        advanceUntilIdle()
        assertEquals(AppError.Network, viewModel.projectMessages.value.getValue("failure").error)
    }

    @Test
    fun featureStatesReflectObservedData() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val jobs = listOf(
            backgroundScope.launch { viewModel.dashboard.collect {} },
            backgroundScope.launch { viewModel.agenda.collect {} },
            backgroundScope.launch { viewModel.grades.collect {} },
            backgroundScope.launch { viewModel.absences.collect {} },
            backgroundScope.launch { viewModel.courses.collect {} },
            backgroundScope.launch { viewModel.projects.collect {} },
            backgroundScope.launch { viewModel.practicals.collect {} },
            backgroundScope.launch { viewModel.documents.collect {} },
            backgroundScope.launch { viewModel.directory.collect {} },
            backgroundScope.launch { viewModel.news.collect {} },
            backgroundScope.launch { viewModel.events.collect {} }
        )

        advanceUntilIdle()

        assertFalse(viewModel.agenda.value.loading)
        assertTrue(viewModel.agenda.value.online)
        jobs.forEach { it.cancel() }
    }

    @Test
    fun failuresAndFeatureRefreshUpdateState() = runTest(dispatcher) {
        val viewModel = createViewModel()
        coEvery { refreshStudentDataUseCase(true, setOf(SyncFeature.Agenda)) } throws AppException(AppError.Unauthorized)
        coEvery { calendarSyncPort.sync(any()) } throws AppException(AppError.Network)
        coEvery { repository.sendProjectMessage("failure", "message") } throws AppException(AppError.Unauthorized)
        coEvery { logoutUseCase() } throws IllegalStateException()

        viewModel.refresh(SyncFeature.Agenda)
        advanceUntilIdle()
        io.mockk.coVerify { refreshStudentDataUseCase(true, setOf(SyncFeature.Agenda)) }
        io.mockk.coVerify { logoutUseCase() }

        viewModel.syncAgendaToCalendar(emptyList())
        advanceUntilIdle()
        viewModel.sendProjectMessage("failure", "message")
        advanceUntilIdle()

        assertEquals(AppError.Unauthorized, viewModel.projectMessages.value.getValue("failure").error)
    }

    @Test
    fun documentOpenRequestKeepsConstructorValues() {
        val uri = mockk<Uri>()

        val request = DocumentOpenRequest(uri, null)

        assertEquals(uri, request.uri)
        assertEquals(null, request.mimeType)
        assertFalse(request.downloadOnly)
    }

    @Test
    fun openDocumentResolvesMimeTypeFromFileNameWhenMissing() = runTest(dispatcher) {
        val viewModel = createViewModel()
        val document = AcademicDocument("id", "Doc", null, null, null, "doc.pdf", "url", Instant.now())
        val extensionlessDocument = document.copy(id = "extensionless", fileName = "document")
        coEvery { repository.downloadDocument(document, any()) } returns mockk<Uri>()
        coEvery { repository.downloadDocument(extensionlessDocument, any()) } returns mockk<Uri>()
        val requests = mutableListOf<DocumentOpenRequest>()
        val job = backgroundScope.launch { viewModel.documentOpenRequests.collect { requests += it } }

        viewModel.openDocument(document)
        viewModel.openDocument(extensionlessDocument)
        advanceUntilIdle()

        assertEquals(2, requests.size)
        assertEquals(null, requests.last().mimeType)
        job.cancel()
    }
}
