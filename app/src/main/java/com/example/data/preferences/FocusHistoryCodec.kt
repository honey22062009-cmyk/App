package com.example.data.preferences

import java.nio.charset.StandardCharsets
import java.util.Base64

/** Small, version-tolerant codec for the local focus journal and recent task list. */
internal object FocusHistoryCodec {
    fun parseRecentTasks(value: String): List<String> =
        value.split(",").mapNotNull { encoded ->
            if (encoded.isBlank()) return@mapNotNull null
            runCatching {
                String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8)
            }.getOrNull()?.trim()?.takeIf { it.isNotBlank() }
        }.distinctBy { it.lowercase() }.take(8)

    fun encodeRecentTasks(tasks: List<String>): String =
        tasks.map { it.trim().take(100) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .take(8)
            .joinToString(",") {
                Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray(StandardCharsets.UTF_8))
            }

    fun parseHistory(value: String): List<FocusHistoryRecord> =
        value.split(";").mapNotNull { raw ->
            val parts = raw.split("|", limit = 6)
            if (parts.size != 6) return@mapNotNull null
            val start = parts[0].toLongOrNull()?.takeIf { it > 0L } ?: return@mapNotNull null
            val planned = parts[1].toIntOrNull()?.takeIf { it in 1..120 } ?: return@mapNotNull null
            val actual = parts[2].toIntOrNull()?.takeIf { it in 0..planned } ?: return@mapNotNull null
            val completed = parts[3] == "1"
            if (parts[3] != "0" && parts[3] != "1") return@mapNotNull null
            val category = runCatching {
                String(Base64.getUrlDecoder().decode(parts[4]), StandardCharsets.UTF_8)
            }.getOrDefault("Study").take(40)
            val task = runCatching {
                String(Base64.getUrlDecoder().decode(parts[5]), StandardCharsets.UTF_8)
            }.getOrDefault("").take(100)
            FocusHistoryRecord(start, planned, actual, completed, category.ifBlank { "Study" }, task)
        }.takeLast(180)

    fun encodeHistory(records: List<FocusHistoryRecord>): String =
        records.takeLast(180).joinToString(";") { record ->
            val category = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(record.category.toByteArray(StandardCharsets.UTF_8))
            val task = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(record.task.toByteArray(StandardCharsets.UTF_8))
            "${record.startedAtMillis}|${record.plannedMinutes}|${record.actualMinutes}|${if (record.completed) 1 else 0}|$category|$task"
        }
}
