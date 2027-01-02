package com.example.ui.screens.planner

import android.content.Intent
import android.app.usage.UsageStatsManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.preferences.FocusSessionPreferences
import com.example.data.preferences.FocusSessionSnapshot
import com.example.data.preferences.PlannerPreferences
import com.example.data.preferences.PlannerSnapshot
import com.example.core.system.PermissionHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.max

@Composable
fun PlannerScreen(onNavigateToFocus: () -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val planner = remember(context) { PlannerPreferences(context.applicationContext) }
    val focusStore = remember(context) { FocusSessionPreferences(context.applicationContext) }
    val plannerSnapshot by planner.snapshotFlow.collectAsState(initial = PlannerSnapshot())
    val focusSnapshot by focusStore.snapshotFlow.collectAsState(initial = FocusSessionSnapshot())

    var taskText by remember { mutableStateOf("") }
    var selectedPriority by remember { mutableIntStateOf(2) }
    var timetableTitle by remember { mutableStateOf("") }
    var selectedDay by remember { mutableIntStateOf(LocalDate.now().dayOfWeek.value) }
    var startHour by remember { mutableStateOf("17") }
    var startMinute by remember { mutableStateOf("00") }
    var durationText by remember { mutableStateOf("50") }
    var timetableCategory by remember { mutableStateOf("Study") }
    var inputError by remember { mutableStateOf<String?>(null) }

    var usageAccessGranted by remember { mutableStateOf(PermissionHelper.isUsageAccessGranted(context)) }
    var appUsageRows by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var usageLoading by remember { mutableStateOf(false) }

    suspend fun refreshUsage() {
        usageAccessGranted = PermissionHelper.isUsageAccessGranted(context)
        if (!usageAccessGranted) {
            appUsageRows = emptyList()
            return
        }
        usageLoading = true
        appUsageRows = withContext(Dispatchers.IO) {
            runCatching {
                val manager = context.getSystemService(android.content.Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                if (manager == null) emptyList()
                else {
                    val end = System.currentTimeMillis()
                    val start = end - 7L * 24L * 60L * 60L * 1000L
                    manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end)
                        .orEmpty()
                        .groupBy { it.packageName }
                        .mapValues { (_, records) -> records.sumOf { it.totalTimeInForeground.coerceAtLeast(0L) } }
                        .filterValues { it > 0L }
                        .entries
                        .sortedByDescending { it.value }
                        .take(5)
                        .map { entry ->
                            val label = runCatching {
                                val info = context.packageManager.getApplicationInfo(entry.key, 0)
                                context.packageManager.getApplicationLabel(info).toString()
                            }.getOrDefault(entry.key)
                            label to entry.value
                        }
                }
            }.getOrDefault(emptyList())
        }
        usageLoading = false
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { refreshUsage() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val today = LocalDate.now()
    val weekStart = today.minusDays((today.dayOfWeek.value - 1).toLong())
    val todayEpochDay = today.toEpochDay()
    val currentWeekFocusMinutes = focusSnapshot.dailyFocusHistory
        .filterKeys { it in weekStart.toEpochDay()..todayEpochDay }
        .values.sum()
    val completedFocusSessionsThisWeek = FocusReportCalculator.countCompletedSessions(
        records = focusSnapshot.historyRecords,
        startDateInclusive = weekStart,
        endDateExclusive = today.plusDays(1),
        zoneId = ZoneId.systemDefault()
    )
    val completedTaskCount = plannerSnapshot.tasks.count { it.isCompleted }
    val pendingTasks = plannerSnapshot.tasks.filterNot { it.isCompleted }
        .sortedWith(compareByDescending<com.example.data.preferences.PlannerTask> { it.priority }.thenBy { it.createdAtMillis })
    val weeklyEntries = plannerSnapshot.timetable.sortedWith(
        compareBy<com.example.data.preferences.TimetableEntry> { it.dayOfWeek }
            .thenBy { it.startMinuteOfDay }
    )

    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 420.dp),
        modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 30.dp)
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Planner", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(
                    "Turn a vague plan into the next clear action.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SummaryCard(Modifier.weight(1f), "Tasks done", "$completedTaskCount")
                    SummaryCard(Modifier.weight(1f), "Still open", "${pendingTasks.size}")
                    SummaryCard(Modifier.weight(1f), "Focus this week", formatMinutes(currentWeekFocusMinutes))
                }
                Button(onClick = onNavigateToFocus, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Timer, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Open Focus Room")
                }
            }
        }

        item {
            SectionCard(
                title = "Smart daily planner",
                subtitle = "Add tasks, rank what matters and tick them off as you go."
            ) {
                OutlinedTextField(
                    value = taskText,
                    onValueChange = { taskText = it.take(120); inputError = null },
                    label = { Text("What needs to get done?") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                Text("Priority", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "Low", 2 to "Normal", 3 to "High").forEach { (value, label) ->
                        FilterChip(
                            selected = selectedPriority == value,
                            onClick = { selectedPriority = value },
                            label = { Text(label) }
                        )
                    }
                }
                if (inputError != null) {
                    Text(inputError.orEmpty(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = {
                        if (taskText.isBlank()) {
                            inputError = "Add a task title first."
                        } else {
                            scope.launch {
                                planner.addTask(taskText, selectedPriority)
                                taskText = ""
                                inputError = null
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add task")
                }
                if (plannerSnapshot.tasks.isEmpty()) {
                    EmptyHint("Your list is empty. Add one small, specific task to get started.")
                } else {
                    pendingTasks.forEach { task ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(
                                checked = task.isCompleted,
                                onCheckedChange = { checked -> scope.launch { planner.setTaskCompleted(task.id, checked) } }
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(task.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                Text(
                                    when (task.priority) { 3 -> "HIGH PRIORITY"; 1 -> "LOW PRIORITY"; else -> "NORMAL PRIORITY" },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (task.priority == 3) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { scope.launch { planner.deleteTask(task.id) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    val recentCompleted = plannerSnapshot.tasks.filter { it.isCompleted }.takeLast(5).asReversed()
                    if (recentCompleted.isNotEmpty()) {
                        Text("Recently completed", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        recentCompleted.forEach { task ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Checkbox(
                                    checked = true,
                                    onCheckedChange = { checked -> scope.launch { planner.setTaskCompleted(task.id, checked) } }
                                )
                                Text(task.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Weekly timetable",
                subtitle = "Create repeating time blocks. These are planning reminders, not alarms."
            ) {
                OutlinedTextField(
                    value = timetableTitle,
                    onValueChange = { timetableTitle = it.take(80) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Block title") },
                    placeholder = { Text("e.g. Biology revision") }
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    DayOfWeek.values().forEach { day ->
                        val value = day.value
                        FilterChip(
                            selected = selectedDay == value,
                            onClick = { selectedDay = value },
                            label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault()).take(2)) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startHour,
                        onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Hour") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = startMinute,
                        onValueChange = { startMinute = it.filter(Char::isDigit).take(2) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Minute") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = { durationText = it.filter(Char::isDigit).take(3) },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("Length") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Study", "Work", "Break", "Personal").forEach { category ->
                        FilterChip(
                            selected = timetableCategory == category,
                            onClick = { timetableCategory = category },
                            label = { Text(category) }
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        val hour = startHour.toIntOrNull()
                        val minute = startMinute.toIntOrNull()
                        val duration = durationText.toIntOrNull()
                        when {
                            timetableTitle.isBlank() -> inputError = "Add a timetable title first."
                            hour == null || hour !in 0..23 -> inputError = "Hour must be between 0 and 23."
                            minute == null || minute !in 0..59 -> inputError = "Minute must be between 0 and 59."
                            duration == null || duration !in 5..720 -> inputError = "Length must be between 5 and 720 minutes."
                            else -> scope.launch {
                                planner.addTimetableEntry(
                                    timetableTitle,
                                    selectedDay,
                                    hour * 60 + minute,
                                    duration,
                                    timetableCategory
                                )
                                timetableTitle = ""
                                inputError = null
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Add weekly block")
                }
                if (weeklyEntries.isEmpty()) {
                    EmptyHint("No repeating blocks yet. Add a study or break slot for your week.")
                } else {
                    weeklyEntries.forEach { entry ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(entry.title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                val day = DayOfWeek.of(entry.dayOfWeek).getDisplayName(TextStyle.SHORT, Locale.getDefault())
                                val hour = entry.startMinuteOfDay / 60
                                val minute = entry.startMinuteOfDay % 60
                                Text(
                                    "$day · %02d:%02d · ${entry.durationMinutes} min · ${entry.category}".format(hour, minute),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { scope.launch { planner.deleteTimetableEntry(entry.id) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete timetable block", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }

        item {
            SectionCard(
                title = "Productivity intelligence",
                subtitle = "A summary of the activity recorded on this device."
            ) {
                InsightRow("Focus time this week", formatMinutes(currentWeekFocusMinutes))
                InsightRow("Total recorded focus", formatMinutes(focusSnapshot.totalFocusMinutes))
                InsightRow("Completed focus sessions", focusSnapshot.completedSessions.toString())
                InsightRow("Current focus streak", "${focusSnapshot.currentStreak} days")
                InsightRow("Open planner tasks", pendingTasks.size.toString())
                Text(
                    "These figures come from your saved focus sessions and planner entries. They are not inferred from private activity.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }


        item {
            SectionCard(
                title = "App usage insights",
                subtitle = "Top apps by foreground time over the last seven days. This information stays on this device."
            ) {
                if (!usageAccessGranted) {
                    Text(
                        "Android Usage Access is required to show app-time summaries. No usage data is read until you grant that permission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = { PermissionHelper.openUsageAccessSettings(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Usage Access settings") }
                } else {
                    if (appUsageRows.isEmpty()) {
                        EmptyHint("No app usage records are available for the last seven days yet.")
                    } else {
                        appUsageRows.forEach { (appName, millis) ->
                            InsightRow(appName, formatDuration(millis))
                        }
                    }
                    OutlinedButton(
                        enabled = !usageLoading,
                        onClick = { scope.launch { refreshUsage() } },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(if (usageLoading) "Refreshing…" else "Refresh usage data") }
                }
            }
        }

        item {
            val taskMilestone = completedTaskCount >= 1
            val fiveTasks = completedTaskCount >= 5
            val focusMilestone = focusSnapshot.completedSessions >= 5
            val tenHours = focusSnapshot.totalFocusMinutes >= 600
            val bestDay = focusSnapshot.dailyFocusHistory.values.maxOrNull() ?: 0
            SectionCard(
                title = "Achievements",
                subtitle = "Small milestones earned through your own recorded progress."
            ) {
                AchievementRow("First step", "Complete your first planner task.", taskMilestone)
                AchievementRow("Getting consistent", "Complete five planner tasks.", fiveTasks)
                AchievementRow("Focus starter", "Complete five focus sessions.", focusMilestone)
                AchievementRow("Ten-hour club", "Record ten total hours of focus.", tenHours)
                AchievementRow("Strong day", "Record at least 90 focus minutes in a day.", bestDay >= 90)
            }
        }

        item {
            SectionCard(
                title = "Weekly report",
                subtitle = "Share a compact summary. Nothing is uploaded automatically."
            ) {
                val report = buildWeeklyReport(
                    weekStart = weekStart.toString(),
                    focusMinutes = currentWeekFocusMinutes,
                    completedSessions = completedFocusSessionsThisWeek,
                    completedTasks = completedTaskCount,
                    plannedTasks = plannerSnapshot.tasks.size,
                    timetableBlocks = plannerSnapshot.timetable.size
                )
                OutlinedButton(
                    onClick = {
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "My Strict Blocker weekly report")
                            putExtra(Intent.EXTRA_TEXT, report)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share weekly report"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Share, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Share weekly report")
                }
            }
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            content()
        }
    }
}

@Composable
private fun SummaryCard(modifier: Modifier, label: String, value: String) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InsightRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AchievementRow(title: String, description: String, earned: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = if (earned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(if (earned) "Earned" else "Locked", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyHint(message: String) {
    Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

private fun formatDuration(millis: Long): String {
    val totalMinutes = millis / 60_000L
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours}h ${minutes}m" else "${minutes}m"
}

private fun formatMinutes(minutes: Int): String =
    if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"

private fun buildWeeklyReport(
    weekStart: String,
    focusMinutes: Int,
    completedSessions: Int,
    completedTasks: Int,
    plannedTasks: Int,
    timetableBlocks: Int
): String = buildString {
    appendLine("STRICT BLOCKER · WEEKLY REPORT")
    appendLine("Week beginning: $weekStart")
    appendLine("Focus time this week: ${formatMinutes(focusMinutes)}")
    appendLine("Completed focus sessions this week: $completedSessions")
    appendLine("Planner tasks completed: $completedTasks / $plannedTasks")
    appendLine("Recurring timetable blocks: $timetableBlocks")
    appendLine()
    append("Generated locally on your device.")
}
