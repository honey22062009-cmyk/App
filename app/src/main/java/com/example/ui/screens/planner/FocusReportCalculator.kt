package com.example.ui.screens.planner

import com.example.data.preferences.FocusHistoryRecord
import java.time.LocalDate
import java.time.ZoneId

/** Counts completed focus sessions whose start instant falls inside a local calendar-date range. */
internal object FocusReportCalculator {
    fun countCompletedSessions(
        records: List<FocusHistoryRecord>,
        startDateInclusive: LocalDate,
        endDateExclusive: LocalDate,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Int {
        require(!endDateExclusive.isBefore(startDateInclusive)) {
            "The end date must not be before the start date."
        }

        val startMillis = startDateInclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()
        val endMillis = endDateExclusive.atStartOfDay(zoneId).toInstant().toEpochMilli()

        return records.count { record ->
            record.completed &&
                record.startedAtMillis >= startMillis &&
                record.startedAtMillis < endMillis
        }
    }
}
