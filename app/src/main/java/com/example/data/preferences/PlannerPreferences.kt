package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

private val Context.plannerDataStore: DataStore<Preferences> by preferencesDataStore(name = "strict_blocker_planner")

data class PlannerTask(
    val id: String,
    val title: String,
    val priority: Int,
    val createdAtMillis: Long,
    val dueAtMillis: Long = 0L,
    val completedAtMillis: Long = 0L
) {
    val isCompleted: Boolean get() = completedAtMillis > 0L
}

data class TimetableEntry(
    val id: String,
    val title: String,
    val dayOfWeek: Int,
    val startMinuteOfDay: Int,
    val durationMinutes: Int,
    val category: String
)

data class PlannerSnapshot(
    val tasks: List<PlannerTask> = emptyList(),
    val timetable: List<TimetableEntry> = emptyList()
)

class PlannerPreferences(context: Context) {
    private val store = context.applicationContext.plannerDataStore

    private object Keys {
        val TASKS = stringPreferencesKey("planner_tasks_v1")
        val TIMETABLE = stringPreferencesKey("weekly_timetable_v1")
    }

    val snapshotFlow: Flow<PlannerSnapshot> = store.data.map { preferences ->
        PlannerSnapshot(
            tasks = PlannerCodec.decodeTasks(preferences[Keys.TASKS].orEmpty()),
            timetable = PlannerCodec.decodeTimetable(preferences[Keys.TIMETABLE].orEmpty())
        )
    }

    suspend fun addTask(title: String, priority: Int = 2, dueAtMillis: Long = 0L) {
        val cleanTitle = title.trim().take(120)
        if (cleanTitle.isBlank()) return
        store.edit { preferences ->
            val current = PlannerCodec.decodeTasks(preferences[Keys.TASKS].orEmpty())
            val task = PlannerTask(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                priority = priority.coerceIn(1, 3),
                createdAtMillis = System.currentTimeMillis(),
                dueAtMillis = dueAtMillis.coerceAtLeast(0L)
            )
            preferences[Keys.TASKS] = PlannerCodec.encodeTasks((current + task).takeLast(300))
        }
    }

    suspend fun setTaskCompleted(taskId: String, completed: Boolean) {
        store.edit { preferences ->
            val now = System.currentTimeMillis()
            val tasks = PlannerCodec.decodeTasks(preferences[Keys.TASKS].orEmpty()).map { task ->
                if (task.id == taskId) task.copy(completedAtMillis = if (completed) now else 0L) else task
            }
            preferences[Keys.TASKS] = PlannerCodec.encodeTasks(tasks)
        }
    }

    suspend fun deleteTask(taskId: String) {
        store.edit { preferences ->
            val tasks = PlannerCodec.decodeTasks(preferences[Keys.TASKS].orEmpty()).filterNot { it.id == taskId }
            preferences[Keys.TASKS] = PlannerCodec.encodeTasks(tasks)
        }
    }

    suspend fun addTimetableEntry(
        title: String,
        dayOfWeek: Int,
        startMinuteOfDay: Int,
        durationMinutes: Int,
        category: String = "Study"
    ) {
        val cleanTitle = title.trim().take(80)
        if (cleanTitle.isBlank()) return
        store.edit { preferences ->
            val current = PlannerCodec.decodeTimetable(preferences[Keys.TIMETABLE].orEmpty())
            val entry = TimetableEntry(
                id = UUID.randomUUID().toString(),
                title = cleanTitle,
                dayOfWeek = dayOfWeek.coerceIn(1, 7),
                startMinuteOfDay = startMinuteOfDay.coerceIn(0, 1439),
                durationMinutes = durationMinutes.coerceIn(5, 720),
                category = category.trim().take(40).ifBlank { "Study" }
            )
            preferences[Keys.TIMETABLE] = PlannerCodec.encodeTimetable((current + entry).takeLast(300))
        }
    }

    suspend fun deleteTimetableEntry(entryId: String) {
        store.edit { preferences ->
            val current = PlannerCodec.decodeTimetable(preferences[Keys.TIMETABLE].orEmpty())
                .filterNot { it.id == entryId }
            preferences[Keys.TIMETABLE] = PlannerCodec.encodeTimetable(current)
        }
    }
}

internal object PlannerCodec {
    fun decodeTasks(raw: String): List<PlannerTask> = runCatching {
        val json = JSONArray(raw)
        buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = item.optString("title").trim().take(120).takeIf { it.isNotBlank() } ?: continue
                val created = item.optLong("createdAtMillis", 0L).takeIf { it > 0L } ?: continue
                add(
                    PlannerTask(
                        id = id,
                        title = title,
                        priority = item.optInt("priority", 2).coerceIn(1, 3),
                        createdAtMillis = created,
                        dueAtMillis = item.optLong("dueAtMillis", 0L).coerceAtLeast(0L),
                        completedAtMillis = item.optLong("completedAtMillis", 0L).coerceAtLeast(0L)
                    )
                )
            }
        }.takeLast(300)
    }.getOrDefault(emptyList())

    fun encodeTasks(tasks: List<PlannerTask>): String = JSONArray().apply {
        tasks.takeLast(300).forEach { task ->
            put(
                JSONObject()
                    .put("id", task.id)
                    .put("title", task.title.take(120))
                    .put("priority", task.priority.coerceIn(1, 3))
                    .put("createdAtMillis", task.createdAtMillis.coerceAtLeast(0L))
                    .put("dueAtMillis", task.dueAtMillis.coerceAtLeast(0L))
                    .put("completedAtMillis", task.completedAtMillis.coerceAtLeast(0L))
            )
        }
    }.toString()

    fun decodeTimetable(raw: String): List<TimetableEntry> = runCatching {
        val json = JSONArray(raw)
        buildList {
            for (index in 0 until json.length()) {
                val item = json.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val title = item.optString("title").trim().take(80).takeIf { it.isNotBlank() } ?: continue
                val day = item.optInt("dayOfWeek", 1)
                val start = item.optInt("startMinuteOfDay", 0)
                val duration = item.optInt("durationMinutes", 25)
                if (day !in 1..7 || start !in 0..1439 || duration !in 5..720) continue
                add(
                    TimetableEntry(
                        id = id,
                        title = title,
                        dayOfWeek = day,
                        startMinuteOfDay = start,
                        durationMinutes = duration,
                        category = item.optString("category", "Study").take(40).ifBlank { "Study" }
                    )
                )
            }
        }.takeLast(300)
    }.getOrDefault(emptyList())

    fun encodeTimetable(entries: List<TimetableEntry>): String = JSONArray().apply {
        entries.takeLast(300).forEach { entry ->
            put(
                JSONObject()
                    .put("id", entry.id)
                    .put("title", entry.title.take(80))
                    .put("dayOfWeek", entry.dayOfWeek.coerceIn(1, 7))
                    .put("startMinuteOfDay", entry.startMinuteOfDay.coerceIn(0, 1439))
                    .put("durationMinutes", entry.durationMinutes.coerceIn(5, 720))
                    .put("category", entry.category.take(40))
            )
        }
    }.toString()
}
