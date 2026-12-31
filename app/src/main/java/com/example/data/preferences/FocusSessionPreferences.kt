package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDate
import java.util.Base64

private val Context.focusDataStore: DataStore<Preferences> by preferencesDataStore(name = "strict_blocker_focus")

data class FocusHistoryRecord(
    val startedAtMillis: Long,
    val plannedMinutes: Int,
    val actualMinutes: Int,
    val completed: Boolean,
    val category: String,
    val task: String
)

data class FocusSessionSnapshot(
    val selectedMinutes: Int = 25,
    val endAtMillis: Long = 0L,
    val pausedRemainingMillis: Long = 0L,
    val completedSessions: Int = 0,
    val totalFocusMinutes: Int = 0,
    val currentStreak: Int = 0,
    val bestStreak: Int = 0,
    val lastCompletionDay: Long = -1L,
    val dailyFocusMinutes: List<Int> = List(7) { 0 },
    val weeklyFocusMinutes: Int = 0,
    val selectedTask: String = "",
    val activityCategory: String = "Study",
    val breakMinutes: Int = 5,
    val autoBreakEnabled: Boolean = false,
    val timerStage: String = "FOCUS",
    val recentTasks: List<String> = emptyList(),
    val historyRecords: List<FocusHistoryRecord> = emptyList(),
    val dailyFocusHistory: Map<Long, Int> = emptyMap()
) {
    val isRunning: Boolean get() = endAtMillis > 0L
    val isPaused: Boolean get() = !isRunning && pausedRemainingMillis > 0L
}

class FocusSessionPreferences(private val context: Context) {
    private object Keys {
        val SELECTED_MINUTES = intPreferencesKey("selected_minutes")
        val END_AT = longPreferencesKey("end_at_millis")
        val PAUSED_REMAINING = longPreferencesKey("paused_remaining_millis")
        val COMPLETED_SESSIONS = intPreferencesKey("completed_sessions")
        val TOTAL_FOCUS_MINUTES = intPreferencesKey("total_focus_minutes")
        val CURRENT_STREAK = intPreferencesKey("current_streak")
        val BEST_STREAK = intPreferencesKey("best_streak")
        val LAST_COMPLETION_DAY = longPreferencesKey("last_completion_day")
        val DAILY_FOCUS_MINUTES = stringPreferencesKey("daily_focus_minutes")
        val SELECTED_TASK = stringPreferencesKey("selected_task")
        val ACTIVITY_CATEGORY = stringPreferencesKey("activity_category")
        val BREAK_MINUTES = intPreferencesKey("break_minutes")
        val AUTO_BREAK_ENABLED = androidx.datastore.preferences.core.booleanPreferencesKey("auto_break_enabled")
        val TIMER_STAGE = stringPreferencesKey("timer_stage")
        val SESSION_STARTED_AT = longPreferencesKey("session_started_at")
        val RECENT_TASKS = stringPreferencesKey("recent_tasks")
        val SESSION_HISTORY = stringPreferencesKey("session_history")
    }

