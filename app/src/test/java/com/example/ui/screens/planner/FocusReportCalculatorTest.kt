package com.example.ui.screens.planner

import com.example.data.preferences.FocusHistoryRecord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class FocusReportCalculatorTest {
    @Test
    fun countsOnlyCompletedSessionsInsideTheLocalWeekRange() {
        val zone = ZoneId.of("UTC")
        val records = listOf(
            record("2026-12-27T23:59:59Z", completed = true),
            record("2026-12-28T00:00:00Z", completed = true),
            record("2026-12-30T12:00:00Z", completed = false),
            record("2026-12-31T23:59:59Z", completed = true),
            record("2027-01-01T00:00:00Z", completed = true)
        )

        val result = FocusReportCalculator.countCompletedSessions(
            records = records,
            startDateInclusive = LocalDate.parse("2026-12-28"),
            endDateExclusive = LocalDate.parse("2027-01-01"),
            zoneId = zone
        )

        assertEquals(2, result)
    }

    @Test
    fun emptyDateRangeCountsNoSessions() {
        val result = FocusReportCalculator.countCompletedSessions(
            records = listOf(record("2026-12-29T12:00:00Z", completed = true)),
            startDateInclusive = LocalDate.parse("2026-12-29"),
            endDateExclusive = LocalDate.parse("2026-12-29"),
            zoneId = ZoneId.of("UTC")
        )

        assertEquals(0, result)
    }

    private fun record(timestamp: String, completed: Boolean) = FocusHistoryRecord(
        startedAtMillis = java.time.Instant.parse(timestamp).toEpochMilli(),
        plannedMinutes = 25,
        actualMinutes = 25,
        completed = completed,
        category = "Study",
        task = "Revision"
    )
}
