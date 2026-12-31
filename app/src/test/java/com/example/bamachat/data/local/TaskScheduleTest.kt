package com.example.bamachat.data.local

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class TaskScheduleTest {
    private val high = ChatTaskEntity("a", "guest:g", "A", 0, priority = 2, dueDay = 30)
    private val early = high.copy(priority = 0, dueDay = 10)
    private val undated = high.copy(dueDay = null)

    @Test fun eitherOrderBreaksTiesAndPlacesMissingDatesLast() {
        val tasks = listOf(undated, early, high)
        assertEquals(listOf(high, undated, early), tasks.sortedWith(taskOrder(false)))
        assertEquals(listOf(early, high, undated), tasks.sortedWith(taskOrder(true)))
    }

    @Test fun onlyOpenTasksAfterTheirDueDayAreOverdue() {
        assertFalse(high.overdue(30))
        assertTrue(high.overdue(31))
        assertFalse(high.copy(done = true).overdue(31))
        assertFalse(undated.overdue(31))
    }

    @Test fun nonexistentLocalTimeMovesForwardThroughDstGap() {
        val day = LocalDate.of(2026, 3, 29).toEpochDay()
        val instant = reminderTime(day, 150, ZoneId.of("Europe/Berlin"))
        assertEquals(Instant.parse("2026-03-29T01:30:00Z").toEpochMilli(), instant)
    }
}
