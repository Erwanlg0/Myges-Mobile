package com.elg.studly.adapters.primary.ui

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.FontScale
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isPopup
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.elg.studly.R
import com.elg.studly.adapters.primary.state.FeatureUiState
import com.elg.studly.domain.model.AcademicDocument
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AgendaMode
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.AgendaColorMode
import com.elg.studly.domain.model.DirectoryPerson
import com.elg.studly.domain.model.DirectoryRole
import com.elg.studly.domain.model.DisplayOptions
import com.elg.studly.domain.model.StudentEvent
import com.elg.studly.adapters.primary.navigation.StudentDrawerSheet
import com.elg.studly.domain.model.AppPalette
import com.elg.studly.domain.model.Course
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NotificationPreferences
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectGroup
import com.elg.studly.domain.model.Practical
import com.elg.studly.domain.model.ProjectStep
import com.elg.studly.domain.model.ThemeMode
import com.elg.studly.domain.model.UserSettings
import com.elg.studly.ui.theme.MygesTheme
import kotlinx.coroutines.flow.emptyFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

class DisplayScreensTest {
    @get:Rule
    val compose = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun directorySearchAndClassSelectionFollowTheActiveRole() {
        val lou = DirectoryPerson("1", "Lou Simon", "lou@example.org", DirectoryRole.Student, "2026", "M1", null)
        val people = listOf(
            lou, lou.copy(id = "2", displayName = "Léa Roy", email = null, groupName = "M2"),
            lou.copy(id = "3", displayName = "Alex Martin", email = null, groupName = null, role = DirectoryRole.Teacher),
            lou.copy(id = "4", displayName = "Hugo Garcia", year = "2025", groupName = "L3")
        )
        compose.setContent {
            MygesTheme(darkTheme = true) {
                Surface(Modifier.safeDrawingPadding()) {
                    DirectoryContent(FeatureUiState(people, loading = false), onRetry = {})
                }
            }
        }
        compose.onNodeWithText("Hugo Garcia").assertDoesNotExist()
        compose.onNodeWithText("Léa Roy").assertIsDisplayed()
        capture("directory")
        compose.onNodeWithText(context.getString(R.string.directory_all_groups)).performClick()
        compose.onNode(hasAnyAncestor(isPopup()) and hasText("M1")).performClick()
        compose.onNodeWithText("Léa Roy").assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.directory_teachers)).performClick()
        compose.onNodeWithText("Alex Martin").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.directory_students)).performClick()
        compose.onNodeWithTag("directory-search").performTextInput("lea")
        compose.onNodeWithText("Léa Roy").assertIsDisplayed()
        compose.onNodeWithText("Lou Simon").assertDoesNotExist()
        compose.onNodeWithContentDescription(context.getString(R.string.directory_clear)).performClick()
        compose.onNodeWithText("Lou Simon").assertIsDisplayed()
    }

    @Test
    fun courseMenuDropsSemestersFromOtherYears() {
        val course = Course("1", "Architecture logicielle", null, "2026", "Semestre 1", null, 0)
        val previous = course.copy(id = "2", name = "Algorithmique", year = "2025", period = "Semestre 3")
        val state = FeatureUiState(listOf(course, previous), loading = false)
        compose.setContent {
            MygesTheme {
                Surface(Modifier.safeDrawingPadding()) {
                    CourseList(state, onRetry = {}) { Text(it.name) }
                }
            }
        }
        compose.onNodeWithText(course.name).assertIsDisplayed()
        compose.onNodeWithText("Semestre 1").performClick()
        compose.onNodeWithText("Semestre 3").assertDoesNotExist()
        compose.onNode(hasText("Semestre 1") and hasAnyAncestor(isPopup())).performClick()
        compose.onNodeWithText("2026").performClick()
        compose.onNodeWithText("2025").performClick()
        compose.onNodeWithText("Semestre 3").assertIsDisplayed()
        compose.onNodeWithText(previous.name).assertIsDisplayed()
        compose.onNodeWithText(course.name).assertDoesNotExist()
    }

    @Test
    fun missingProfilePhotoHasAnAccessibleFallback() {
        compose.setContent {
            MygesTheme { StudentAvatar(null, "Camille Martin", Modifier.size(56.dp)) }
        }
        compose.onNodeWithContentDescription(context.getString(R.string.profile_avatar_cd, "Camille Martin"))
            .assertIsDisplayed()
    }

    private fun showCards(content: @Composable () -> Unit) {
        compose.setContent {
            MygesTheme(darkTheme = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) { content() }
                }
            }
        }
    }

    @Test
    fun summaryAndEventPreviewsRespondToDisplayPreferences() {
        val grade = Grade("g-cc-1", "Mobile", "Projet", 16.0, 20.0, 2.0, null, LocalDate.of(2027, 1, 4), "Semestre 1")
        val event = StudentEvent("e", "Forum", null, null, null, "Présentation du programme", null, null, null, false)
        var display by mutableStateOf(DisplayOptions())
        var opened = false
        showCards {
            GradeSummaryCard(listOf(grade), display = display)
            EventCard(event, display.hideEventDescriptions) { opened = true }
        }
        val gpa = compose.onNodeWithText(context.getString(R.string.grades_gpa))
        val average = compose.onNodeWithText(context.getString(R.string.grades_cc_average))
        val description = compose.onNodeWithText(event.description!!)
        gpa.assertIsDisplayed()
        description.assertIsDisplayed()
        compose.runOnIdle { display = display.copy(hideGpa = true, hideEventDescriptions = true) }
        gpa.assertDoesNotExist()
        description.assertDoesNotExist()
        average.assertIsDisplayed()
        compose.runOnIdle { display = display.copy(hideGradeBreakdown = true) }
        average.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.grades_weighted_average)).assertIsDisplayed()
        compose.onNodeWithText("Forum").performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test
    fun compactAssignmentsKeepAccessToStepsInDetails() {
        val practical = Practical(
            "tp", "TP Kotlin", "Mobile", null, null, "B204", null,
            steps = listOf(ProjectStep("1", "Prototype", null, null))
        )
        var compact by mutableStateOf(false)
        var opened = false
        showCards { PracticalCard(practical, compact = compact) { opened = true } }
        compose.onNodeWithText("Prototype").assertIsDisplayed()
        compose.runOnIdle { compact = true }
        compose.onNodeWithText("Prototype").assertDoesNotExist()
        compose.onNodeWithText("TP Kotlin").performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test
    fun weekGridKeepsCourseActionsWhenThemeChanges() {
        val monday = LocalDate.of(2027, 1, 4)
        val zone = ZoneId.systemDefault()
        fun lesson(id: String, title: String, day: Long, hour: Int): AgendaEvent {
            val start = monday.plusDays(day).atTime(hour, 0).atZone(zone).toInstant()
            return AgendaEvent(id, title, start, start.plusSeconds(5400), "B20$id", null, null, null, id)
        }
        val lessons = listOf(
            lesson("1", "Design mobile", 0, 9), lesson("2", "Anglais", 1, 10),
            lesson("3", "Ergonomie", 2, 8), lesson("4", "Architecture", 0, 13),
            lesson("5", "Projet", 1, 14), lesson("6", "Cinéma", 2, 12),
            lesson("7", "M1 - t1 - Jetpack Compose", 3, 8), lesson("8", "Réseaux", 4, 9)
        )
        var dark by mutableStateOf(false)
        var opened = ""
        compose.setContent {
            MygesTheme(darkTheme = dark, palette = AppPalette.Ocean) {
                Surface(Modifier.fillMaxSize().safeDrawingPadding()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        AgendaToolbar(AgendaMode.Grid, monday, false, {}, {}, {}, {}, {}, showWeekNumber = true)
                        AgendaWeekGrid(monday, lessons, AgendaColorMode.Course) { opened = it.id }
                    }
                }
            }
        }
        compose.onNodeWithText("Design mobile").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals("1", opened)
            dark = true
        }
        compose.onNodeWithText("Anglais").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("2", opened) }
        compose.onNodeWithText("Réseaux").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("8", opened) }
        compose.onNodeWithText("Jetpack Compose").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.agenda_week_number, 1), substring = true).assertIsDisplayed()
        val next = compose.onNodeWithContentDescription(context.getString(R.string.cd_next))
        val menu = compose.onNodeWithContentDescription(context.getString(R.string.agenda_actions))
        assertEquals(next.fetchSemanticsNode().boundsInRoot.right, menu.fetchSemanticsNode().boundsInRoot.right, 1f)
        capture("grid-dark")
        compose.runOnIdle { dark = false }
        compose.onNodeWithText("Anglais").assertIsDisplayed()
        capture("grid-light")
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun narrowAgendaKeepsControlsAndFridayAtLargeFontSize() {
        val monday = LocalDate.of(2027, 1, 4)
        val start = monday.plusDays(4).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant()
        val event = AgendaEvent("f", "M1 - t1 - Français", start, start.plusSeconds(5400), "B245", null, null, null, null)
        var date = monday
        var opened = ""
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 640.dp))) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(1.6f)) {
                    MygesTheme {
                        Column(Modifier.padding(16.dp)) {
                            AgendaToolbar(AgendaMode.Grid, monday, false, {}, { date = it }, {}, {}, {})
                            AgendaWeekGrid(
                                monday, listOf(event), AgendaColorMode.Course,
                                DisplayOptions(shortCourseNames = false, showGridRooms = false)
                            ) { opened = it.id }
                        }
                    }
                }
            }
        }
        compose.onNodeWithText(context.getString(R.string.agenda_mode_grid)).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.agenda_today)).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(LocalDate.now(), date) }
        compose.onNodeWithContentDescription(context.getString(R.string.cd_next)).performClick()
        compose.runOnIdle { assertEquals(monday.plusWeeks(1), date) }
        compose.onNodeWithText(event.title).assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals("f", opened) }
        compose.onNodeWithText("B245").assertDoesNotExist()
    }

    @Test
    fun weekendEventsRemainAccessibleFromTheFiveDayGrid() {
        val monday = LocalDate.of(2027, 1, 4)
        val events = listOf(5L, 6L).map { day ->
            val start = monday.plusDays(day).atTime(10, 0).atZone(ZoneId.systemDefault()).toInstant()
            AgendaEvent("$day", "Atelier $day", start, start.plusSeconds(3600), null, null, null, null, null)
        }
        var selected = ""
        showCards {
            AgendaWeekGrid(monday, events, AgendaColorMode.Course) { selected = it.id }
        }
        events.forEach { event ->
            compose.onNodeWithText(event.title, substring = true).performScrollTo().performClick()
            compose.runOnIdle { assertEquals(event.id, selected) }
        }
    }

    @Test
    fun shortDrawerFillsTheWindow() {
        compose.setContent {
            MygesTheme {
                StudentDrawerSheet { Text("Menu") }
            }
        }
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val sheet = compose.onNodeWithTag("student-drawer").fetchSemanticsNode().boundsInRoot
        assertEquals(root.bottom, sheet.bottom, 1f)
    }

    @Test
    fun agendaMovesBySelectedPeriodAndKeepsExportInTheMenu() {
        val monday = LocalDate.of(2027, 1, 4)
        var date by mutableStateOf(monday)
        var mode by mutableStateOf(AgendaMode.Day)
        var exports = 0
        val start = monday.atTime(9, 0).atZone(ZoneId.systemDefault())
        val course = AgendaEvent(
            "1", "Architecture logicielle", start.toInstant(), start.plusHours(2).toInstant(),
            "A 204", "Lou Simon", null, null, null
        )
        showCards {
            AgendaToolbar(mode, date, false, { mode = it }, { date = it }, {}, {}, { exports++ })
            if (date == monday) AgendaEventCard(course)
        }
        val export = context.getString(R.string.agenda_sync_calendar_export)
        compose.onNodeWithText(export).assertDoesNotExist()
        capture("agenda")
        val next = compose.onNodeWithContentDescription(context.getString(R.string.cd_next))
        next.performClick()
        compose.runOnIdle { assertEquals(monday.plusDays(1), date) }
        compose.onNodeWithText(context.getString(R.string.agenda_mode_day)).performClick()
        compose.onNodeWithText(context.getString(R.string.agenda_mode_month)).performClick()
        next.performClick()
        compose.runOnIdle { assertEquals(monday.plusDays(1).plusMonths(1), date) }
        compose.onNodeWithText(context.getString(R.string.agenda_today)).performClick()
        compose.runOnIdle { assertEquals(LocalDate.now(), date) }
        compose.onNodeWithContentDescription(context.getString(R.string.agenda_actions)).performClick()
        compose.onNodeWithText(export).performClick()
        compose.runOnIdle { assertEquals(1, exports) }
    }

    @Test
    fun gradeDetailsKeepScoreAndMandatoryCourseAccessible() {
        val grade = Grade("g", "Ergonomie", "Projet", 16.0, 20.0, 2.0, null, LocalDate.of(2027, 1, 4), "Semestre 1")
        val components = listOf(
            grade.copy(id = "g-cc-1", subject = "Atelier", value = 17.0, date = LocalDate.of(2026, 12, 8)),
            grade.copy(id = "g-cc-2", subject = "Prototype", value = 19.0, date = LocalDate.of(2026, 12, 15)),
            grade.copy(id = "g-exam", subject = "Soutenance", value = 14.0)
        )
        var mandatory by mutableStateOf(false)
        var block by mutableStateOf("2")
        var closed = false
        compose.setContent {
            MygesTheme(darkTheme = true) {
                GradeDetailsDialog(
                    grade, components, block, mandatory, false, 0, onValueChange = { _, _ -> },
                    onBlockChange = { block = it }, onMandatoryToggle = { mandatory = it }, onDismiss = { closed = true }
                )
            }
        }
        compose.onNodeWithText("Ergonomie").assertIsDisplayed()
        compose.onNodeWithText("18/20").assertIsDisplayed()
        compose.onNodeWithText("Soutenance").assertIsDisplayed()
        capture("grade-details", dialog = true)
        compose.onNodeWithText("Atelier").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Soutenance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.grades_block_prefix, "2")).performScrollTo().performClick()
        compose.onNodeWithTag("grade-block").performTextReplacement("3")
        compose.onNodeWithText(context.getString(R.string.action_confirm)).performClick()
        compose.runOnIdle { assertEquals("3", block) }
        compose.onNodeWithText(context.getString(R.string.grades_mandatory_course)).performScrollTo().performClick()
        compose.runOnIdle { assertTrue(mandatory) }
        compose.onNodeWithContentDescription(context.getString(R.string.action_close)).performClick()
        compose.runOnIdle { assertTrue(closed) }
    }

    @Test
    fun gradeSimulationGroupsInputsAndAllowsDecimalValues() {
        val grade = Grade("g", "Architecture logicielle", "Projet", 15.0, 20.0, 3.0, null, null, "Semestre 2")
        val coursework = grade.copy(id = "g-cc-1", subject = "Modélisation", value = 16.0)
        val exam = grade.copy(id = "g-exam", subject = "Épreuve finale", value = 14.0)
        var extra by mutableStateOf(0)
        var edited: Pair<String, Double?>? = null
        var removed = ""
        compose.setContent {
            MygesTheme(darkTheme = false) {
                GradeDetailsDialog(
                    grade, listOf(coursework, exam), "", false, true, 0,
                    extraCcCount = extra, onAddCc = { extra++ }, onDeleteCc = { removed = it; extra-- },
                    onValueChange = { id, score -> edited = id to score },
                    onBlockChange = {}, onMandatoryToggle = {}, onDismiss = {}
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.grades_simulated_summary)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.grades_add_cc)).performScrollTo().performClick()
        compose.onNodeWithTag("grade-g-cc-sim-0").performScrollTo().assertIsDisplayed()
        capture("grade-simulation", dialog = true)
        compose.onNodeWithTag("grade-g-cc-sim-0").performTextReplacement("13,5")
        compose.runOnIdle { assertEquals("g-cc-sim-0" to 13.5, edited) }
        compose.onNodeWithContentDescription(context.getString(R.string.action_delete)).performScrollTo().performClick()
        compose.runOnIdle { assertEquals("g-cc-sim-0", removed) }
        compose.onNodeWithTag("grade-g-cc-sim-0").assertDoesNotExist()
        compose.onNodeWithTag("grade-g-exam").performScrollTo().performTextReplacement("17")
        compose.runOnIdle { assertEquals("g-exam" to 17.0, edited) }
    }

    @Test
    fun singleGradeShowsLetterWithoutInventingAnExam() {
        val grade = Grade("g-cc-1", "Anglais", "Oral", null, null, null, null, null, null, "A")
        compose.setContent {
            MygesTheme {
                GradeDetailsDialog(
                    grade, listOf(grade), "", false, false, 0, onValueChange = { _, _ -> },
                    onBlockChange = {}, onMandatoryToggle = {}, onDismiss = {}
                )
            }
        }
        compose.onNodeWithText("A").assertIsDisplayed()
        compose.onNodeWithText("Oral").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.grades_exam_title)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.grades_mandatory_course)).assertDoesNotExist()
    }

    @Test
    fun gradesKeepFiltersAndRequireConfirmationToClearSimulations() {
        val grade = Grade("g", "Ergonomie", "Projet", 16.0, 20.0, 2.0, null, LocalDate.of(2027, 1, 4), "Semestre 1")
        val second = grade.copy(id = "2", courseName = "Architecture logicielle", value = 14.0)
        var resets = 0
        showCards {
            var semester by remember { mutableStateOf<String?>(null) }
            var simulation by remember { mutableStateOf(false) }
            var annual by remember { mutableStateOf(false) }
            val semesters = listOf("Semestre 1").takeUnless { annual }
            GradeSections(annual) { annual = it }
            StudyPeriod(listOf("2026-2027"), "2026-2027", semesters, semester, {}, { semester = it })
            GradeSummaryCard(
                listOf(grade, second),
                listOf(grade.copy(id = "g-cc-1"), second.copy(id = "2-exam")),
                simulated = simulation
            )
            GradeSimulationControl(simulation, { simulation = it }, { resets++ })
            if (!annual) {
                GradeCard(grade, onOpen = {})
                GradeCard(second, onOpen = {})
            }
        }
        compose.onNodeWithText(context.getString(R.string.grades_year)).performClick()
        compose.onNodeWithText(grade.courseName).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.study_semester)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.grades_courses)).performClick()
        compose.onNodeWithText(context.getString(R.string.common_all)).performClick()
        compose.onNode(hasAnyAncestor(isPopup()) and hasText("Semestre 1")).performClick()
        capture("grades")
        compose.onNodeWithText(context.getString(R.string.grades_simulation_title)).performClick()
        compose.onNodeWithText(context.getString(R.string.grades_simulated_summary)).assertIsDisplayed()
        val reset = compose.onNodeWithText(context.getString(R.string.grades_simulation_reset))
        reset.performClick()
        compose.onNodeWithText(context.getString(R.string.action_cancel)).performClick()
        compose.runOnIdle { assertEquals(0, resets) }
        reset.performClick()
        compose.onNodeWithText(context.getString(R.string.action_confirm)).performClick()
        compose.runOnIdle { assertEquals(1, resets) }
    }

    @Test
    fun absenceTotalsStayAvailableWhileFiltering() {
        val start = Instant.parse("2027-01-04T08:00:00Z")
        val first = Absence("1", "Anglais", start, start.plusSeconds(3600), true, null, "Certificat", "Semestre 1")
        val lessons = listOf(
            first,
            first.copy(id = "2", courseName = "Mathématiques", justified = false, reason = null, period = "Semestre 2")
        )
        val navigation = emptyFlow<String>()
        compose.setContent {
            MygesTheme(darkTheme = false) {
                Surface(Modifier.safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
                    AbsencesContent(FeatureUiState(lessons, loading = false), null, navigation) {}
                }
            }
        }
        capture("absences")
        compose.onNodeWithText(context.getString(R.string.absence_pending)).performClick()
        compose.onNodeWithText("Anglais").assertDoesNotExist()
        compose.onNodeWithText("Mathématiques").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.common_all)).performClick()
        compose.onNodeWithText("Semestre 1").performClick()
        compose.onNodeWithText(context.getString(R.string.absence_no_result)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.absence_all)).performClick()
        compose.onNodeWithText("Certificat").assertIsDisplayed()
        compose.onNodeWithText("Mathématiques").assertDoesNotExist()
    }

    @Test
    fun practicalSharesProjectTabsAndKeepsItsRoomAndDeposit() {
        val group = ProjectGroup("tp1", "Binôme 1", listOf("Lou Simon", "Alex Martin"), true)
        val practical = Practical(
            "tp", "TP Kotlin", "Mobile", null, null, "B204", "Planifié",
            groups = listOf(group), steps = listOf(ProjectStep("1", "Prototypage", null, null))
        )
        var deposit = ""
        compose.setContent {
            MygesTheme(darkTheme = true) {
                AssignmentDetailsDialog(
                    DisplayOptions(), practical.toAssignment(), emptyList(), emptySet(), emptyMap(),
                    {}, {}, { deposit = it }, onDismiss = {}
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.practicals_detail_title)).assertIsDisplayed()
        compose.onNodeWithText("Prototypage").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_info_tab)).performClick()
        compose.onNodeWithText("B204").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_team_tab)).performClick()
        compose.onNodeWithText("Lou Simon").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_member_photos)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.projects_chat_open)).assertDoesNotExist()
        capture("practical", dialog = true)
        compose.onNodeWithText(context.getString(R.string.project_submissions_tab)).performClick()
        compose.onNodeWithText(context.getString(R.string.deposit_document)).performClick()
        compose.runOnIdle { assertEquals(group.id, deposit) }
    }

    @Test
    fun teamPreferenceOpensSortedMembersAndSeparatesEmptyGroups() {
        val groups = listOf(
            ProjectGroup("empty", "Groupe 1", emptyList(), false),
            ProjectGroup("team", "Groupe 2", listOf("Zoé Martin", "Alice Simon"), false)
        )
        val project = Project("p", "Atelier", "Kotlin", null, null, null, emptyList(), 0, groups = groups, maxStudents = 4)
        val display = DisplayOptions(
            openTeamFirst = true, separateEmptyGroups = true, sortGroupMembers = true, showGroupSize = true
        )
        compose.setContent {
            MygesTheme {
                AssignmentDetailsDialog(
                    display, project.toAssignment(), emptyList(), emptySet(), emptyMap(), {}, {}, {}, onDismiss = {}
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.projects_view_all_groups)).performScrollTo().performClick()
        val occupied = compose.onNodeWithText(context.getString(R.string.groups_with_members, 1)).fetchSemanticsNode()
        val names = compose.onNodeWithText("Alice Simon, Zoé Martin").fetchSemanticsNode()
        val empty = compose.onNodeWithText(context.getString(R.string.groups_empty, 1)).fetchSemanticsNode()
        assertTrue(occupied.boundsInRoot.bottom <= names.boundsInRoot.top)
        assertTrue(names.boundsInRoot.bottom <= empty.boundsInRoot.top)
        compose.onNodeWithText(context.getString(R.string.group_capacity, 2, 4)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.projects_group_empty)).assertIsDisplayed()
    }

    @Test
    fun groupFilesAndSubmissionsStaySeparateWithoutInstructions() {
        val group = ProjectGroup("team", "Équipe Indigo", listOf("Lou Simon", "Alex Martin"), true)
        val groups = listOf(group, group.copy(id = "other", name = "Équipe Azur", students = listOf("Marie Roy"), isMine = false))
        val project = Project("p", "Atelier mobile", "Kotlin", group.name, null, null, emptyList(), 2, groups = groups)
        var photos by mutableStateOf(false)
        val lou = DirectoryPerson("1", "SIMON Lou", null, DirectoryRole.Student, null, null,
            "android.resource://${context.packageName}/${R.mipmap.ic_launcher}")
        val alex = lou.copy(id = "2", displayName = "Alex Martin")
        val file = AcademicDocument("f", "Sujet", null, null, null, "sujet.pdf", null, null)
        var deposit: String? = null
        val documents = listOf(
            file,
            file.copy(id = "2", title = "Privé", groupId = "other"),
            file.copy(id = "3", title = "Dossier final", groupId = group.id)
        )
        compose.setContent {
            MygesTheme(darkTheme = true, palette = AppPalette.Lavender) {
                AssignmentDetailsDialog(
                    DisplayOptions(projectMemberPhotos = photos), project.toAssignment(), documents,
                    emptySet(), emptyMap(), {}, {}, { deposit = it }, emptyMap(), {}, { _, _ -> },
                    directory = listOf(
                        lou, lou.copy(year = "2024"), alex, alex.copy(id = "3"),
                        lou.copy(id = "4", displayName = "Marie Roy")
                    ),
                    onDismiss = {}
                )
            }
        }
        compose.onNodeWithText(context.getString(R.string.project_instructions)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.project_team_tab)).performClick()
        compose.onNodeWithText("Lou Simon").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.projects_no_steps)).assertDoesNotExist()
        capture("group", dialog = true)
        val toggle = compose.onNodeWithText(context.getString(R.string.project_member_photos))
        compose.onNodeWithText("L").assertIsDisplayed()
        toggle.assertDoesNotExist()
        compose.runOnIdle { photos = true }
        val photo = context.getString(R.string.profile_avatar_cd, "Lou Simon")
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(photo)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription(photo).assertIsDisplayed()
        compose.onNodeWithText("A").assertIsDisplayed()
        compose.runOnIdle { photos = false }
        compose.onNodeWithText("L").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.projects_view_all_groups)).performScrollTo().performClick()
        val title = context.getString(R.string.projects_groups_title)
        val dialog = compose.onNode(isDialog() and hasAnyDescendant(hasText(title)))
        val card = compose.onNodeWithText("Marie Roy").assertIsDisplayed()
        val width = dialog.fetchSemanticsNode().boundsInRoot.width
        val window = compose.onNode(isDialog() and hasAnyDescendant(hasText(project.name))).fetchSemanticsNode()
        assertEquals(window.boundsInRoot.width, width, 1f)
        assertTrue(card.fetchSemanticsNode().boundsInRoot.width > width * 0.75f)
        val marie = context.getString(R.string.profile_avatar_cd, "Marie Roy")
        compose.onNodeWithContentDescription(marie).assertDoesNotExist()
        compose.runOnIdle { photos = true }
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(marie)).fetchSemanticsNodes().isNotEmpty() }
        val avatar = compose.onNodeWithContentDescription(marie).assertIsDisplayed().fetchSemanticsNode()
        assertTrue(avatar.boundsInRoot.bottom <= card.fetchSemanticsNode().boundsInRoot.top)
        capture("groups", dialog = true)
        compose.onNode(hasContentDescription(context.getString(R.string.action_close)) and
            hasAnyAncestor(isDialog() and hasAnyDescendant(hasText(title)))).performClick()
        compose.onNodeWithText(context.getString(R.string.projects_chat_open)).performClick()
        compose.onNodeWithText(context.getString(R.string.projects_chat_title, group.name)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.action_close)).performClick()
        compose.onNodeWithText(context.getString(R.string.project_files_tab)).performClick()
        compose.onNodeWithText("Privé", substring = true).assertDoesNotExist()
        compose.onNodeWithText("Dossier final").assertDoesNotExist()
        compose.onNodeWithText("Sujet", substring = true).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_submissions_tab)).performClick()
        compose.onNodeWithText("Dossier final").assertIsDisplayed()
        compose.onNodeWithText("Privé", substring = true).assertDoesNotExist()
        capture("submissions", dialog = true)
        compose.onNodeWithText(context.getString(R.string.deposit_document)).performClick()
        compose.runOnIdle { assertEquals(group.id, deposit) }
    }

    @Test
    fun lateClassKeepsBothDatesAndGradesStayReachable() {
        val day = LocalDate.of(2027, 1, 4)
        val zone = ZoneId.systemDefault()
        val start = day.atTime(22, 30).atZone(zone)
        val end = start.plusHours(2)
        val event = AgendaEvent(
            "night", "Atelier de cinéma", start.toInstant(), end.toInstant(),
            "Studio 2", "Lou Simon", null, null, null
        )
        val grade = Grade("g", "Ergonomie", "Projet", 16.0, 20.0, 2.0, null, day, "Semestre 1")
        val absence = Absence(
            "a", "Anglais", start.minusDays(1).toInstant(), start.minusDays(1).plusHours(1).toInstant(),
            justified = true, status = null, reason = null
        )
        showCards {
            AgendaEventCard(event)
            GradeCard(grade)
            AbsenceCard(absence)
        }
        val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
            .withLocale(context.resources.configuration.locales[0])
        compose.onNodeWithText("${formatter.format(start)} – ${formatter.format(end)}").assertIsDisplayed()
        compose.onNodeWithText(grade.courseName).assertIsDisplayed()
        capture("study")
        compose.onNodeWithText(absence.courseName).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun expandingAStepDoesNotOpenTheProject() {
        val start = Instant.parse("2027-01-04T08:00:00Z")
        val event = AgendaEvent(
            "1", "Design mobile", start, start.plusSeconds(5400), "B204",
            "Camille Martin", null, "Présentiel", null
        )
        val project = Project(
            "atlas", "Atlas mobile", "Design mobile", null, "En cours", start.plusSeconds(205200),
            listOf(ProjectStep("1", "Maquettes", null, "Validé"), ProjectStep("2", "Prototype", null, "À livrer")),
            fileCount = 2
        )
        var opened = ""
        showCards {
            AgendaEventCard(event) { opened = event.id }
            ProjectCard(project) { opened = project.id }
        }
        capture("cards")
        val step = compose.onNodeWithText("Prototype")
        step.performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("À livrer").performScrollTo().assertIsDisplayed()
        compose.runOnIdle { assertEquals("", opened) }
        step.performClick()
        compose.onNodeWithText("À livrer").assertDoesNotExist()
        compose.onNodeWithText(project.name).performScrollTo().performClick()
        compose.runOnIdle { assertEquals(project.id, opened) }
        compose.onNodeWithText("B204").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(event.id, opened) }
    }

    @Test
    fun projectInstructionsCanBeReadToTheEnd() {
        val deadline = Instant.parse("2026-11-24T05:17:00Z")
        val project = Project(
            "p", "Projet final · 2026 · AL1", "M1 · Architecture logicielle", "Groupe 1", null,
            deadline,
            listOf(
                ProjectStep("1", "Livrables", deadline, "Terminé"),
                ProjectStep(
                    "2",
                    """Projet d’architecture
                        |Contexte métier libre. Justifiez les choix techniques et décrivez les principales interactions.
                        |1. Diagrammes des activités
                        |2. Diagrammes des entités et des relations
                        |3. Diagrammes fonctionnels et applicatifs
                        |4. Schéma de déploiement
                        |5. Proposition d’organisation pour la livraison
                        |Dernier livrable""".trimMargin(), deadline, "Terminé"
                )
            ),
            fileCount = 10, groupMode = "Libre"
        )
        compose.setContent {
            MygesTheme(darkTheme = true, palette = AppPalette.Lavender) {
                AssignmentDetailsDialog(
                    display = DisplayOptions(largeProjectText = true), project = project.toAssignment(), documents = emptyList(),
                    downloadingDocumentIds = emptySet(), documentDownloadProgress = emptyMap(),
                    onOpenDocument = {}, onDownloadDocument = {}, onDeposit = {},
                    messageStates = emptyMap(), onLoadMessages = {}, onSendMessage = { _, _ -> },
                    onDismiss = {}
                )
            }
        }
        compose.onNodeWithText(project.name).assertIsDisplayed()
        val details = context.getString(R.string.project_info_tab)
        if (compose.onAllNodesWithText(details).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText(details).performClick()
            compose.onNodeWithText("Groupe 1").performScrollTo().assertIsDisplayed()
            capture("project-info", dialog = true)
            compose.onNodeWithText(context.getString(R.string.project_instructions)).performClick()
        }
        capture("project", dialog = true)
        compose.onNodeWithText("Dernier livrable").performScrollTo().assertIsDisplayed()
        capture("instructions", dialog = true)
        if (compose.onAllNodesWithText(details).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText(details).performClick()
            compose.onNodeWithText(context.getString(R.string.project_instructions)).performClick()
            compose.onNodeWithText("Dernier livrable").assertIsDisplayed()
        }
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun wideSettingsKeepCategoriesVisibleBesideTheDetails() {
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(960.dp, 740.dp))) {
                Box(Modifier.testTag("settings-tablet")) { SettingsOverviewPreview() }
            }
        }
        compose.onNodeWithText(context.getString(R.string.settings_haptics)).performScrollTo().assertIsDisplayed()
        val studies = compose.onNodeWithText(context.getString(R.string.settings_studies))
        studies.assertIsDisplayed()
        capture("settings-tablet", tagged = true)
        studies.performClick()
        compose.onNodeWithText(context.getString(R.string.settings_agenda_default)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.settings_appearance)).assertIsDisplayed()
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun largeTextKeepsLastCategoryAndBackNavigationReachable() {
        compose.setContent {
            DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(DpSize(320.dp, 640.dp))) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.FontScale(1.6f)) {
                    SettingsOverviewPreview()
                }
            }
        }
        val about = context.getString(R.string.settings_about)
        val suggest = context.getString(R.string.about_suggest_improvement)
        val list = compose.onNode(hasScrollToIndexAction())
        list.performScrollToNode(hasText(about))
        compose.onNodeWithText(about).assertIsDisplayed().performClick()
        list.performScrollToNode(hasText(suggest))
        compose.onNodeWithText(suggest).assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.settings_categories)).performClick()
        compose.onNodeWithText(about).assertIsDisplayed()
    }

    @Test
    fun selectForestPalette() {
        compose.setContent {
            var settings by remember {
                mutableStateOf(
                    UserSettings(
                        null, NotificationPreferences(true, true, true, true, true), false,
                        themeMode = ThemeMode.Light, lastSyncAt = null
                    )
                )
            }
            MygesTheme(darkTheme = false, palette = settings.display.palette) {
                Surface(Modifier.safeDrawingPadding()) {
                    SettingsLayout(settings) { _, _ ->
                        appearancePreferences(settings, {}, {}, {}) { update ->
                            settings = settings.copy(display = update(settings.display))
                        }
                    }
                }
            }
        }
        val appearance = context.getString(R.string.settings_appearance)
        capture("categories")
        compose.onAllNodesWithText(appearance)[0].performClick()
        val label = context.getString(R.string.palette_forest)
        val forest = compose.onNode((hasContentDescription(label) or hasText(label)) and hasClickAction())
        forest.performScrollTo().performClick()
        forest.assertIsSelected()
        capture("theme")
        val haptics = compose.onNodeWithText(context.getString(R.string.settings_haptics))
        haptics.performScrollTo().assertIsOn().performClick()
        haptics.assertIsOff()
        compose.onNodeWithText(context.getString(R.string.settings_hide_event_descriptions))
            .performScrollTo().assertIsOff().performClick().assertIsOn()
    }

    @Test
    fun notificationAndSyncSectionsHaveIndependentSelections() {
        compose.setContent {
            MygesTheme {
                Surface(Modifier.safeDrawingPadding()) {
                    SettingsLayout { _, section ->
                        item { Text("section=$section") }
                    }
                }
            }
        }
        fun open(label: Int) = compose.onNodeWithText(context.getString(label)).performScrollTo().performClick()
        open(R.string.settings_alerts)
        open(R.string.settings_reminders_tab)
        compose.onNodeWithText("section=${R.string.settings_reminders_tab}").assertIsDisplayed()
        compose.onNodeWithContentDescription(context.getString(R.string.settings_categories)).performClick()
        open(R.string.settings_data)
        compose.onNodeWithText("section=${R.string.settings_calendar}").assertIsDisplayed()
        open(R.string.settings_refresh)
        compose.onNodeWithText("section=${R.string.settings_refresh}").assertIsDisplayed()
    }

    @Test
    fun darkAgendaPreferenceSurvivesCategoryNavigation() {
        var refreshes = 0
        compose.setContent {
            var settings by remember {
                mutableStateOf(
                    UserSettings(
                        null, NotificationPreferences(true, true, true, true, true), false,
                        themeMode = ThemeMode.Dark, lastSyncAt = null
                    )
                )
            }
            MygesTheme(darkTheme = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.safeDrawingPadding().widthIn(max = 600.dp)) {
                        SettingsLayout(settings) { category, section ->
                            if (category == SettingsCategory.Studies) {
                                studiesPreferences(section, settings, {}, {}, {}, onRefreshDirectory = { refreshes++ }) { transform ->
                                    settings = settings.copy(display = transform(settings.display))
                                }
                            }
                        }
                    }
                }
            }
        }
        val studies = compose.onNodeWithText(context.getString(R.string.settings_studies))
        studies.performClick()
        val month = compose.onNodeWithText(context.getString(R.string.agenda_mode_month))
        month.performScrollTo().performClick()
        month.assertIsSelected()
        capture("settings-agenda-dark")
        compose.onNodeWithText(context.getString(R.string.grades_title)).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_hide_grades)).performClick().assertIsOn()
        compose.onNodeWithText(context.getString(R.string.settings_hide_gpa)).performScrollTo().performClick().assertIsOn()
        capture("grades-options")
        month.assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.projects_title)).performClick()
        compose.onNodeWithText(context.getString(R.string.settings_large_project_text)).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.project_member_photos)).performScrollTo().assertIsOff()
            .performClick().assertIsOn()
        capture("settings-members")
        compose.runOnIdle { assertEquals(1, refreshes) }
        compose.onNodeWithText(context.getString(R.string.project_member_photos)).performClick().assertIsOff()
        compose.runOnIdle { assertEquals(1, refreshes) }
        compose.onNodeWithText(context.getString(R.string.settings_compact_assignments)).performScrollTo().performClick().assertIsOn()
        compose.onNodeWithText(context.getString(R.string.agenda_title)).performClick()
        month.assertIsSelected()
        compose.onNodeWithContentDescription(context.getString(R.string.settings_categories)).performClick()
        capture("settings-dark")
        studies.performClick()
        month.performScrollTo().assertIsSelected()
    }

    @OptIn(ExperimentalTestApi::class)
    private fun capture(name: String, dialog: Boolean = false, tagged: Boolean = false) {
        if (InstrumentationRegistry.getArguments().getString("screenshots") != "true") return
        compose.mainClock.advanceTimeBy(500)
        compose.waitForIdle()
        val node = when {
            name == "groups" -> compose.onNode(isDialog() and hasAnyDescendant(hasText(context.getString(R.string.projects_groups_title))))
            dialog -> compose.onNode(isDialog())
            tagged -> compose.onNodeWithTag(name)
            else -> compose.onRoot()
        }
        val bitmap = node.captureToImage().asAndroidBitmap()
        File(context.externalCacheDir, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
        bitmap.recycle()
    }
}
