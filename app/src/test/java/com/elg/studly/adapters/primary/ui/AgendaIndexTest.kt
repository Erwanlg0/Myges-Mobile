package com.elg.studly.adapters.primary.ui

import com.elg.studly.domain.model.AgendaEvent
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class AgendaIndexTest {
    @Test
    fun groupsByLocalStartDayAndRetainsOrderAcrossMidnight() {
        val start = Instant.parse("2026-03-28T23:30:00Z")
        val first = AgendaEvent("a", "TD", start, start.plusSeconds(3600), null, null, null, null, null)
        val second = first.copy(id = "b", startsAt = start.plusSeconds(1800))
        val events = listOf(first, second)
        val sunday = LocalDate.of(2026, 3, 29)

        assertEquals(mapOf(sunday to events), events.byStartDate(ZoneId.of("Europe/Paris")))
        assertEquals(listOf(second), events.byStartDate(ZoneOffset.UTC)[sunday])
        assertEquals(emptyMap<LocalDate, List<AgendaEvent>>(), emptyList<AgendaEvent>().byStartDate(ZoneOffset.UTC))
    }
}
