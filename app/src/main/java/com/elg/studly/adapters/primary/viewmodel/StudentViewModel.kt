package com.elg.studly.adapters.primary.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.elg.studly.adapters.primary.state.FeatureUiState
import java.time.LocalDate
import java.net.URLConnection
import com.elg.studly.application.ports.CalendarSyncPort
import com.elg.studly.application.ports.NetworkMonitor
import com.elg.studly.application.ports.StudentDataRepository
import com.elg.studly.application.usecase.LogoutUseCase
import com.elg.studly.application.usecase.RefreshStudentDataUseCase
import com.elg.studly.application.usecase.StudentSyncProgress
import com.elg.studly.application.usecase.SyncPhase
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.AppError
import com.elg.studly.domain.model.Course
import com.elg.studly.domain.model.DashboardSummary
import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NewsItem
import com.elg.studly.domain.model.StudentEvent
import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectMessage
import com.elg.studly.domain.model.SyncFeature
import com.elg.studly.domain.model.toAppError
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DocumentOpenRequest(
    val uri: Uri,
    val mimeType: String?,
    val downloadOnly: Boolean = false
)

@HiltViewModel
class StudentViewModel @Inject constructor(
    private val repository: StudentDataRepository,
    private val calendarSyncPort: CalendarSyncPort,
    private val refreshStudentDataUseCase: RefreshStudentDataUseCase,
    private val logoutUseCase: LogoutUseCase,
    networkMonitor: NetworkMonitor,
    private val syncProgress: StudentSyncProgress
) : ViewModel() {
    private val refreshing = MutableStateFlow(false)
    private val online = MutableStateFlow(true)
    private var hasEnteredForeground = false
    private var activeRefreshes = 0
    private val error = MutableStateFlow<AppError?>(null)
    private val _downloadingDocumentIds = MutableStateFlow(emptySet<String>())
    private val _documentDownloadProgress = MutableStateFlow(emptyMap<String, Float?>())
    private val _documentError = MutableStateFlow<AppError?>(null)
    val documentError: StateFlow<AppError?> = _documentError
    val downloadingDocumentIds: StateFlow<Set<String>> = _downloadingDocumentIds
    val documentDownloadProgress: StateFlow<Map<String, Float?>> = _documentDownloadProgress
    val documentOpenRequests = MutableSharedFlow<DocumentOpenRequest>()
    private val _refreshSucceeded = MutableSharedFlow<Unit>()
    val refreshSucceeded: SharedFlow<Unit> = _refreshSucceeded
    private val _calendarSyncCompleted = MutableSharedFlow<Unit>()
    val calendarSyncCompleted: SharedFlow<Unit> = _calendarSyncCompleted
    private val _projectMessages = MutableStateFlow<Map<String, FeatureUiState<List<ProjectMessage>>>>(emptyMap())
    val projectMessages: StateFlow<Map<String, FeatureUiState<List<ProjectMessage>>>> = _projectMessages
    private var calendarSyncJob: Job? = null

    private val _depositRequests = MutableSharedFlow<String>()
    val depositRequests: SharedFlow<String> = _depositRequests

    private val agendaDateNavigation = Channel<LocalDate>(Channel.BUFFERED)
    val agendaDateToNavigate = agendaDateNavigation.receiveAsFlow()

    fun requestDeposit(groupId: String) {
        viewModelScope.launch { _depositRequests.emit(groupId) }
    }

    private val gradesPeriodNavigation = Channel<String>(Channel.BUFFERED)
    val gradesPeriodToNavigate = gradesPeriodNavigation.receiveAsFlow()
    private val absencesPeriodNavigation = Channel<String>(Channel.BUFFERED)
    val absencesPeriodToNavigate = absencesPeriodNavigation.receiveAsFlow()

    fun navigateToAgendaDate(date: LocalDate) {
        agendaDateNavigation.trySend(date)
    }

    fun navigateToGradesPeriod(period: String) {
        gradesPeriodNavigation.trySend(period)
    }

    fun navigateToAbsencesPeriod(period: String) {
        absencesPeriodNavigation.trySend(period)
    }

    val dashboard: StateFlow<FeatureUiState<DashboardSummary?>> = repository.observeDashboard()
        .combine(syncProgress.preview) { saved, pending ->
            if (pending == null || saved.lastSyncAt != null) saved else saved.copy(
                profile = saved.profile ?: pending.profile,
                nextEvent = saved.nextEvent ?: pending.nextEvent,
                latestGrades = saved.latestGrades.ifEmpty { pending.latestGrades }
            )
        }
        .asFeatureState(null)

    val agenda: StateFlow<FeatureUiState<List<AgendaEvent>>> = repository.observeAgenda()
        .asFeatureState(emptyList())

    val grades: StateFlow<FeatureUiState<List<Grade>>> = repository.observeGrades()
        .asFeatureState(emptyList())

    val absences: StateFlow<FeatureUiState<List<Absence>>> = repository.observeAbsences()
        .asFeatureState(emptyList())

    val courses: StateFlow<FeatureUiState<List<Course>>> = repository.observeCourses()
        .asFeatureState(emptyList())

    val projects: StateFlow<FeatureUiState<List<Project>>> = repository.observeProjects()
        .asFeatureState(emptyList())

    val practicals: StateFlow<FeatureUiState<List<Practical>>> = repository.observePracticals()
        .asFeatureState(emptyList())

    val documents: StateFlow<FeatureUiState<List<AcademicDocument>>> = repository.observeDocuments()
        .asFeatureState(emptyList())

    val directory: StateFlow<FeatureUiState<List<DirectoryPerson>>> = repository.observeDirectory()
        .asFeatureState(emptyList())

    val news: StateFlow<FeatureUiState<List<NewsItem>>> = repository.observeNews()
        .asFeatureState(emptyList())

    val events: StateFlow<FeatureUiState<List<StudentEvent>>> = repository.observeEvents()
        .asFeatureState(emptyList())

    init {
        autoRefresh()
        observeNetworkRecovery(networkMonitor.isOnline)
    }

    
    fun refresh(feature: SyncFeature? = null) =
        launchRefresh(force = true, features = feature?.let { setOf(it) })

    fun onForeground() {
        // The initial refresh already starts in init, before the first ON_START.
        if (hasEnteredForeground && online.value) autoRefresh()
        hasEnteredForeground = true
    }

    private fun autoRefresh() = launchRefresh(force = false)

    private fun launchRefresh(force: Boolean, features: Set<SyncFeature>? = null) {
        viewModelScope.launch {
            if (refreshing.value) return@launch
            _documentError.value = null
            whileRefreshing {
                if (!force && refreshStudentDataUseCase.isCacheFresh()) return@whileRefreshing
                refreshStudentDataUseCase(force, features)
                _refreshSucceeded.emit(Unit)
            }
        }
    }

    fun syncAgendaToCalendar(events: List<AgendaEvent>) {
        if (calendarSyncJob?.isActive == true) return
        calendarSyncJob = viewModelScope.launch {
            whileRefreshing {
                calendarSyncPort.sync(events)
                _calendarSyncCompleted.emit(Unit)
            }
        }
    }

    fun openDocument(document: AcademicDocument) = fetchDocument(document, downloadOnly = false)

    fun downloadDocument(document: AcademicDocument) = fetchDocument(document, downloadOnly = true)

    private fun fetchDocument(document: AcademicDocument, downloadOnly: Boolean) {
        viewModelScope.launch {
            if (document.id in _downloadingDocumentIds.value) return@launch
            _downloadingDocumentIds.update { it + document.id }
            _documentDownloadProgress.update { it + (document.id to null) }
            _documentError.value = null
            try {
                val uri = repository.downloadDocument(document) { progress ->
                    _documentDownloadProgress.update { it + (document.id to progress) }
                }
                documentOpenRequests.emit(DocumentOpenRequest(uri, document.resolvedMimeType(), downloadOnly))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val appError = failure.toAppError()
                if (appError == AppError.Unauthorized) handleFailure(failure)
                else _documentError.value = appError
            } finally {
                _downloadingDocumentIds.update { it - document.id }
                _documentDownloadProgress.update { it - document.id }
            }
        }
    }

    fun joinGroup(courseId: String, projectId: String, groupId: String) {
        changeGroupMembership { repository.joinGroup(courseId, projectId, groupId) }
    }

    fun leaveGroup(courseId: String, projectId: String, groupId: String) {
        changeGroupMembership { repository.leaveGroup(courseId, projectId, groupId) }
    }

    fun subscribeEvent(eventId: String) {
        changeGroupMembership { repository.subscribeEvent(eventId) }
    }

    fun unsubscribeEvent(eventId: String) {
        changeGroupMembership { repository.unsubscribeEvent(eventId) }
    }

    fun loadProjectMessages(groupId: String) {
        viewModelScope.launch {
            _projectMessages.update { states ->
                states + (groupId to (states[groupId] ?: FeatureUiState(emptyList())).copy(refreshing = true, error = null))
            }
            runCatching { repository.projectMessages(groupId) }
                .onSuccess { messages ->
                    _projectMessages.update { states ->
                        states + (groupId to FeatureUiState(data = messages.sortedBy { it.sentAt }, online = true))
                    }
                }
                .onFailure { throwable ->
                    val appError = throwable.toAppError()
                    _projectMessages.update { states ->
                        states + (groupId to (states[groupId] ?: FeatureUiState(emptyList())).copy(refreshing = false, error = appError))
                    }
                    if (appError == AppError.Unauthorized) handleFailure(throwable)
                }
        }
    }

    fun sendProjectMessage(groupId: String, message: String) {
        val trimmed = message.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            _projectMessages.update { states ->
                states + (groupId to (states[groupId] ?: FeatureUiState(emptyList())).copy(refreshing = true, error = null))
            }
            runCatching { repository.sendProjectMessage(groupId, trimmed) }
                .onSuccess { loadProjectMessages(groupId) }
                .onFailure { throwable ->
                    val appError = throwable.toAppError()
                    _projectMessages.update { states ->
                        states + (groupId to (states[groupId] ?: FeatureUiState(emptyList())).copy(refreshing = false, error = appError))
                    }
                    if (appError == AppError.Unauthorized) handleFailure(throwable)
                }
        }
    }

    private fun changeGroupMembership(action: suspend () -> Unit) {
        viewModelScope.launch {
            if (refreshing.value) return@launch
            whileRefreshing(action)
        }
    }

    private suspend fun whileRefreshing(action: suspend () -> Unit) {
        activeRefreshes++
        refreshing.value = true
        error.value = null
        try {
            action()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            handleFailure(failure)
        } finally {
            activeRefreshes--
            refreshing.value = activeRefreshes > 0
        }
    }

    fun reportOpenDocumentFailure() {
        _documentError.value = AppError.Storage
    }

    private suspend fun handleFailure(throwable: Throwable) {
        val appError = throwable.toAppError()
        error.value = appError
        if (appError == AppError.Unauthorized) {
            runCatching { logoutUseCase() }
        }
    }

    private fun observeNetworkRecovery(connectivity: Flow<Boolean>) {
        viewModelScope.launch {
            connectivity.distinctUntilChanged().collect { isOnline ->
                val wasOnline = online.value
                online.value = isOnline
                if (!wasOnline && isOnline) autoRefresh()
            }
        }
    }

    private fun <T> Flow<T>.asFeatureState(initialValue: T): StateFlow<FeatureUiState<T>> {
        return combine(this, refreshing, error, online, syncProgress.phase) { data, isRefreshing, currentError, isOnline, phase ->
            FeatureUiState(
                data = data,
                loading = false,
                refreshing = isRefreshing || phase != SyncPhase.Idle,
                error = currentError,
                online = isOnline,
                syncPhase = phase
            )
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = FeatureUiState(initialValue)
        )
    }
}

private fun AcademicDocument.resolvedMimeType(): String? {
    if (!mimeType.isNullOrBlank()) return mimeType
    val extension = fileName.substringAfterLast('.', missingDelimiterValue = "")
    if (extension.isBlank()) return null
    return URLConnection.guessContentTypeFromName("file.$extension")
}
