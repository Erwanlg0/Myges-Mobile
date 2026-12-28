package com.elg.studly.adapters.primary.widget

import com.elg.studly.application.ports.StudentDataRepository
import com.elg.studly.domain.model.Absence
import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.DashboardSummary
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.NewsItem
import com.elg.studly.domain.model.Project
import com.elg.studly.domain.model.ProjectStep
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class WidgetDataTest {
    private val subscriptions = mutableListOf<String>()
    private val start = Instant.parse("2099-01-03T08:00:00Z")
    private val event = AgendaEvent(
        "1", "Kotlin", start, start.plusSeconds(3600), "101", null, null, null, null
    )
    private val project = Project(
        "1", "Demo", null, null, null, start.plusSeconds(86400),
        listOf(ProjectStep("1", "Past", Instant.EPOCH, null), ProjectStep("2", "Next", start, null)), 0
    )
    private val dashboard = DashboardSummary(null, event, emptyList(), emptyList(), listOf(project), null)
    private val grade = Grade("1", "Kotlin", "", 15.0, 20.0, 1.0, null, null, "2025 S10")
    private val absence = Absence("1", "Kotlin", start, start.plusSeconds(3600), false, null, null, "2026 S1")
    private val repository = mockk<StudentDataRepository> {
        every { observeDashboard() } returns counted("dashboard", dashboard)
        every { observeGrades() } returns counted(
            "grades", listOf(grade.copy(id = "2", period = "2025 S9", value = 5.0), grade)
        )
        every { observeAbsences() } returns counted(
            "absences",
            listOf(absence.copy(id = "2", period = "2025 S10"), absence, absence.copy(id = "3", justified = true))
        )
        every { observeNews() } returns counted(
            "news", listOf(NewsItem("1", "Latest", null, start), NewsItem("2", "Undated", null, null))
        )
    }

    private fun <T> counted(name: String, value: T) = flow {
        subscriptions.add(name)
        emit(value)
        error("Only the first emission is needed")
    }

    private fun date(pattern: String) = start.atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))

    @Test
    fun widgetsSubscribeOnlyToRequiredSources() = runTest {
        val sources = mapOf(
            NextCourseWidget::class.java to listOf("dashboard"),
            AverageWidget::class.java to listOf("grades"),
            DeadlineWidget::class.java to listOf("dashboard"),
            AbsencesWidget::class.java to listOf("absences"),
            NewsWidget::class.java to listOf("news"),
            SummaryWidget::class.java to listOf("dashboard", "grades")
        )
        repeat(sources.size) { WidgetData.load(repository, null) }
        assertEquals(24, subscriptions.size)
        val actual = sources.keys.associateWith { provider ->
            subscriptions.clear()
            WidgetData.load(repository, provider)
            subscriptions.toList()
        }
        assertEquals(sources, actual)
        assertEquals(7, actual.values.sumOf { it.size })
    }

    @Test
    fun targetedLoadsKeepTheDisplayedValuesOfTheFullSnapshot() = runTest {
        val course = WidgetData.EMPTY.copy(
            nextCourseTitle = "Kotlin", nextCourseWhen = date("EEE dd/MM HH:mm"), nextCourseRoom = "101"
        )
        val average = WidgetData.EMPTY.copy(
            averageLabel = "2025 S10", averageValue = String.format(Locale.getDefault(), "%.2f", 15.0), gradedCount = 1
        )
        val deadline = WidgetData.EMPTY.copy(deadlineTitle = "Demo", deadlineWhen = date("dd/MM HH:mm"))
        val absences = WidgetData.EMPTY.copy(unjustifiedAbsences = 1)
        val news = WidgetData.EMPTY.copy(newsTitle = "Latest", newsWhen = date("dd/MM"))
        val summary = course.copy(
            averageLabel = average.averageLabel,
            averageValue = average.averageValue,
            gradedCount = average.gradedCount,
            deadlineTitle = deadline.deadlineTitle,
            deadlineWhen = deadline.deadlineWhen
        )
        val full = summary.copy(unjustifiedAbsences = 1, newsTitle = news.newsTitle, newsWhen = news.newsWhen)

        assertEquals(full, WidgetData.load(repository, null))
        assertEquals(listOf("dashboard", "grades", "absences", "news"), subscriptions)
        assertEquals(course, WidgetData.load(repository, NextCourseWidget::class.java))
        assertEquals(average, WidgetData.load(repository, AverageWidget::class.java))
        assertEquals(deadline, WidgetData.load(repository, DeadlineWidget::class.java))
        assertEquals(absences, WidgetData.load(repository, AbsencesWidget::class.java))
        assertEquals(news, WidgetData.load(repository, NewsWidget::class.java))
        assertEquals(summary, WidgetData.load(repository, SummaryWidget::class.java))
    }

    @Test
    fun emptyDataKeepsFallbackValues() = runTest {
        every { repository.observeDashboard() } returns counted(
            "dashboard", dashboard.copy(nextEvent = null, dueProjects = emptyList())
        )
        every { repository.observeGrades() } returns counted("grades", emptyList())
        every { repository.observeAbsences() } returns counted("absences", emptyList())
        every { repository.observeNews() } returns counted("news", emptyList())
        assertEquals(WidgetData.EMPTY, WidgetData.load(repository, SummaryWidget::class.java))
        assertEquals(WidgetData.EMPTY, WidgetData.load(repository, AbsencesWidget::class.java))
        assertEquals(WidgetData.EMPTY, WidgetData.load(repository, NewsWidget::class.java))
    }

    @Test(expected = IOException::class)
    fun requiredSourceFailureReachesProviderFallback() = runTest {
        every { repository.observeGrades() } returns flow { throw IOException() }
        WidgetData.load(repository, SummaryWidget::class.java)
    }
}