    val snapshotFlow: Flow<FocusSessionSnapshot> = context.focusDataStore.data.map { p ->
        val dailyTotals = FocusProgress.parseDailyFocusMinutes(p[Keys.DAILY_FOCUS_MINUTES] ?: "")
        val weeklyTotals = FocusProgress.weeklyTotals(dailyTotals, LocalDate.now().toEpochDay())
        FocusSessionSnapshot(
            selectedMinutes = (p[Keys.SELECTED_MINUTES] ?: 25).coerceIn(5, 120),
            endAtMillis = p[Keys.END_AT] ?: 0L,
            pausedRemainingMillis = p[Keys.PAUSED_REMAINING] ?: 0L,
            completedSessions = p[Keys.COMPLETED_SESSIONS] ?: 0,
            totalFocusMinutes = p[Keys.TOTAL_FOCUS_MINUTES] ?: 0,
            currentStreak = p[Keys.CURRENT_STREAK] ?: 0,
            bestStreak = p[Keys.BEST_STREAK] ?: 0,
            lastCompletionDay = p[Keys.LAST_COMPLETION_DAY] ?: -1L,
            dailyFocusMinutes = weeklyTotals,
            weeklyFocusMinutes = weeklyTotals.sum(),
            selectedTask = p[Keys.SELECTED_TASK] ?: "",
            activityCategory = p[Keys.ACTIVITY_CATEGORY] ?: "Study",
            breakMinutes = (p[Keys.BREAK_MINUTES] ?: 5).coerceIn(1, 30),
            autoBreakEnabled = p[Keys.AUTO_BREAK_ENABLED] ?: false,
            timerStage = p[Keys.TIMER_STAGE]?.takeIf { it == "FOCUS" || it == "BREAK" } ?: "FOCUS",
            recentTasks = parseRecentTasks(p[Keys.RECENT_TASKS] ?: ""),
            historyRecords = parseHistory(p[Keys.SESSION_HISTORY] ?: ""),
            dailyFocusHistory = dailyTotals
        )
    }

    /** Imports the legacy app's encoded focus history into the current local summary. */
    suspend fun importLegacyRecords(records: Set<String>) {
        if (records.isEmpty()) return
        data class LegacySession(
            val startedAt: Long,
            val plannedSeconds: Int,
            val actualSeconds: Int,
            val completed: Boolean,
            val activity: String,
            val task: String
        )

        val decoder = Base64.getUrlDecoder()
        val parsed = records.mapNotNull { raw ->
            runCatching {
                val parts = raw.split("|", limit = 7)
                require(parts.size == 7)
                val startedAt = parts[1].toLong().takeIf { it > 0L } ?: return@runCatching null
                val planned = parts[2].toInt().coerceIn(0, 10_800)
                val actual = parts[3].toInt().coerceIn(0, planned)
                val completed = parts[4] == "1" && actual >= planned
                val activity = runCatching {
                    String(decoder.decode(parts[5]), StandardCharsets.UTF_8)
                }.getOrDefault("Study")
                val task = runCatching {
                    String(decoder.decode(parts[6]), StandardCharsets.UTF_8)
                }.getOrDefault("")
                LegacySession(startedAt, planned, actual, completed, activity, task)
            }.getOrNull()
        }.sortedBy { it.startedAt }

        if (parsed.isEmpty()) return
        val zone = ZoneId.systemDefault()
        val dailyTotals = mutableMapOf<Long, Int>()
        parsed.forEach { session ->
            val day = Instant.ofEpochMilli(session.startedAt).atZone(zone).toLocalDate().toEpochDay()
            val minutes = ((session.actualSeconds + 30) / 60).coerceAtLeast(0)
            dailyTotals[day] = (dailyTotals[day] ?: 0) + minutes
        }
        val completedDays = parsed.filter { it.completed }
            .map { Instant.ofEpochMilli(it.startedAt).atZone(zone).toLocalDate().toEpochDay() }
            .distinct()
            .sorted()
        var streak = 0
        var bestStreak = 0
        var previousDay = -1L
        completedDays.forEach { day ->
            streak = FocusProgress.nextStreak(previousDay, day, streak)
            bestStreak = maxOf(bestStreak, streak)
            previousDay = day
        }
        val today = LocalDate.now().toEpochDay()
        val currentStreak = if (previousDay >= today - 1L) streak else 0
        val last = parsed.last()
        val category = last.activity.takeIf { it in setOf("Study", "Revision", "Practice", "Reading", "Planning") } ?: "Study"
        val selectedMinutes = ((last.plannedSeconds + 59) / 60).coerceIn(5, 120)
        val totalMinutes = dailyTotals.values.sum()

        context.focusDataStore.edit { p ->
            p[Keys.SELECTED_MINUTES] = selectedMinutes
            p[Keys.COMPLETED_SESSIONS] = completedDays.size
            p[Keys.TOTAL_FOCUS_MINUTES] = totalMinutes
            p[Keys.CURRENT_STREAK] = currentStreak
            p[Keys.BEST_STREAK] = bestStreak
            p[Keys.LAST_COMPLETION_DAY] = previousDay
            p[Keys.DAILY_FOCUS_MINUTES] = FocusProgress.encodeDailyFocusMinutes(dailyTotals, today)
            p[Keys.SELECTED_TASK] = last.task.take(100)
            p[Keys.ACTIVITY_CATEGORY] = category
            p[Keys.END_AT] = 0L
            p[Keys.PAUSED_REMAINING] = 0L
        }
    }

