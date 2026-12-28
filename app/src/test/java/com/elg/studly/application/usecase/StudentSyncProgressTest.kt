package com.elg.studly.application.usecase

import com.elg.studly.domain.model.AgendaEvent
import com.elg.studly.domain.model.Grade
import com.elg.studly.domain.model.StudentProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class StudentSyncProgressTest {
    @Test
    fun dashboardOrdersTiesByDescendingIdAndKeepsUndatedGradesLast() {
        val grade = Grade("z", "Algo", "Quiz", 12.0, 20.0, null, null, null, "S1")
        val dated = grade.copy(id = "a", date = LocalDate.of(2026, 9, 1))
        val grades = listOf(grade, dated, dated.copy(id = "b"), grade.copy(id = "x"), dated.copy(id = "c", value = null))

        assertEquals(listOf("b", "a", "z"), grades.latestDashboardGrades().map { it.id })
    }

    @Test
    fun previewShowsTheThreeLatestAssessmentsWithoutCourseAverages() {
        val progress = StudentSyncProgress()
        val date = LocalDate.of(2026, 3, 16)
        val course = Grade("math", "Maths", "", 14.0, 20.0, 1.0, null, date, "S1")
        val cc = course.copy(id = "math-cc-0", subject = "CC1", value = 12.0, date = date.minusDays(2))
        val exam = course.copy(id = "math-exam", subject = "Examen", value = 16.0)
        val quiz = course.copy(id = "quiz", subject = "Quiz", value = 0.0, date = date.minusDays(1))
        val older = course.copy(id = "old", subject = "Projet", date = date.minusDays(3))

        progress.start(firstSync = true)
        progress.showGrades(listOf(course, older, cc, exam, quiz))

        assertEquals(listOf(exam, quiz, cc), progress.preview.value?.latestGrades)
    }

    @Test
    fun dashboardOmitsAverageOnlyCoursesAndKeepsStandaloneScoresWithoutLabels() {
        val average = Grade("math", "Maths", "", 13.5, 20.0, null, 13.5, null, "S1")
        val score = Grade("algo", "Algo", "", 12.0, 20.0, null, null, null, "S1")
        val scoreWithAverage = score.copy(average = 14.0)

        assertEquals(emptyList<Grade>(), listOf(average).latestDashboardGrades())
        assertEquals(listOf(score), listOf(average, score).latestDashboardGrades())
        assertEquals(listOf(scoreWithAverage), listOf(scoreWithAverage).latestDashboardGrades())
    }

    @Test
    fun agendaCanArriveBeforeProfileAndIsClearedBetweenSessions() {
        val progress = StudentSyncProgress()
        val now = Instant.parse("2026-03-16T08:30:00Z")
        val upcoming = AgendaEvent("first", "Maths", now, now.plusSeconds(60), null, null, null, null, null)
        val later = upcoming.copy(id = "later", startsAt = now.plusSeconds(30))
        val past = upcoming.copy(id = "past", startsAt = now.minusSeconds(60), endsAt = now)
        val profile = StudentProfile("abc", "Alice", null, null, null, null, null)

        progress.start(firstSync = true)
        progress.showAgenda(listOf(later, past, upcoming), now)
        assertEquals(upcoming, progress.preview.value?.nextEvent)
        progress.showProfile(profile)
        assertEquals(profile, progress.preview.value?.profile)
        assertEquals(upcoming, progress.preview.value?.nextEvent)

        progress.finish()
        progress.start(firstSync = false)
        progress.showProfile(profile)
        progress.showAgenda(listOf(upcoming), now)
        assertNull(progress.preview.value)
        assertEquals(SyncPhase.Updating, progress.phase.value)
    }
}
