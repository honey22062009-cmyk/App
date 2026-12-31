package com.example.ui.screens.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.preferences.FocusSessionPreferences
import com.example.data.preferences.FocusSessionSnapshot
import com.example.data.preferences.FocusHistoryRecord
import com.example.data.preferences.SettingsPreferences
import com.example.core.system.AmbientAudioController
import com.example.core.system.AmbientSoundPreset
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.example.ui.components.AppSurface
import com.example.ui.components.StrictBlockerLogo
import com.example.ui.components.BunnyCompanion
import com.example.ui.components.BunnyMood
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Instant
import java.util.Locale
import kotlin.math.max

private data class FocusPreset(val title: String, val focusMinutes: Int, val breakMinutes: Int, val cycles: Boolean)

private val focusPresets = listOf(
    FocusPreset("Pomodoro", 25, 5, true),
    FocusPreset("Study Sprint", 50, 10, true),
    FocusPreset("Deep Work", 90, 15, true),
    FocusPreset("Quick Review", 15, 3, false)
)

@Composable
fun FocusScreen() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val ambientAudio = remember(context) { AmbientAudioController() }
    var ambientSound by remember { mutableStateOf(AmbientSoundPreset.OFF) }
    var ambientVolume by remember { mutableFloatStateOf(0.14f) }
    var ambientError by remember { mutableStateOf<String?>(null) }
    val preferences = remember(context) { FocusSessionPreferences(context.applicationContext) }
    val settings = remember(context) { SettingsPreferences(context.applicationContext) }
    val dailyGoal by settings.focusDailyGoalFlow.collectAsState(initial = 120)
    val weeklyGoal by settings.focusWeeklyGoalFlow.collectAsState(initial = 600)
    val snapshot by preferences.snapshotFlow.collectAsState(initial = FocusSessionSnapshot())
    val scope = rememberCoroutineScope()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var justCompleted by remember { mutableStateOf(false) }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            runCatching {
                val csv = buildFocusCsv(snapshot.historyRecords)
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(csv) }
                    ?: error("Could not open the selected file.")
                android.widget.Toast.makeText(context, "Focus history exported.", android.widget.Toast.LENGTH_SHORT).show()
            }.onFailure { error ->
                android.widget.Toast.makeText(
                    context,
                    "Could not export focus history: ${error.message ?: "unknown error"}",
                    android.widget.Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    LaunchedEffect(snapshot.endAtMillis) {
        if (snapshot.endAtMillis > 0L) {
            while (System.currentTimeMillis() < snapshot.endAtMillis) {
                now = System.currentTimeMillis()
                delay(1_000L)
            }
            now = System.currentTimeMillis()
            justCompleted = preferences.completeIfElapsed()
        }
    }

    LaunchedEffect(lifecycleOwner, ambientSound) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            try {
                ambientError = null
                if (ambientSound == AmbientSoundPreset.OFF) {
                    awaitCancellation()
                } else {
                    ambientAudio.start(ambientSound, ambientVolume)
                    snapshotFlow { ambientVolume }.collect { volume ->
                        ambientAudio.setVolume(volume)
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ambientError = "Ambient audio could not start on this device. Your focus timer is unaffected."
            } finally {
                ambientAudio.stop()
            }
        }
    }

    DisposableEffect(ambientAudio) {
        onDispose { ambientAudio.stop() }
    }

    val isBreakStage = snapshot.timerStage == "BREAK"
    val totalMillis = (if (isBreakStage) snapshot.breakMinutes else snapshot.selectedMinutes) * 60_000L
    val remainingMillis = when {
        snapshot.endAtMillis > 0L -> max(0L, snapshot.endAtMillis - now)
        snapshot.pausedRemainingMillis > 0L -> snapshot.pausedRemainingMillis
        else -> totalMillis
    }
    val progress = (1f - remainingMillis.toFloat() / totalMillis.coerceAtLeast(1L)).coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(progress, animationSpec = tween(700), label = "focus_progress")
    val minutes = remainingMillis / 60_000L
    val seconds = (remainingMillis % 60_000L) / 1_000L
    val timerText = String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    val isRunning = snapshot.endAtMillis > 0L
    val isPaused = snapshot.isPaused
    val todayEpochDay = LocalDate.now().toEpochDay()
    val visibleStreak = if (snapshot.lastCompletionDay >= todayEpochDay - 1L) snapshot.currentStreak else 0
    val todayIndex = LocalDate.now().dayOfWeek.value - 1
    val currentStreak = if (snapshot.lastCompletionDay >= todayEpochDay - 1L) snapshot.currentStreak else 0
    val mascotMood = when {
        justCompleted -> BunnyMood.Celebrating
        isRunning -> BunnyMood.Focused
        else -> BunnyMood.Resting
    }

    BoxWithConstraints(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("focus_screen_root")
    ) {
        val isWideLayout = maxWidth >= 900.dp
        val horizontalInset = if (maxWidth >= 720.dp) 32.dp else 20.dp
        val contentWidth = when {
            maxWidth >= 1280.dp -> 1200.dp
            maxWidth >= 900.dp -> maxWidth - 64.dp
            else -> maxWidth - horizontalInset * 2
        }

        Column(
            modifier = Modifier.fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = horizontalInset, vertical = 24.dp)
                .width(contentWidth),
            verticalArrangement = Arrangement.spacedBy(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("Focus", style = MaterialTheme.typography.headlineLarge, color = MaterialTheme.colorScheme.onBackground)
                Text(
                    "Choose a stretch of time and let the rest wait",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(20.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    TimerPanel(
                        modifier = Modifier.weight(1.2f),
                        snapshot = snapshot,
                        remainingMillis = remainingMillis,
                        progress = animatedProgress,
                        timerText = timerText,
                        isRunning = isRunning,
                        isPaused = isPaused,
                        justCompleted = justCompleted,
                        onBreakStage = isBreakStage,
                        onTaskChange = { value -> scope.launch { preferences.setSelectedTask(value) } },
                        onCategoryChange = { value -> scope.launch { preferences.setActivityCategory(value) } },

                        onRecentTask = { value -> scope.launch { preferences.setRecentTask(value) } },

                        onPresetSelect = { preset ->
                        scope.launch {
                            preferences.setSelectedMinutes(preset.focusMinutes)
                            preferences.setBreakMinutes(preset.breakMinutes)
                            preferences.setAutoBreakEnabled(preset.cycles)
                        }

                        },

                        onBreakMinutes = { value -> scope.launch { preferences.setBreakMinutes(value) } },

                        onAutoBreakChange = { value -> scope.launch { preferences.setAutoBreakEnabled(value) } },

                        onStartBreak = { scope.launch { preferences.startBreakNow() }; justCompleted = false },
                        onSelectMinutes = {
                            scope.launch { preferences.setSelectedMinutes(it) }
                            justCompleted = false
                        },
                        onStart = {
                            scope.launch { preferences.startSession(snapshot.selectedMinutes) }
                            justCompleted = false
                        },
                        onPause = { scope.launch { preferences.pauseSession(remainingMillis) } },
                        onResume = { scope.launch { preferences.resumeSession() } },
                        onReset = {
                            scope.launch { preferences.stopSession() }
                            justCompleted = false
                        }
                    )
                    BunnyPanel(
                        modifier = Modifier.weight(0.8f),
                        mood = mascotMood,
                        snapshot = snapshot,
                        weeklyGoal = weeklyGoal,
                        sessions = snapshot.completedSessions,
                        minutes = snapshot.totalFocusMinutes,
                        streak = visibleStreak
                    )
                }
            } else {
                TimerPanel(
                    modifier = Modifier.fillMaxWidth(),
                    snapshot = snapshot,
                    remainingMillis = remainingMillis,
                    progress = animatedProgress,
                    timerText = timerText,
                    isRunning = isRunning,
                    isPaused = isPaused,
                    justCompleted = justCompleted,
                    onBreakStage = isBreakStage,
                    onTaskChange = { value -> scope.launch { preferences.setSelectedTask(value) } },
                    onCategoryChange = { value -> scope.launch { preferences.setActivityCategory(value) } },

                    onRecentTask = { value -> scope.launch { preferences.setRecentTask(value) } },

                    onPresetSelect = { preset ->
                    scope.launch {
                        preferences.setSelectedMinutes(preset.focusMinutes)
                        preferences.setBreakMinutes(preset.breakMinutes)
                        preferences.setAutoBreakEnabled(preset.cycles)
                    }

                    },

                    onBreakMinutes = { value -> scope.launch { preferences.setBreakMinutes(value) } },

                    onAutoBreakChange = { value -> scope.launch { preferences.setAutoBreakEnabled(value) } },

                    onStartBreak = { scope.launch { preferences.startBreakNow() }; justCompleted = false },
                    onSelectMinutes = {
                        scope.launch { preferences.setSelectedMinutes(it) }
                        justCompleted = false
                    },
                    onStart = {
                        scope.launch { preferences.startSession(snapshot.selectedMinutes) }
                        justCompleted = false
                    },
                    onPause = { scope.launch { preferences.pauseSession(remainingMillis) } },
                    onResume = { scope.launch { preferences.resumeSession() } },
                    onReset = {
                        scope.launch { preferences.stopSession() }
                        justCompleted = false
                    }
                )
                BunnyPanel(
                    modifier = Modifier.fillMaxWidth(),
                    mood = mascotMood,
                    snapshot = snapshot,
                    weeklyGoal = weeklyGoal,
                    sessions = snapshot.completedSessions,
                    minutes = snapshot.totalFocusMinutes,
                    streak = visibleStreak
                )
            }

            if (isWideLayout) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(Modifier.weight(1f)) {
                        FocusRoomPanel(
                            selectedSound = ambientSound,
                            volume = ambientVolume,
                            errorMessage = ambientError,
                            onSoundSelected = { ambientSound = it },
                            onVolumeChange = { ambientVolume = it }
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        ProgressPanel(
                            snapshot = snapshot,
                            todayIndex = todayIndex,
                            currentStreak = currentStreak,
                            dailyGoal = dailyGoal,
                            weeklyGoal = weeklyGoal,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(Modifier.weight(1f)) {
                        FocusHistoryPanel(
                            records = snapshot.historyRecords,
                            onExport = { csvLauncher.launch("strict-blocker-focus-history.csv") }
                        )
                    }
                    Box(Modifier.weight(1f)) {
                        FocusInsightsPanel(
                            records = snapshot.historyRecords,
                            dailyHistory = snapshot.dailyFocusHistory
                        )
                    }
                }
            } else {
                FocusRoomPanel(
                    selectedSound = ambientSound,
                    volume = ambientVolume,
                    errorMessage = ambientError,
                    onSoundSelected = { ambientSound = it },
                    onVolumeChange = { ambientVolume = it }
                )
                ProgressPanel(
                    snapshot = snapshot,
                    todayIndex = todayIndex,
                    currentStreak = currentStreak,
                    dailyGoal = dailyGoal,
                    weeklyGoal = weeklyGoal,
                    modifier = Modifier.fillMaxWidth()
                )
                FocusHistoryPanel(
                    records = snapshot.historyRecords,
                    onExport = { csvLauncher.launch("strict-blocker-focus-history.csv") }
                )
                FocusInsightsPanel(
                    records = snapshot.historyRecords,
                    dailyHistory = snapshot.dailyFocusHistory
                )
            }
        }
    }
}


@Composable
private fun FocusRoomPanel(
    selectedSound: AmbientSoundPreset,
    volume: Float,
    errorMessage: String?,
    onSoundSelected: (AmbientSoundPreset) -> Unit,
    onVolumeChange: (Float) -> Unit
) {
    AppSurface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Focus Room", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Gentle background noise, generated on this device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    "OFFLINE",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AmbientSoundPreset.values().forEach { preset ->
                    FilterChip(
                        selected = selectedSound == preset,
                        onClick = { onSoundSelected(preset) },
                        label = { Text(preset.label) }
                    )
                }
            }

            if (selectedSound != AmbientSoundPreset.OFF) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Volume", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.weight(1f))
                    Text(
                        "${(volume * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Slider(
                    value = volume,
                    onValueChange = onVolumeChange,
                    valueRange = 0.04f..0.30f,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMessage != null) {
                Text(
                    errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            } else {
                Text(
                    if (selectedSound == AmbientSoundPreset.OFF) {
                        "Sound is off. Choose a noise profile to add a quiet background layer."
                    } else {
                        "Audio is created locally, uses no downloaded tracks and stops automatically when you leave Focus."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TimerPanel(
    modifier: Modifier,
    snapshot: FocusSessionSnapshot,
    remainingMillis: Long,
    progress: Float,
    timerText: String,
    isRunning: Boolean,
    isPaused: Boolean,
    justCompleted: Boolean,
    onBreakStage: Boolean,
    onTaskChange: (String) -> Unit,
    onCategoryChange: (String) -> Unit,
    onRecentTask: (String) -> Unit,
    onPresetSelect: (FocusPreset) -> Unit,
    onBreakMinutes: (Int) -> Unit,
    onAutoBreakChange: (Boolean) -> Unit,
    onStartBreak: () -> Unit,
    onSelectMinutes: (Int) -> Unit,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onReset: () -> Unit
) {
    var customDuration by remember(snapshot.selectedMinutes) {
        mutableFloatStateOf(snapshot.selectedMinutes.toFloat())
    }
    var showSessionSettings by remember { mutableStateOf(false) }

    AppSurface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        backgroundColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        when {
                            onBreakStage -> "Take a proper break"
                            justCompleted -> "Session complete"
                            isRunning -> "You're in focus mode"
                            isPaused -> "Focus is paused"
                            else -> "Build your focus session"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        when {
                            onBreakStage -> "Rest your eyes, stand up and take a breather."
                            justCompleted -> "Your completed time has been saved."
                            isRunning -> "Stay with one task. The timer is saved locally."
                            isPaused -> "Pick up where you left off."
                            else -> "One task, one timer, fewer distractions."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            FocusTimerVisual(
                progress = progress,
                timerText = timerText,
                status = when {
                    onBreakStage -> "BREAK TIME"
                    isRunning -> "TIME REMAINING"
                    isPaused -> "PAUSED"
                    justCompleted -> "COMPLETED"
                    else -> "MINUTES"
                },
                compact = false
            )

            OutlinedTextField(
                value = snapshot.selectedTask,
                onValueChange = onTaskChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Your task") },
                placeholder = { Text("e.g. Biology · Human Physiology") },
                enabled = !isRunning && !isPaused && !onBreakStage,
                shape = RoundedCornerShape(16.dp)
            )

            if (!isRunning && !isPaused && !onBreakStage) {
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Text("QUICK PRESETS", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        focusPresets.forEach { preset ->
                            FilterChip(
                                selected = snapshot.selectedMinutes == preset.focusMinutes &&
                                    snapshot.breakMinutes == preset.breakMinutes &&
                                    snapshot.autoBreakEnabled == preset.cycles,
                                onClick = { onPresetSelect(preset) },
                                label = { Text("${preset.title} · ${preset.focusMinutes}m") }
                            )
                        }
                    }
                }
            }

            when {
                isRunning -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onPause, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Default.Pause, contentDescription = null)
                            Spacer(Modifier.width(7.dp))
                            Text("Pause")
                        }
                        OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Default.Replay, contentDescription = null)
                            Spacer(Modifier.width(7.dp))
                            Text("End session")
                        }
                    }
                }
                isPaused -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(onClick = onResume, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(7.dp))
                            Text("Resume")
                        }
                        OutlinedButton(onClick = onReset, modifier = Modifier.weight(1f).height(54.dp), shape = RoundedCornerShape(16.dp)) {
                            Text("End session")
                        }
                    }
                }
                else -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = onStart,
                            modifier = Modifier.weight(1.25f).height(56.dp),
                            shape = RoundedCornerShape(17.dp)
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Start focus")
                        }
                        OutlinedButton(
                            onClick = onStartBreak,
                            modifier = Modifier.weight(0.85f).height(56.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) { Text("Take a break") }
                    }
                }
            }

            OutlinedButton(
                onClick = { showSessionSettings = !showSessionSettings },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showSessionSettings) "Hide session settings" else "Session settings and options")
            }

            if (showSessionSettings) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("ACTIVITY CATEGORY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        listOf("Study", "Revision", "Practice", "Reading", "Planning").forEach { category ->
                            FilterChip(
                                selected = snapshot.activityCategory == category,
                                onClick = { onCategoryChange(category) },
                                enabled = !isRunning && !isPaused && !onBreakStage,
                                label = { Text(category) }
                            )
                        }
                    }
                    if (snapshot.recentTasks.isNotEmpty()) {
                        Text("RECENT TASKS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            snapshot.recentTasks.forEach { task ->
                                FilterChip(
                                    selected = snapshot.selectedTask == task,
                                    onClick = { onRecentTask(task) },
                                    enabled = !isRunning && !isPaused && !onBreakStage,
                                    label = { Text(task, maxLines = 1) }
                                )
                            }
                        }
                    }
                    if (!isRunning && !isPaused && !onBreakStage) {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("SESSION LENGTH", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.weight(1f))
                                Text("${snapshot.selectedMinutes} minutes", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(15, 25, 45, 60, 90).forEach { value ->
                                    FilterChip(
                                        selected = snapshot.selectedMinutes == value,
                                        onClick = { onSelectMinutes(value) },
                                        label = { Text("${value} min") }
                                    )
                                }
                            }
                            Text("Custom duration: ${snapshot.selectedMinutes} min", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Slider(
                                value = customDuration,
                                onValueChange = { customDuration = it },
                                onValueChangeFinished = { onSelectMinutes(customDuration.toInt().coerceIn(5, 120)) },
                                valueRange = 5f..120f
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Automatic break cycle", style = MaterialTheme.typography.titleSmall)
                                    Text("Start a break when a focus session ends.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(checked = snapshot.autoBreakEnabled, onCheckedChange = onAutoBreakChange)
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                listOf(3, 5, 10, 15).forEach { value ->
                                    FilterChip(
                                        selected = snapshot.breakMinutes == value,
                                        onClick = { onBreakMinutes(value) },
                                        enabled = snapshot.autoBreakEnabled,
                                        label = { Text("${value}m break") }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (justCompleted) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(15.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer
                ) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.width(9.dp))
                        Text(
                            "Nicely done. Your focus time is in your history.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusTimerVisual(
    progress: Float,
    timerText: String,
    status: String,
    compact: Boolean
) {
    val ringSize = if (compact) 224.dp else 252.dp
    Box(
        modifier = Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.52f),
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.20f),
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.05f)
                    )
                )
            )
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier.size(ringSize).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                progress = progress,
                modifier = Modifier.size(ringSize - 16.dp),
                strokeWidth = 11.dp,
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.82f)
            )
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    status,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    timerText,
                    fontSize = if (compact) 42.sp else 50.sp,
                    lineHeight = 56.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("focus_timer_value")
                )
                Text("one thing at a time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun BunnyPanel(
    modifier: Modifier,
    mood: BunnyMood,
    snapshot: FocusSessionSnapshot,
    weeklyGoal: Int,
    sessions: Int,
    minutes: Int,
    streak: Int
) {
    AppSurface(modifier = modifier, shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            BunnyCompanion(
                modifier = Modifier.size(176.dp),
                mood = mood
            )
            Text(
                when (mood) {
                    BunnyMood.Celebrating -> "A good stretch of work"
                    BunnyMood.Focused -> "I'll keep the time"
                    BunnyMood.Running -> "Getting things ready"
                    BunnyMood.Resting -> "Ready when you are"
                },
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                when (mood) {
                    BunnyMood.Celebrating -> "Your effort is now part of your progress"
                    BunnyMood.Focused -> "One task. No need to rush."
                    BunnyMood.Running -> "A fresh session is starting"
                    BunnyMood.Resting -> "Pick a duration, then settle into one task"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("WEEKLY TARGET", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.weight(1f))
                    Text("${snapshot.weeklyFocusMinutes} / $weeklyGoal min", style = MaterialTheme.typography.labelMedium)
                }
                LinearProgressIndicator(
                    progress = { (snapshot.weeklyFocusMinutes.toFloat() / weeklyGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                FocusMetric("Sessions", sessions.toString())
                FocusMetric("Minutes", minutes.toString())
                FocusMetric("Streak", streak.toString())
            }
        }
    }
}

@Composable
private fun ProgressPanel(
    snapshot: FocusSessionSnapshot,
    todayIndex: Int,
    currentStreak: Int,
    dailyGoal: Int,
    weeklyGoal: Int,
    modifier: Modifier = Modifier
) {
    val highestDay = (snapshot.dailyFocusMinutes.maxOrNull() ?: 0).coerceAtLeast(1)
    val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    AppSurface(
        modifier = modifier,
        shape = RoundedCornerShape(24.dp),
        backgroundColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Daily target", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text("A gentle goal, not a deadline", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("${snapshot.dailyFocusMinutes.getOrNull(todayIndex) ?: 0}/$dailyGoal min", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                LinearProgressIndicator(
                    progress = { ((snapshot.dailyFocusMinutes.getOrNull(todayIndex) ?: 0).toFloat() / dailyGoal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50)),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Your progress", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Daily focus time, saved on this device",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(snapshot.weeklyFocusMinutes.toString(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
                    Text("min this week", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                FocusMetric("Current streak", currentStreak.toString())
                FocusMetric("Best streak", snapshot.bestStreak.toString())
                FocusMetric("Sessions", snapshot.completedSessions.toString())
            }

            Row(
                modifier = Modifier.fillMaxWidth().height(116.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                snapshot.dailyFocusMinutes.forEachIndexed { index, dayMinutes ->
                    val fraction = if (dayMinutes == 0) 0.035f else (dayMinutes.toFloat() / highestDay).coerceAtLeast(0.12f)
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(dayMinutes.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Box(
                            modifier = Modifier.width(22.dp).height(68.dp)
                                .clip(RoundedCornerShape(50.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.BottomCenter
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().fillMaxHeight(fraction.coerceIn(0.035f, 1f))
                                    .clip(RoundedCornerShape(50.dp))
                                    .background(
                                        if (index == todayIndex) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.primary.copy(alpha = 0.48f)
                                    )
                            )
                        }
                        Text(
                            labels[index],
                            style = MaterialTheme.typography.labelSmall,
                            color = if (index == todayIndex) MaterialTheme.colorScheme.onSurface
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            val todayEpoch = LocalDate.now().toEpochDay()
            val thirtyDays = (29L downTo 0L).map { dayOffset ->
                val day = todayEpoch - dayOffset
                day to (snapshot.dailyFocusHistory[day] ?: 0)
            }
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("30-DAY FOCUS HEATMAP", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                thirtyDays.chunked(10).forEach { week ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(7.dp)
                    ) {
                        week.forEach { (epochDay, minutes) ->
                            val intensity = (minutes / 120f).coerceIn(0.12f, 1f)
                            Box(
                                modifier = Modifier.weight(1f).height(27.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(
                                        if (minutes == 0) MaterialTheme.colorScheme.surfaceVariant
                                        else MaterialTheme.colorScheme.primary.copy(alpha = intensity)
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    LocalDate.ofEpochDay(epochDay).dayOfMonth.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (minutes > 0) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                Text("Darker cells represent more recorded focus time. Empty cells mean no focus minutes were saved.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FocusHistoryPanel(
    records: List<FocusHistoryRecord>,
    onExport: () -> Unit
) {
    AppSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        backgroundColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Session history", style = MaterialTheme.typography.titleLarge)
                    Text("Recent completed and interrupted sessions", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onExport, enabled = records.isNotEmpty()) { Text("Export CSV") }
            }
            if (records.isEmpty()) {
                Text("Your saved sessions will appear here.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                records.takeLast(8).asReversed().forEach { record ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(record.task.ifBlank { record.category }, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            Text(
                                "${Instant.ofEpochMilli(record.startedAtMillis).atZone(java.time.ZoneId.systemDefault()).toLocalDate()} · ${record.actualMinutes}/${record.plannedMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            if (record.completed) "Completed" else "Interrupted",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (record.completed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusInsightsPanel(
    records: List<FocusHistoryRecord>,
    dailyHistory: Map<Long, Int>
) {
    val completed = records.filter { it.completed }
    val bestDay = dailyHistory.maxByOrNull { it.value }
    val interrupted = records.size - completed.size
    val totalMinutes = records.sumOf { it.actualMinutes }
    val averageMinutes = if (completed.isEmpty()) 0 else completed.map { it.actualMinutes }.average().toInt()
    val categoryTotals = records.groupBy { it.category }
        .mapValues { (_, values) -> values.sumOf { it.actualMinutes } }
        .toList().sortedByDescending { it.second }

    AppSurface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        backgroundColor = MaterialTheme.colorScheme.surface,
        borderColor = MaterialTheme.colorScheme.outlineVariant
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Focus insights", style = MaterialTheme.typography.titleLarge)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                FocusMetric("Recorded", totalMinutes.toString() + " min")
                FocusMetric("Completed", completed.size.toString())
                FocusMetric("Interrupted", interrupted.toString())
                FocusMetric("Average", "$averageMinutes min")
            }
            if (bestDay != null && bestDay.value > 0) {
                Text(
                    "Best focus day: ${LocalDate.ofEpochDay(bestDay.key)} · ${bestDay.value} minutes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            if (categoryTotals.isNotEmpty()) {
                Text("Time by category", style = MaterialTheme.typography.titleSmall)
                categoryTotals.forEach { (category, minutes) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(category, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Text("$minutes min", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}

private fun buildFocusCsv(records: List<FocusHistoryRecord>): String {
    fun field(value: String): String = "\"" + value.replace("\"", "\"\"") + "\""
    return buildString {
        appendLine("started_at,task,category,planned_minutes,actual_minutes,status")
        records.forEach { record ->
            val started = Instant.ofEpochMilli(record.startedAtMillis).toString()
            appendLine(
                listOf(
                    field(started),
                    field(record.task),
                    field(record.category),
                    record.plannedMinutes.toString(),
                    record.actualMinutes.toString(),
                    field(if (record.completed) "completed" else "interrupted")
                ).joinToString(",")
            )
        }
    }
}

@Composable
private fun FocusMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(value, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