    suspend fun setSelectedTask(task: String) {
        context.focusDataStore.edit { p -> p[Keys.SELECTED_TASK] = task.trim().take(100) }
    }

    suspend fun setActivityCategory(category: String) {
        val safe = category.takeIf { it in setOf("Study", "Revision", "Practice", "Reading", "Planning") } ?: "Study"
        context.focusDataStore.edit { p -> p[Keys.ACTIVITY_CATEGORY] = safe }
    }

    suspend fun setBreakMinutes(minutes: Int) {
        context.focusDataStore.edit { p -> p[Keys.BREAK_MINUTES] = minutes.coerceIn(1, 30) }
    }

    suspend fun setAutoBreakEnabled(enabled: Boolean) {
        context.focusDataStore.edit { p -> p[Keys.AUTO_BREAK_ENABLED] = enabled }
    }

    suspend fun setRecentTask(task: String) {
        val clean = task.trim().take(100)
        if (clean.isBlank()) return
        context.focusDataStore.edit { p ->
            val recent = parseRecentTasks(p[Keys.RECENT_TASKS] ?: "")
                .filterNot { it.equals(clean, ignoreCase = true) }
                .toMutableList()
            recent.add(0, clean)
            p[Keys.RECENT_TASKS] = encodeRecentTasks(recent.take(8))
            p[Keys.SELECTED_TASK] = clean
        }
    }

    suspend fun setSelectedMinutes(minutes: Int) {
        context.focusDataStore.edit { p ->
            if ((p[Keys.END_AT] ?: 0L) == 0L && (p[Keys.PAUSED_REMAINING] ?: 0L) == 0L) {
                p[Keys.SELECTED_MINUTES] = minutes.coerceIn(5, 120)
            }
        }
    }

    suspend fun startSession(minutes: Int) {
        val duration = minutes.coerceIn(5, 120)
        val now = System.currentTimeMillis()
        context.focusDataStore.edit { p ->
            val task = (p[Keys.SELECTED_TASK] ?: "").trim().take(100)
            if (task.isNotBlank()) {
                val recent = parseRecentTasks(p[Keys.RECENT_TASKS] ?: "")
                    .filterNot { it.equals(task, ignoreCase = true) }
                    .toMutableList()
                recent.add(0, task)
                p[Keys.RECENT_TASKS] = encodeRecentTasks(recent.take(8))
            }
            p[Keys.SELECTED_MINUTES] = duration
            p[Keys.TIMER_STAGE] = "FOCUS"
            p[Keys.SESSION_STARTED_AT] = now
            p[Keys.END_AT] = now + duration * 60_000L
            p[Keys.PAUSED_REMAINING] = 0L
        }
    }

    suspend fun pauseSession(remainingMillis: Long) {
        context.focusDataStore.edit { p ->
            p[Keys.END_AT] = 0L
            p[Keys.PAUSED_REMAINING] = remainingMillis.coerceAtLeast(0L)
        }
    }

    suspend fun resumeSession() {
        val remaining = snapshotFlow.first().pausedRemainingMillis
        if (remaining <= 0L) return
        context.focusDataStore.edit { p ->
            p[Keys.END_AT] = System.currentTimeMillis() + remaining
            p[Keys.PAUSED_REMAINING] = 0L
        }
    }

