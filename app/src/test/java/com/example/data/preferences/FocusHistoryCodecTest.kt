package com.example.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusHistoryCodecTest {
    @Test
    fun sessionHistoryRoundTripsUnicodeAndDelimiterCharacters() {
        val records = listOf(
            FocusHistoryRecord(
                startedAtMillis = 1_735_689_600_000L,
                plannedMinutes = 50,
                actualMinutes = 42,
                completed = false,
                category = "Revision | Biology",
                task = "Cell structure, notes; chapter 2 🧬"
            ),
            FocusHistoryRecord(
                startedAtMillis = 1_735_693_200_000L,
                plannedMinutes = 25,
                actualMinutes = 25,
                completed = true,
                category = "Study",
                task = "Human Physiology"
            )
        )

        assertEquals(records, FocusHistoryCodec.parseHistory(FocusHistoryCodec.encodeHistory(records)))
    }

    @Test
    fun recentTasksAreUniqueAndLimitedToEight() {
        val tasks = (1..10).map { "Chapter $it" } + "chapter 1"
        val parsed = FocusHistoryCodec.parseRecentTasks(FocusHistoryCodec.encodeRecentTasks(tasks))

        assertEquals(8, parsed.size)
        assertEquals("Chapter 1", parsed.first())
        assertEquals(1, parsed.count { it.equals("Chapter 1", ignoreCase = true) })
    }

    @Test
    fun malformedHistoryEntriesAreSkipped() {
        val encoded = FocusHistoryCodec.encodeHistory(
            listOf(FocusHistoryRecord(1_735_689_600_000L, 25, 25, true, "Study", "Chapter 1"))
        )
        val parsed = FocusHistoryCodec.parseHistory("$encoded;not-a-valid-record")

        assertEquals(1, parsed.size)
        assertTrue(parsed.single().completed)
    }
}
