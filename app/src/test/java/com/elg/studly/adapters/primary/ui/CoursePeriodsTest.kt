package com.elg.studly.adapters.primary.ui

import com.elg.studly.domain.model.Course
import org.junit.Assert.assertEquals
import org.junit.Test

class CoursePeriodsTest {
    private val course = Course("1", "Algo", null, "2026", "Semestre 1", null, 0)
    private val courses = listOf(
        course,
        course.copy(id = "2"),
        course.copy(id = "3", year = "2025", period = "Semestre 3"),
        course.copy(id = "4", period = " ")
    )

    @Test
    fun onlyOffersPeriodsWithCoursesInTheSelectedYear() {
        assertEquals(listOf("Semestre 1"), courses.coursePeriods("2026"))
        assertEquals(listOf("Semestre 3"), courses.coursePeriods("2025"))
        assertEquals(emptyList<String>(), courses.coursePeriods("2024"))
    }

    @Test
    fun allYearsCombinesDistinctNonBlankPeriodsInDescendingOrder() {
        assertEquals(listOf("Semestre 3", "Semestre 1"), courses.coursePeriods(null))
    }
}