    suspend fun stopSession() {
        val now = System.currentTimeMillis()
        context.focusDataStore.edit { p ->
            val stage = p[Keys.TIMER_STAGE] ?: "FOCUS"
            val endAt = p[Keys.END_AT] ?: 0L
            val paused = p[Keys.PAUSED_REMAINING] ?: 0L
            if (stage == "FOCUS" && (endAt > 0L || paused > 0L)) {
                val planned = (p[Keys.SELECTED_MINUTES] ?: 25).coerceIn(5, 120)
                val remaining = if (endAt > 0L) (endAt - now).coerceAtLeast(0L) else paused
                val elapsedMinutes = ((planned * 60_000L - remaining).coerceAtLeast(0L) / 60_000L).toInt()
                val startedAt = p[Keys.SESSION_STARTED_AT] ?: (now - elapsedMinutes * 60_000L)
                val record = FocusHistoryRecord(
                    startedAtMillis = startedAt,
                    plannedMinutes = planned,
                    actualMinutes = elapsedMinutes,
                    completed = false,
                    category = p[Keys.ACTIVITY_CATEGORY] ?: "Study",
                    task = p[Keys.SELECTED_TASK] ?: ""
                )
                val history = parseHistory(p[Keys.SESSION_HISTORY] ?: "")
                if (elapsedMinutes > 0) {
                    p[Keys.SESSION_HISTORY] = encodeHistory((history + record).takeLast(180))
                }
            }
            p[Keys.END_AT] = 0L
            p[Keys.PAUSED_REMAINING] = 0L
            p[Keys.TIMER_STAGE] = "FOCUS"
            p[Keys.SESSION_STARTED_AT] = 0L
        }
    }

    /** Completes a focus session or finishes its automatic break, exactly once. */
    suspend fun completeIfElapsed(): Boolean {
        var completedFocus = false
        val now = System.currentTimeMillis()
        val today = LocalDate.now().toEpochDay()
        context.focusDataStore.edit { p ->
            val endAt = p[Keys.END_AT] ?: 0L
            if (endAt > 0L && now >= endAt) {
                val stage = p[Keys.TIMER_STAGE] ?: "FOCUS"
                if (stage == "BREAK") {
                    p[Keys.END_AT] = 0L
                    p[Keys.PAUSED_REMAINING] = 0L
                    p[Keys.TIMER_STAGE] = "FOCUS"
                    p[Keys.SESSION_STARTED_AT] = 0L
                } else {
                    val minutes = (p[Keys.SELECTED_MINUTES] ?: 25).coerceIn(5, 120)
                    val sessions = p[Keys.COMPLETED_SESSIONS] ?: 0
                    val total = p[Keys.TOTAL_FOCUS_MINUTES] ?: 0
                    val previousDay = p[Keys.LAST_COMPLETION_DAY] ?: -1L
                    val oldStreak = p[Keys.CURRENT_STREAK] ?: 0
                    val nextStreak = FocusProgress.nextStreak(previousDay, today, oldStreak)
                    val bestStreak = maxOf(p[Keys.BEST_STREAK] ?: 0, nextStreak)
                    val dailyTotals = FocusProgress
                        .parseDailyFocusMinutes(p[Keys.DAILY_FOCUS_MINUTES] ?: "")
                        .toMutableMap()
                    dailyTotals[today] = (dailyTotals[today] ?: 0) + minutes
                    val startedAt = p[Keys.SESSION_STARTED_AT] ?: (now - minutes * 60_000L)
                    val record = FocusHistoryRecord(
                        startedAtMillis = startedAt,
                        plannedMinutes = minutes,
                        actualMinutes = minutes,
                        completed = true,
                        category = p[Keys.ACTIVITY_CATEGORY] ?: "Study",
                        task = p[Keys.SELECTED_TASK] ?: ""
                    )
                    val history = parseHistory(p[Keys.SESSION_HISTORY] ?: "")

                    p[Keys.COMPLETED_SESSIONS] = sessions + 1
                    p[Keys.TOTAL_FOCUS_MINUTES] = total + minutes
                    p[Keys.CURRENT_STREAK] = nextStreak
                    p[Keys.BEST_STREAK] = bestStreak
                    p[Keys.LAST_COMPLETION_DAY] = today
                    p[Keys.DAILY_FOCUS_MINUTES] = FocusProgress.encodeDailyFocusMinutes(dailyTotals, today)
                    p[Keys.SESSION_HISTORY] = encodeHistory((history + record).takeLast(180))

                    if (p[Keys.AUTO_BREAK_ENABLED] == true) {
                        val breakMinutes = (p[Keys.BREAK_MINUTES] ?: 5).coerceIn(1, 30)
                        p[Keys.TIMER_STAGE] = "BREAK"
                        p[Keys.SESSION_STARTED_AT] = 0L
                        p[Keys.END_AT] = now + breakMinutes * 60_000L
                        p[Keys.PAUSED_REMAINING] = 0L
                    } else {
                        p[Keys.END_AT] = 0L
                        p[Keys.PAUSED_REMAINING] = 0L
                        p[Keys.TIMER_STAGE] = "FOCUS"
                        p[Keys.SESSION_STARTED_AT] = 0L
                    }
                    completedFocus = true
                }
            }
        }
        return completedFocus
    }

