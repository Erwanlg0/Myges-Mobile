package com.elg.studly.adapters.secondary.repository

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.elg.studly.adapters.secondary.pdf.PdfGenerator
import com.elg.studly.adapters.secondary.api.MyGesApiService
import com.elg.studly.adapters.secondary.api.htmlToPlainText
import com.elg.studly.adapters.secondary.api.mimeTypeToFileExtension
import com.elg.studly.adapters.secondary.api.toAbsences
import com.elg.studly.adapters.secondary.api.toAgendaEvents
import com.elg.studly.adapters.secondary.api.toClassInfos
import com.elg.studly.adapters.secondary.api.toDirectoryPeople
import com.elg.studly.adapters.secondary.api.toGrades
import com.elg.studly.adapters.secondary.api.toEvents
import com.elg.studly.adapters.secondary.api.toNews
import com.elg.studly.adapters.secondary.api.toProfile
import com.elg.studly.adapters.secondary.api.toProjectMessages
import com.elg.studly.adapters.secondary.api.toYears
import com.elg.studly.adapters.secondary.storage.StudentDao
import com.elg.studly.adapters.secondary.storage.toDomain
import com.elg.studly.adapters.secondary.storage.toEntity
import com.elg.studly.adapters.secondary.storage.toGroupEntities
import com.elg.studly.adapters.secondary.storage.toStepEntities
import com.elg.studly.application.ports.NotificationScheduler
import com.elg.studly.application.ports.SettingsRepository
import com.elg.studly.application.ports.StudentDataRepository
import com.elg.studly.application.usecase.StudentSyncProgress
import com.elg.studly.application.usecase.isFeatureDue
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.AppError
import com.elg.studly.domain.model.AppException
import com.elg.studly.domain.model.Course
import com.elg.studly.domain.model.DashboardSummary
import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NewsItem
import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.RefreshIntervals
import com.elg.studly.domain.model.StudentEvent
import com.elg.studly.domain.model.StudentProfile
import com.elg.studly.domain.model.SyncFeature
import dagger.Lazy
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.net.URLDecoder
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.Instant
import java.time.LocalDate
import java.time.Year
import java.time.ZoneOffset
import java.nio.charset.StandardCharsets
import java.util.Base64
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

