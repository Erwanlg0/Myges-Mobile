package com.elg.studly.adapters.primary.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class GradeSimulationTest {
    @Test
    fun deletingAnEarlierSimulationKeepsLaterValuesAndOtherCourses() {
        val scores = mapOf("a-cc-sim-0" to 11.0, "a-cc-sim-2" to 18.0, "b-cc-sim-0" to 15.0, "a-exam" to 14.0)
        assertEquals(
            mapOf("a-cc-sim-1" to 18.0, "b-cc-sim-0" to 15.0, "a-exam" to 14.0),
            scores.removeSimulatedCc("a", "a-cc-sim-0", 3)
        )
        assertEquals(scores - "a-cc-sim-2", scores.removeSimulatedCc("a", "a-cc-sim-2", 3))
    }
}