    suspend fun startBreakNow() {
        val minutes = snapshotFlow.first().breakMinutes.coerceIn(1, 30)
        val now = System.currentTimeMillis()
        context.focusDataStore.edit { p ->
            if ((p[Keys.END_AT] ?: 0L) == 0L && (p[Keys.PAUSED_REMAINING] ?: 0L) == 0L) {
                p[Keys.TIMER_STAGE] = "BREAK"
                p[Keys.SESSION_STARTED_AT] = 0L
                p[Keys.END_AT] = now + minutes * 60_000L
                p[Keys.PAUSED_REMAINING] = 0L
            }
        }
    }

    private fun parseRecentTasks(value: String): List<String> =
        value.split(",").mapNotNull { encoded ->
            if (encoded.isBlank()) return@mapNotNull null
            runCatching {
                String(Base64.getUrlDecoder().decode(encoded), StandardCharsets.UTF_8)
            }.getOrNull()?.takeIf { it.isNotBlank() }
        }.distinctBy { it.lowercase() }.take(8)

    private fun encodeRecentTasks(tasks: List<String>): String =
        tasks.distinctBy { it.lowercase() }.take(8).joinToString(",") {
            Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray(StandardCharsets.UTF_8))
        }

    private fun parseHistory(value: String): List<FocusHistoryRecord> =
        value.split(";").mapNotNull { raw ->
            val parts = raw.split("|", limit = 6)
            if (parts.size != 6) return@mapNotNull null
            val start = parts[0].toLongOrNull() ?: return@mapNotNull null
            val planned = parts[1].toIntOrNull()?.coerceIn(1, 120) ?: return@mapNotNull null
            val actual = parts[2].toIntOrNull()?.coerceIn(0, 120) ?: return@mapNotNull null
            val completed = parts[3] == "1"
            val category = runCatching { String(Base64.getUrlDecoder().decode(parts[4]), StandardCharsets.UTF_8) }.getOrDefault("Study")
            val task = runCatching { String(Base64.getUrlDecoder().decode(parts[5]), StandardCharsets.UTF_8) }.getOrDefault("")
            FocusHistoryRecord(start, planned, actual, completed, category, task)
        }.takeLast(180)

    private fun encodeHistory(records: List<FocusHistoryRecord>): String =
        records.takeLast(180).joinToString(";") { record ->
            val category = Base64.getUrlEncoder().withoutPadding().encodeToString(record.category.toByteArray(StandardCharsets.UTF_8))
            val task = Base64.getUrlEncoder().withoutPadding().encodeToString(record.task.toByteArray(StandardCharsets.UTF_8))
            "${record.startedAtMillis}|${record.plannedMinutes}|${record.actualMinutes}|${if (record.completed) 1 else 0}|$category|$task"
        }
}
