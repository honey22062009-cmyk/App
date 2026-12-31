package com.example.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PlannerCodecTest {
    @Test
    fun taskRecordsRoundTripWithUnicodeAndNewlines() {
        val tasks = listOf(
            PlannerTask(
                id = "task-1",
                title = "Revise Biology 🧬\nCell cycle",
                priority = 3,
                createdAtMillis = 1_735_689_600_000L,
                dueAtMillis = 1_735_700_000_000L,
                completedAtMillis = 1_735_690_000_000L
            )
        )

        assertEquals(tasks, PlannerCodec.decodeTasks(PlannerCodec.encodeTasks(tasks)))
    }

    @Test
    fun malformedTaskRowsAreSkippedAndLimitsAreApplied() {
        val raw = """[{"id":"ok","title":"Valid task","priority":8,"createdAtMillis":1234},{"id":"","title":"Missing identity","createdAtMillis":1234},{"id":"bad-date","title":"Bad date","createdAtMillis":-1}]"""
        val parsed = PlannerCodec.decodeTasks(raw)

        assertEquals(1, parsed.size)
        assertEquals(3, parsed.single().priority)
        assertEquals("Valid task", parsed.single().title)
    }

    @Test
    fun timetableRoundTripsAndRejectsInvalidClockValues() {
        val entries = listOf(
            TimetableEntry(
                id = "slot-1",
                title = "NEET revision",
                dayOfWeek = 2,
                startMinuteOfDay = 17 * 60 + 30,
                durationMinutes = 90,
                category = "Study"
            )
        )

        assertEquals(entries, PlannerCodec.decodeTimetable(PlannerCodec.encodeTimetable(entries)))
        assertTrue(PlannerCodec.decodeTimetable("""[{"id":"bad","title":"Invalid","dayOfWeek":9,"startMinuteOfDay":1500,"durationMinutes":0}]""").isEmpty())
    }

    @Test
    fun corruptedJsonReturnsEmptyCollectionsWithoutCrashing() {
        assertTrue(PlannerCodec.decodeTasks("not-json").isEmpty())
        assertTrue(PlannerCodec.decodeTimetable("{broken").isEmpty())
    }
}