@Singleton
class OfflineFirstStudentDataRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val apiProvider: Lazy<MyGesApiService>,
    private val daoProvider: Lazy<StudentDao>,
    private val settingsRepository: SettingsRepository,
    private val notificationScheduler: NotificationScheduler,
    private val syncProgress: StudentSyncProgress
) : StudentDataRepository {
    private val api get() = apiProvider.get()
    private val dao get() = daoProvider.get()
    private val requests = SyncRequests()
    private val academics by lazy { AcademicDataSource(api, requests) }
    private val syncMutex = Mutex()

    // Resolving the DAO loads SQLCipher and reads the database key from the keystore.
    private fun <T> localFlow(query: () -> Flow<T>): Flow<T> =
        flow { emitAll(query()) }.buffer(0).flowOn(Dispatchers.IO)

    override fun observeDashboard(): Flow<DashboardSummary> = localFlow {
        combine(
            dao.observeProfile(),
            dao.observeDashboardEvent(System::currentTimeMillis),
            dao.observeGrades().map { it.cachedDashboardGrades() }.distinctUntilChanged(),
            dao.observeLatestAbsence(),
            dao.observeDueProjects(System::currentTimeMillis)
        ) { profile, event, grades, absence, projects ->
            DashboardSummary(
                profile = profile?.toDomain(),
                nextEvent = event,
                latestGrades = grades,
                recentAbsences = listOfNotNull(absence?.toDomain()),
                dueProjects = projects,
                lastSyncAt = null
            )
        }.combine(settingsRepository.settings.map { it.lastSyncAt }.distinctUntilChanged()) { summary, lastSyncAt ->
            summary.copy(lastSyncAt = lastSyncAt)
        }
    }

    override fun observeAgenda(): Flow<List<AgendaEvent>> = localFlow { dao.observeAgenda().mapRows { it.toDomain() } }
    override fun observeGrades(): Flow<List<Grade>> = localFlow { dao.observeGrades().mapRows { it.toDomain() } }
    override fun observeAbsences(): Flow<List<Absence>> = localFlow { dao.observeAbsences().mapRows { it.toDomain() } }
    override fun observeCourses(): Flow<List<Course>> = localFlow { dao.observeCourses().mapRows { it.toDomain() } }

    override fun observeProjects(): Flow<List<Project>> = localFlow {
        combine(dao.observeProjects(), dao.observeProjectSteps(), dao.observeProjectGroups()) { projects, steps, groups ->
            val stepsByProject = steps.groupBy { it.projectId }
            val groupsByProject = groups.groupBy { it.projectId }
            projects.map { project -> project.toDomain(stepsByProject[project.id].orEmpty(), groupsByProject[project.id].orEmpty()) }
        }
    }

    override fun observePracticals(): Flow<List<Practical>> = localFlow {
        combine(dao.observePracticals(), dao.observeProjectSteps(), dao.observeProjectGroups()) { practicals, steps, groups ->
            val stepsByPractical = steps.groupBy { it.projectId }
            val groupsByPractical = groups.groupBy { it.projectId }
            practicals.map { it.toDomain(stepsByPractical[it.id].orEmpty(), groupsByPractical[it.id].orEmpty()) }
        }
    }

    override fun observeDocuments(): Flow<List<AcademicDocument>> = localFlow { dao.observeDocuments().mapRows { it.toDomain() } }
    override fun observeDirectory(): Flow<List<DirectoryPerson>> = localFlow { dao.observeDirectory().mapRows { it.toDomain() } }
    override fun observeNews(): Flow<List<NewsItem>> = localFlow { dao.observeNews().mapRows { it.toDomain() } }
    override fun observeEvents(): Flow<List<StudentEvent>> = localFlow { dao.observeEvents().mapRows { it.toDomain() } }

    private fun <Row, Item> Flow<List<Row>>.mapRows(transform: (Row) -> Item): Flow<List<Item>> =
        map { rows -> rows.map(transform) }

    override suspend fun syncAll(force: Boolean, features: Set<SyncFeature>?) {
        syncMutex.withLock {
            syncAllLocked(force, features)
        }
    }

    private suspend fun syncAllLocked(force: Boolean, features: Set<SyncFeature>?) {
        withContext(Dispatchers.IO) {
            try {
                purgeExpiredDocumentCache(File(context.cacheDir, DOCUMENT_CACHE))
                val settings = settingsRepository.settings.first()
                val due = features ?: dueFeatures(force, settings.refreshIntervals)
                if (due.isEmpty()) return@withContext

                val firstSync = settings.lastSyncAt == null
                syncProgress.start(firstSync)
                // Finish all authoritative reads before changing the offline snapshot.
                val fetched = fetchSnapshot(force, due, firstSync)
                saveSnapshot(due, fetched)
                due.forEach { settingsRepository.markFeatureFetched(it) }
            } catch (failure: Exception) {
                throw failure.toRepositoryException()
            } finally {
                syncProgress.finish()
            }
        }
    }

    private suspend fun fetchSnapshot(force: Boolean, due: Set<SyncFeature>, firstSync: Boolean): FetchedData = coroutineScope {
        val agenda = if (SyncFeature.Agenda in due) async {
            fetchAgendaEvents(firstSync).also { syncProgress.showAgenda(it.events, Instant.now()) }
        } else null
        val events = if (SyncFeature.Events in due) async { requests.call { fetchEvents() } } else null
        val academicDue = SyncFeature.Projects in due || SyncFeature.Documents in due
        val needYears = academicDue || SyncFeature.Grades in due ||
            SyncFeature.Absences in due || SyncFeature.Directory in due
        val profile = if (needYears) profileAndYears(force) else null
        val years = profile?.years.orEmpty()
        val grades = if (SyncFeature.Grades in due) async {
            fetchGrades(years).also(syncProgress::showGrades)
        } else null
        // The five news endpoints must not occupy every slot before the profile arrives.
        val news = if (SyncFeature.News in due) async { fetchNews() } else null
        val academic = if (academicDue) {
            async { academics.fetch(years, checkNotNull(profile).profile.id, due) }
        } else null
        val directory = if (SyncFeature.Directory in due) async { fetchDirectory(years) } else null
        val absences = if (SyncFeature.Absences in due) {
            fetchAbsences(years, absencePeriods(grades?.await(), academic?.await()?.courses))
        } else null
        FetchedData(
            profile?.profile, agenda?.await(), grades?.await(), absences, academic?.await(),
            directory?.await(), news?.await(), events?.await()
        )
    }

    private suspend fun saveSnapshot(due: Set<SyncFeature>, fetched: FetchedData) {
        val needProjects = SyncFeature.Projects in due
        val needDocuments = SyncFeature.Documents in due
        val previousIds = SyncedIds(
            agenda = fetched.agenda?.previousIds.orEmpty(),
            grades = if (SyncFeature.Grades in due) dao.gradeIds().toSet() else emptySet(),
            absences = if (SyncFeature.Absences in due) dao.absenceIds().toSet() else emptySet(),
            projects = if (needProjects) dao.projectIds().toSet() else emptySet(),
            documents = if (needDocuments) dao.documentIds().toSet() else emptySet()
        )

        fetched.profile?.let { dao.syncProfile(it.toEntity()) }
        fetched.agenda?.let { agenda ->
            dao.syncAgendaWindow(
                agenda.events.map { it.toEntity() },
                agenda.window.start,
                agenda.window.end
            )
        }
        fetched.grades?.let { grades -> dao.syncGrades(grades.map { it.toEntity() }) }
        fetched.absences?.let { absences -> dao.syncAbsences(absences.map { it.toEntity() }) }
        fetched.academic?.let { academic ->
            dao.syncCourses(academic.courses.map { it.toEntity() })
            if (needProjects) {
                dao.syncProjectsAndPracticals(
                    projects = academic.projects.map { it.toEntity() },
                    projectGroups = academic.projects.flatMap { it.toGroupEntities() } +
                        academic.practicals.flatMap { it.toGroupEntities() },
                    projectSteps = academic.projects.flatMap { it.toStepEntities() } +
                        academic.practicals.flatMap { it.toStepEntities() },
                    practicals = academic.practicals.map { it.toEntity() }
                )
            }
            if (needDocuments) {
                dao.syncDocuments(academic.documents.map { it.toEntity() })
            }
        }
        fetched.directory?.let { people -> dao.syncDirectory(people.map { it.toEntity() }) }
        fetched.news?.let { news -> dao.syncNews(news.distinctBy { it.id }.map { it.toEntity() }) }
        fetched.events?.let { events -> dao.syncEvents(events.distinctBy { it.id }.map { it.toEntity() }) }

        notifyAboutChanges(
            previousIds = previousIds,
            agenda = fetched.agenda?.events.orEmpty(),
            grades = fetched.grades.orEmpty(),
            absences = fetched.absences.orEmpty(),
            projects = if (needProjects) fetched.academic?.projects.orEmpty() else emptyList(),
            documents = if (needDocuments) fetched.academic?.documents.orEmpty() else emptyList()
        )
    }

    private suspend fun dueFeatures(force: Boolean, intervals: RefreshIntervals): Set<SyncFeature> {
        if (force) return SyncFeature.entries.toSet()
        val now = Instant.now()
        return SyncFeature.entries.filterTo(mutableSetOf()) { settingsRepository.isFeatureDue(it, intervals, now) }
    }

    private suspend fun profileAndYears(force: Boolean): ProfileAndYears {
        val cached = if (force) null else dao.profile()
        if (cached != null && !cached.academicYear.isNullOrBlank()) {
            val years = cached.academicYear.split(",").map { it.trim() }.filter { it.isNotBlank() }
            return ProfileAndYears(cached.toDomain(), years)
        }
        return coroutineScope {
            val years = async { requests.call { api.years() }?.toYears().orEmpty() }
            val trimesters = async { optionalRequest { requests.call { api.trimesterYears() }?.toYears() }.orEmpty() }
            val profile = requests.call { api.profile() }.toProfile()
            syncProgress.showProfile(profile)
            val active = (years.await() + trimesters.await() + listOfNotNull(profile.academicYear))
                .flatMap { year -> YEAR_PATTERN.findAll(year).map { it.value } }
                .distinct()
                .sortedDescending()
                .ifEmpty { listOf(Year.now().value.toString()) }
            ProfileAndYears(profile.copy(academicYear = active.asReversed().joinToString(", ")), active)
        }
    }

    private suspend fun fetchAgendaEvents(firstSync: Boolean): AgendaData {
        val previousIds = dao.agendaIds().toSet()
        val window = if (firstSync || previousIds.isEmpty()) AgendaWindow.firstSync() else AgendaWindow.subsequentSync()
        val events = requests.call { api.agenda(start = window.start, end = window.end) }
        return AgendaData(events?.toAgendaEvents().orEmpty(), window, previousIds)
    }

    private suspend fun fetchGrades(years: List<String>): List<Grade> {
        return requests.map(years) { year ->
            api.grades(year)?.toGrades(year).orEmpty()
        }.flatten().distinctBy { it.id }
    }

    private suspend fun fetchAbsences(years: List<String>, periods: List<String>): List<Absence> {
        return requests.map(years) { year ->
            api.absences(year)?.toAbsences(year, periods).orEmpty()
        }.flatten().distinctBy { it.id }
    }

    private suspend fun fetchDirectory(years: List<String>): List<DirectoryPerson> {
        return years.flatMap { directoryPeople(it) }
            .groupingBy { it.id }
            .reduce { _, first, other ->
                first.copy(
                    avatarUrl = first.avatarUrl ?: other.avatarUrl,
                    groupName = first.groupName ?: other.groupName,
                    email = first.email ?: other.email
                )
            }.values.toList()
    }

    private suspend fun fetchNews(): List<NewsItem> = coroutineScope {
        listOf(
            async { optionalRequest { requests.call { api.minimumVersion() }?.toNews() }.orEmpty() },
            async { requests.call { api.news() }?.toNews().orEmpty() },
            async { optionalRequest { requests.call { api.newsBanners() }?.toNews() }.orEmpty() },
            async { optionalRequest { requests.call { api.partners() }?.toNews() }.orEmpty() },
            async { optionalRequest { requests.call { api.speedMeetingAppointments() }?.toNews() }.orEmpty() }
        ).awaitAll().flatten()
    }

    private suspend fun fetchEvents(): List<StudentEvent> = api.events()?.toEvents().orEmpty()
    private suspend fun absencePeriods(grades: List<Grade>?, courses: List<Course>?): List<String> {
        val periods = linkedSetOf<String>()
        fun addPeriod(period: String?) {
            if (period != null && period.contains(YEAR_PATTERN)) periods.add(period)
        }
        if (grades == null) dao.grades().forEach { addPeriod(it.period) } else grades.forEach { addPeriod(it.period) }
        if (courses == null) dao.courses().forEach { addPeriod(it.period) } else courses.forEach { addPeriod(it.period) }
        return periods.toList()
    }

    override suspend fun clearCache() {
        syncMutex.withLock {
            withContext(Dispatchers.IO) {
                dao.clearAll()
                File(context.cacheDir, DOCUMENT_CACHE).deleteRecursively()
            }
        }
    }

    override suspend fun downloadDocument(document: AcademicDocument, onProgress: (Float?) -> Unit): Uri {
        return withContext(Dispatchers.IO) {
            try {
                val directory = File(context.cacheDir, DOCUMENT_CACHE).apply { mkdirs() }
                purgeExpiredDocumentCache(directory)
                val documentDirectory = File(directory, document.id.documentCacheDirectoryName()).apply { mkdirs() }
                val inlineContent = document.inlineContent ?: dao.documentInlineContent(document.id)
                val target = if (inlineContent != null) {
                    val file = File(documentDirectory, document.fileName.sanitizedFileName())
                    val temporary = File.createTempFile("document-", ".tmp", documentDirectory)
                    onProgress(0f)
                    try {
                        if (document.mimeType == "application/pdf") {
                            temporary.outputStream().use {
                                PdfGenerator.generatePdfFromText(inlineContent, document.title, it)
                            }
                        } else {
                            temporary.writeText(inlineContent, StandardCharsets.UTF_8)
                        }
                        temporary.moveReplacing(file)
                    } finally {
                        temporary.delete()
                    }
                    onProgress(1f)
                    file
                } else {
                    val remoteUrl = document.normalizedDownloadUrl()
                    val response = api.download(remoteUrl)
                    if (!response.isSuccessful) throw HttpException(response)
                    val body = response.body() ?: throw AppException(AppError.EmptyResponse)
                    body.use { content ->
                        val finalUrl = response.raw().request.url
                        val isLoginRedirect = finalUrl.host.contains("cas", ignoreCase = true) ||
                            finalUrl.encodedPath.contains("login", ignoreCase = true) ||
                            finalUrl.encodedPath.contains("j_spring", ignoreCase = true)
                        val isHtml = content.contentType()?.let {
                            it.type == "text" && it.subtype.equals("html", ignoreCase = true)
                        } == true
                        if (isLoginRedirect || isHtml) throw AppException(AppError.DocumentUnavailable)
                        val fileName = response.headers()["Content-Disposition"]?.contentDispositionFileName()
                            ?: document.fileName.withExtension(content.contentType())
                        val file = File(documentDirectory, fileName.sanitizedFileName())
                        val temporary = File.createTempFile("document-", ".tmp", documentDirectory)
                        try {
                            content.copyToFile(temporary, onProgress)
                            currentCoroutineContext().ensureActive()
                            temporary.moveReplacing(file)
                        } finally {
                            temporary.delete()
                        }
                        onProgress(1f)
                        file
                    }
                }
                target.setLastModified(Instant.now().toEpochMilli())
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", target)
            } catch (throwable: Throwable) {
                throw throwable.toRepositoryException()
            }
        }
    }

    private suspend fun ResponseBody.copyToFile(file: File, onProgress: (Float?) -> Unit) {
        val length = contentLength()
        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
        var copied = 0L
        var lastPercent = 0
        onProgress(0f.takeIf { length > 0 })
        byteStream().use { input ->
            file.outputStream().use { output ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    if (length <= 0) continue
                    val percent = (100.0 * copied / length).toInt()
                    if (percent > lastPercent && percent < 100) {
                        onProgress(percent / 100f)
                        lastPercent = percent
                    }
                }
            }
        }
    }

    override suspend fun joinGroup(courseId: String, projectId: String, groupId: String) {
        changeGroupMembership(projectId, groupId, join = true) { api.joinGroup(courseId, projectId, groupId) }
    }

    override suspend fun leaveGroup(courseId: String, projectId: String, groupId: String) {
        changeGroupMembership(projectId, groupId, join = false) { api.leaveGroup(courseId, projectId, groupId) }
    }

    override suspend fun subscribeEvent(eventId: String) = changeEventSubscription(eventId, subscribed = true) {
        api.subscribeEvent(eventId)
    }

    override suspend fun unsubscribeEvent(eventId: String) = changeEventSubscription(eventId, subscribed = false) {
        api.unsubscribeEvent(eventId)
    }

    private suspend fun changeEventSubscription(
        eventId: String,
        subscribed: Boolean,
        action: suspend () -> Response<ResponseBody>
    ) {
        withContext(Dispatchers.IO) {
            val response = try {
                action()
            } catch (throwable: Throwable) {
                throw throwable.toRepositoryException()
            }
            if (!response.isSuccessful) throw HttpException(response).toRepositoryException()
            runCatching { dao.updateEventSubscribed(eventId, subscribed) }
        }
    }

    override suspend fun projectMessages(groupId: String) = withContext(Dispatchers.IO) {
        try {
            api.projectGroupMessages(groupId)?.toProjectMessages(dao.profile()?.id).orEmpty()
        } catch (throwable: Throwable) {
            throw throwable.toRepositoryException()
        }
    }

    override suspend fun sendProjectMessage(groupId: String, message: String) {
        withContext(Dispatchers.IO) {
            val body = JsonObject(mapOf("message" to JsonPrimitive(message)))
            val response = try {
                api.sendProjectGroupMessage(groupId, body)
            } catch (throwable: Throwable) {
                throw throwable.toRepositoryException()
            }
            if (!response.isSuccessful) {
                throw HttpException(response).toRepositoryException()
            }
        }
    }

    private suspend fun changeGroupMembership(
        projectId: String,
        groupId: String,
        join: Boolean,
        action: suspend () -> Response<ResponseBody>
    ) {
        withContext(Dispatchers.IO) {
            val response = try {
                action()
            } catch (throwable: Throwable) {
                throw throwable.toRepositoryException()
            }
            if (!response.isSuccessful) throw HttpException(response).toRepositoryException()
            applyGroupMembership(projectId, groupId, join)
        }
    }

    private suspend fun applyGroupMembership(projectId: String, groupId: String, join: Boolean) {
        runCatching {
            val selfName = dao.profile()?.displayName?.trim().orEmpty()
            val current = dao.projectGroups().filter { it.projectId == projectId }
            if (current.isEmpty()) return@runCatching
            val updated = current.map { group ->
                val students = group.students.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                val withoutSelf = students.filter { !it.equals(selfName, ignoreCase = true) }
                when {
                    group.id == groupId && join -> group.copy(
                        isMine = true,
                        students = (withoutSelf + selfName).filter { it.isNotEmpty() }.joinToString("\n")
                    )
                    group.id == groupId -> group.copy(isMine = false, students = withoutSelf.joinToString("\n"))
                    join -> group.copy(isMine = false, students = withoutSelf.joinToString("\n"))
                    else -> group
                }
            }
            dao.replaceGroupsForProject(projectId, updated)
        }
    }

    internal fun AcademicDocument.normalizedDownloadUrl(): String {
        val url = downloadUrl ?: return "me/annualDocuments/$id"
        
        
        
        val parsed = url.toHttpUrlOrNull()
        if (parsed != null && parsed.host.contains("ges-dl", ignoreCase = true)) {
            val courseId = parsed.queryParameter("courseId")
            if (!courseId.isNullOrBlank()) return "me/$courseId/files/$id"
        }
        return url
    }

    internal fun Throwable.toRepositoryException(): AppException {
        return when (this) {
            is CancellationException -> throw this
            is AppException -> this
            is HttpException -> if (code() == 401 || code() == 403) {
                AppException(AppError.Unauthorized)
            } else {
                val errorBody = runCatching { response()?.errorBody()?.string() }.getOrNull()
                val parsedMessage = errorBody?.let { body ->
                    if (body.trimStart().startsWith("<")) {
                        body.htmlErrorSummary()
                    } else {
                        runCatching {
                            val json = Json.parseToJsonElement(body).jsonObject
                            json["message"]?.jsonPrimitive?.content
                                ?: json["error"]?.jsonPrimitive?.content
                                ?: json["detail"]?.jsonPrimitive?.content
                                ?: body.take(100)
                        }.getOrElse {
                            body.take(100)
                        }
                    }
                }?.takeIf { it.isNotBlank() } ?: message()
                AppException(AppError.Remote(code(), parsedMessage))
            }
            is IOException -> AppException(AppError.Network)
            else -> AppException(AppError.Unexpected(message))
        }
    }

    // ponytail: title tag or first text line is enough for maintenance pages; full HTML viewer if someone asks
    internal fun String.htmlErrorSummary(): String? {
        val title = Regex("(?is)<title[^>]*>(.*?)</title>")
            .find(this)?.groupValues?.get(1)?.htmlToPlainText()
        val summary = title?.takeIf { it.isNotBlank() }
            ?: htmlToPlainText().lineSequence().firstOrNull { it.isNotBlank() }
        return summary?.take(100)
    }

    internal fun String.documentCacheDirectoryName(): String {
        return Base64.getUrlEncoder().withoutPadding()
            .encodeToString(toByteArray(StandardCharsets.UTF_8))
            .ifBlank { "document" }
    }

    private fun File.moveReplacing(target: File) {
        try {
            Files.move(toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (_: AtomicMoveNotSupportedException) {
            Files.move(toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }

    internal fun String.withExtension(contentType: MediaType?): String {
        val extension = contentType?.toFileExtension() ?: return this
        if (endsWith(".$extension", ignoreCase = true)) return this
        return "$this.$extension"
    }

    internal fun MediaType.toFileExtension(): String? = toString().mimeTypeToFileExtension()

    internal fun String.contentDispositionFileName(): String? {
        return split(';')
            .map { it.trim() }
            .firstNotNullOfOrNull { part ->
                when {
                    part.startsWith("filename*=", ignoreCase = true) -> part.substringAfter('=')
                        .substringAfter("''")
                        .trim('"')
                        .let { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }
                        .takeIf { it.isNotBlank() }
                    part.startsWith("filename=", ignoreCase = true) -> part.substringAfter('=')
                        .trim('"')
                        .takeIf { it.isNotBlank() }
                    else -> null
                }
            }
    }

    private suspend fun directoryPeople(year: String): List<DirectoryPerson> = coroutineScope {
        val teachers = async { requests.call { api.teachers(year) }?.toDirectoryPeople(DirectoryRole.Teacher, year) }
        val students = async {
            optionalRequest { requests.call { api.students(year) }?.toDirectoryPeople(DirectoryRole.Student, year) }
        }
        val classes = requests.call { api.classes(year) }?.toClassInfos().orEmpty()
        val byClass = requests.map(classes) { info ->
            val people = optionalRequest { api.classStudents(info.id)?.toDirectoryPeople(DirectoryRole.Student, year).orEmpty() }
                ?: optionalRequest { api.classStudents(info.id, year)?.toDirectoryPeople(DirectoryRole.Student, year) }.orEmpty()
            people.map { person ->
                if (person.groupName.isNullOrBlank() && !info.name.isNullOrBlank()) {
                    person.copy(groupName = info.name)
                } else person
            }
        }
        buildList {
            addAll(teachers.await().orEmpty())
            byClass.forEach { addAll(it) }
            addAll(students.await().orEmpty())
        }
    }

    private suspend fun notifyAboutChanges(
        previousIds: SyncedIds,
        agenda: List<AgendaEvent>,
        grades: List<Grade>,
        absences: List<Absence>,
        projects: List<Project>,
        documents: List<AcademicDocument>
    ) {
        val settings = settingsRepository.settings.first()
        val today = LocalDate.now(ZoneOffset.UTC)
        val currentAcademicYearStart = (if (today.monthValue >= 9) today.year else today.year - 1).toString()

        if (settings.notifications.agenda && previousIds.agenda.isNotEmpty()) {
            agenda.filter { it.id !in previousIds.agenda }.forEach { notificationScheduler.showAgendaChange(it) }
        }
        if (settings.notifications.grades && previousIds.grades.isNotEmpty()) {
            grades.filter { it.id !in previousIds.grades && (it.academicYearStart() == null || it.academicYearStart()!! >= currentAcademicYearStart) }
                .forEach { notificationScheduler.showNewGrade(it) }
        }
        if (settings.notifications.absences && previousIds.absences.isNotEmpty()) {
            absences.filter { it.id !in previousIds.absences && (it.academicYearStart() == null || it.academicYearStart()!! >= currentAcademicYearStart) }
                .forEach { notificationScheduler.showNewAbsence(it) }
        }
        if (settings.notifications.projects && previousIds.projects.isNotEmpty()) {
            projects.filter { it.id !in previousIds.projects && (it.year == null || it.year!! >= currentAcademicYearStart) }
                .forEach { notificationScheduler.showProjectDeadline(it) }
        }
        if (settings.notifications.documents && previousIds.documents.isNotEmpty()) {
            documents.filter { it.id !in previousIds.documents && (it.year == null || it.year!! >= currentAcademicYearStart) }
                .forEach { notificationScheduler.showNewDocument(it) }
        }
    }

    private companion object {
        const val DOCUMENT_CACHE = "documents"
        val YEAR_PATTERN = Regex("\\d{4}")
    }
}

private data class SyncedIds(
    val agenda: Set<String>,
    val grades: Set<String>,
    val absences: Set<String>,
    val projects: Set<String>,
    val documents: Set<String>
)

private data class ProfileAndYears(
    val profile: StudentProfile,
    val years: List<String>
)

private data class AgendaData(
    val events: List<AgendaEvent>,
    val window: AgendaWindow,
    val previousIds: Set<String>
)

private data class FetchedData(
    val profile: StudentProfile?,
    val agenda: AgendaData?,
    val grades: List<Grade>?,
    val absences: List<Absence>?,
    val academic: AcademicData?,
    val directory: List<DirectoryPerson>?,
    val news: List<NewsItem>?,
    val events: List<StudentEvent>?
)

internal data class AgendaWindow(
    val start: Long,
    val end: Long
) {
    companion object {
        fun firstSync(today: LocalDate = LocalDate.now(ZoneOffset.UTC)): AgendaWindow {
            val start = LocalDate.of(2023, 9, 1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            val end = today.plusDays(365)
                .atTime(23, 59, 59, 999_000_000)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
            return AgendaWindow(start, end)
        }

        fun subsequentSync(today: LocalDate = LocalDate.now(ZoneOffset.UTC)): AgendaWindow {
            val start = today.minusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            val end = today.plusDays(365)
                .atTime(23, 59, 59, 999_000_000)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
            return AgendaWindow(start, end)
        }

        fun fromToday(today: LocalDate = LocalDate.now(ZoneOffset.UTC)): AgendaWindow {
            val start = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
            val end = today.plusDays(27)
                .atTime(23, 59, 59, 999_000_000)
                .toInstant(ZoneOffset.UTC)
                .toEpochMilli()
            return AgendaWindow(start, end)
        }
    }
}

internal fun academicYearCandidates(
    apiYears: List<String>,
    profileYear: String?,
    currentYear: Int = Year.now().value
): List<String> {
    val declaredYears = (apiYears + listOfNotNull(profileYear, currentYear.toString()))
        .map { it.trim() }
        .filter { it.isNotBlank() }
    val startYear = declaredYears.mapNotNull { it.toAcademicYearInt() }.maxOrNull() ?: currentYear
    val descendingYears = (startYear downTo startYear - YEAR_FALLBACK_DEPTH).map { it.toString() }
    return (descendingYears + declaredYears.sortedByDescending { it.toAcademicYearInt() ?: Int.MIN_VALUE }).distinct()
}

private fun String.toAcademicYearInt(): Int? {
    return Regex("\\d{4}").find(this)?.value?.toIntOrNull()
}

private fun Grade.academicYearStart(): String? {
    Regex("\\d{4}\\s*-\\s*\\d{4}").find(period.orEmpty())?.value?.take(4)?.let { return it }
    return date?.let { if (it.monthValue >= 9) it.year else it.year - 1 }?.toString()
}

private fun Absence.academicYearStart(): String? {
    Regex("\\d{4}\\s*-\\s*\\d{4}").find(period.orEmpty())?.value?.take(4)?.let { return it }
    val date = startsAt.atZone(ZoneOffset.UTC).toLocalDate()
    return (if (date.monthValue >= 9) date.year else date.year - 1).toString()
}

private const val YEAR_FALLBACK_DEPTH = 10

internal fun String.sanitizedFileName(): String {
    return replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "document" }
}
