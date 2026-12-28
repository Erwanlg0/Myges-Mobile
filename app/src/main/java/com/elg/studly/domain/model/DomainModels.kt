package com.elg.studly.domain.model

import java.time.Instant
import java.time.LocalDate

data class StudentProfile(
    val id: String,
    val displayName: String,
    val email: String?,
    val school: String?,
    val program: String?,
    val academicYear: String?,
    val avatarUrl: String?
)

data class AgendaEvent(
    val id: String,
    val title: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val room: String?,
    val teacher: String?,
    val type: String?,
    val modality: String?,
    val courseId: String?,
    val address: String? = null,
    val colorId: String? = null
)

data class Grade(
    val id: String,
    val courseName: String,
    val subject: String,
    val value: Double?,
    val scale: Double?,
    val coefficient: Double?,
    val average: Double?,
    val date: LocalDate?,
    val period: String?,
    val gradeLetter: String? = null
)

data class Absence(
    val id: String,
    val courseName: String,
    val startsAt: Instant,
    val endsAt: Instant,
    val justified: Boolean,
    val status: String?,
    val reason: String?,
    val period: String? = null
)

data class Course(
    val id: String,
    val name: String,
    val teacher: String?,
    val year: String?,
    val period: String?,
    val syllabus: String?,
    val fileCount: Int,
    val location: String? = null
)

data class ProjectStep(
    val id: String,
    val title: String,
    val deadline: Instant?,
    val status: String?
)

data class ProjectGroup(
    val id: String,
    val name: String,
    val students: List<String>,
    val isMine: Boolean
)

data class ProjectMessage(
    val id: String,
    val author: String,
    val body: String,
    val sentAt: Instant?,
    val mine: Boolean
)

data class Project(
    val id: String,
    val name: String,
    val courseName: String?,
    val groupName: String?,
    val status: String?,
    val deadline: Instant?,
    val steps: List<ProjectStep>,
    val fileCount: Int,
    val year: String? = null,
    val courseId: String? = null,
    val groups: List<ProjectGroup> = emptyList(),
    val startsAt: Instant? = null,
    val groupMode: String? = null,
    val maxStudents: Int? = null,
    val minStudents: Int? = null
)

data class Practical(
    val id: String,
    val name: String,
    val courseName: String?,
    val startsAt: Instant?,
    val endsAt: Instant?,
    val room: String?,
    val status: String?,
    val year: String? = null,
    val courseId: String? = null,
    val groups: List<ProjectGroup> = emptyList(),
    val steps: List<ProjectStep> = emptyList()
)

data class AcademicDocument(
    val id: String,
    val title: String,
    val category: String?,
    val year: String?,
    val mimeType: String?,
    val fileName: String,
    val downloadUrl: String?,
    val updatedAt: Instant?,
    val ownerId: String? = null,
    val groupId: String? = null,
    val inlineContent: String? = null
)

enum class DirectoryRole {
    Student,
    Teacher
}

data class DirectoryPerson(
    val id: String,
    val displayName: String,
    val email: String?,
    val role: DirectoryRole,
    val year: String?,
    val groupName: String?,
    val avatarUrl: String?
)

data class NewsItem(
    val id: String,
    val title: String,
    val body: String?,
    val publishedAt: Instant?,
    
    val html: String? = null,
    
    val imageUrl: String? = null
)

data class StudentEvent(
    val id: String,
    val title: String,
    val type: String?,
    val location: String?,
    val organizer: String?,
    val description: String?,
    val date: Instant?,
    val subscriptionStart: Instant?,
    val subscriptionEnd: Instant?,
    val subscribed: Boolean,
    val detailUrl: String? = null
)

data class DashboardSummary(
    val profile: StudentProfile?,
    val nextEvent: AgendaEvent?,
    val latestGrades: List<Grade>,
    val recentAbsences: List<Absence>,
    val dueProjects: List<Project>,
    val lastSyncAt: Instant?
)

data class Session(
    val username: String,
    val accessToken: String,
    val expiresAt: Instant?,
    val biometricEnabled: Boolean,
    val issuedAt: Instant,
    val refreshAfter: Instant
) {
    val isExpired: Boolean
        get() = expiresAt?.isBefore(Instant.now()) == true

    val requiresRefresh: Boolean
        get() = refreshAfter.isBefore(Instant.now())
}

data class NotificationPreferences(
    val grades: Boolean,
    val absences: Boolean,
    val agenda: Boolean,
    val projects: Boolean,
    val documents: Boolean
)

enum class AppPalette { Classic, Ocean, Forest, Sunset, Lavender }

data class DisplayOptions(
    val palette: AppPalette = AppPalette.Classic,
    val hideDashboardGrades: Boolean = false,
    val largeProjectText: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val agendaMode: AgendaMode = AgendaMode.Grid,
    val projectMemberPhotos: Boolean = false,
    val hideGpa: Boolean = false,
    val hideGradeBreakdown: Boolean = false,
    val hideEventDescriptions: Boolean = false,
    val showWeekNumber: Boolean = false,
    val shortCourseNames: Boolean = true,
    val showGridRooms: Boolean = true,
    val compactAssignments: Boolean = false,
    val separateEmptyGroups: Boolean = false,
    val showGroupSize: Boolean = false,
    val sortGroupMembers: Boolean = false,
    val openTeamFirst: Boolean = false,
    val compactAgenda: Boolean = false,
    val compactGrades: Boolean = false,
)

enum class AgendaMode { Grid, Day, Week7, Month, List }

enum class ThemeMode {
    System,
    Light,
    Dark
}

enum class AgendaColorMode {
    Course,
    Location
}

data class UserSettings(
    val languageTag: String?,
    val notifications: NotificationPreferences,
    val calendarSyncEnabled: Boolean,
    val biometricEnabled: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.System,
    val dynamicColorEnabled: Boolean = false,
    val agendaColorMode: AgendaColorMode = AgendaColorMode.Course,
    val refreshIntervals: RefreshIntervals = RefreshIntervals(),
    
    val classReminderLeadMinutes: Int = NO_REMINDER_MINUTES,
    
    val deadlineReminderLeadMinutes: Int = NO_REMINDER_MINUTES,
    val lastSyncAt: Instant?,
    val showGradeLetters: Boolean = false,
    val estimateGrades: Boolean = false,
    val display: DisplayOptions = DisplayOptions()
)


const val NO_REMINDER_MINUTES = 0
val REMINDER_LEAD_CHOICES = listOf(0, 15, 30, 60, 120, 24 * 60)

fun clampReminderLeadMinutes(minutes: Int): Int =
    if (minutes in REMINDER_LEAD_CHOICES) minutes else NO_REMINDER_MINUTES


enum class ReminderKind {
    
    Class,
    
    Deadline
}


data class ReminderTarget(
    val id: String,
    val title: String,
    val dueAt: Instant,
    val kind: ReminderKind,
    val route: String
)


const val MIN_REFRESH_MINUTES = 15
const val MAX_REFRESH_MINUTES = 24 * 60
const val DEFAULT_REFRESH_MINUTES = 6 * 60

fun clampRefreshMinutes(minutes: Int): Int = minutes.coerceIn(MIN_REFRESH_MINUTES, MAX_REFRESH_MINUTES)


enum class SyncFeature {
    Agenda,
    Grades,
    Absences,
    Projects,
    Documents,
    Directory,
    News,
    Events
}


data class RefreshIntervals(
    val agenda: Int = DEFAULT_REFRESH_MINUTES,
    val grades: Int = DEFAULT_REFRESH_MINUTES,
    val absences: Int = DEFAULT_REFRESH_MINUTES,
    val projects: Int = DEFAULT_REFRESH_MINUTES,
    val documents: Int = DEFAULT_REFRESH_MINUTES,
    val directory: Int = DEFAULT_REFRESH_MINUTES,
    val news: Int = DEFAULT_REFRESH_MINUTES,
    val events: Int = DEFAULT_REFRESH_MINUTES
) {
    fun minutesFor(feature: SyncFeature): Int = when (feature) {
        SyncFeature.Agenda -> agenda
        SyncFeature.Grades -> grades
        SyncFeature.Absences -> absences
        SyncFeature.Projects -> projects
        SyncFeature.Documents -> documents
        SyncFeature.Directory -> directory
        SyncFeature.News -> news
        SyncFeature.Events -> events
    }

    fun with(feature: SyncFeature, minutes: Int): RefreshIntervals {
        val value = clampRefreshMinutes(minutes)
        return when (feature) {
            SyncFeature.Agenda -> copy(agenda = value)
            SyncFeature.Grades -> copy(grades = value)
            SyncFeature.Absences -> copy(absences = value)
            SyncFeature.Projects -> copy(projects = value)
            SyncFeature.Documents -> copy(documents = value)
            SyncFeature.Directory -> copy(directory = value)
            SyncFeature.News -> copy(news = value)
            SyncFeature.Events -> copy(events = value)
        }
    }

    
    fun smallestIntervalMinutes(): Int =
        clampRefreshMinutes(SyncFeature.entries.minOf { minutesFor(it) })
}

data class CalendarAccount(
    val id: Long,
    val displayName: String,
    val accountName: String
)
