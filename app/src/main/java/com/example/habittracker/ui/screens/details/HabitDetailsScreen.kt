package com.example.habittracker.ui.screens.details

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.domain.HabitStats
import com.example.habittracker.domain.StatsPeriod
import com.example.habittracker.domain.StopwatchState
import com.example.habittracker.domain.StreakUnit
import com.example.habittracker.domain.formatGoalDescription
import com.example.habittracker.domain.formatProgress
import com.example.habittracker.domain.formatSeconds
import com.example.habittracker.domain.isActiveOn
import com.example.habittracker.domain.isMarked
import com.example.habittracker.domain.isMeasurable
import com.example.habittracker.domain.isNegative
import com.example.habittracker.domain.isTimeBased
import com.example.habittracker.domain.progressFraction
import com.example.habittracker.ui.AppViewModelProvider
import com.example.habittracker.ui.components.MeasurableEntryDialog
import com.example.habittracker.ui.screens.builtin.BuiltInDayDialog
import com.example.habittracker.ui.screens.builtin.BuiltInDetailsInfo
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes
import com.example.habittracker.ui.screens.details.components.DedicatedStatsSection
import com.example.habittracker.ui.screens.details.components.HabitMonthCalendar
import com.example.habittracker.ui.screens.details.components.StatTile
import com.example.habittracker.ui.screens.habits.components.dayCountText
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun HabitDetailsScreen(
    onBack: () -> Unit,
    onEdit: (Habit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HabitDetailsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsState()
    val habit = uiState.habit
    var editingDate by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var showArchiveDialog by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.isLoading, habit) {
        if (!uiState.isLoading && habit == null) onBack()
    }
    if (habit == null) return

    val habitColor = Color(habit.color)

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Wróć")
            }
            Box(
                Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(habitColor)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = habit.name,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            if (!habit.archived) {
                IconButton(onClick = { showArchiveDialog = true }) {
                    Icon(Icons.Outlined.Archive, contentDescription = "Zakończ nawyk")
                }
                IconButton(onClick = { onEdit(habit) }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edytuj nawyk")
                }
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (habit.archived) {
                ArchivedBanner(
                    archivedOn = habit.archivedOn,
                    onRestore = { viewModel.setArchived(false) },
                )
            }
            if (habit.isNegative) {
                Text(
                    text = "Nawyk do ograniczenia: zaznaczone dni to potknięcia.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (habit.reminderMinutes != null && !habit.archived) {
                Text(
                    text = "Przypomnienie: ${formatMinutes(habit.reminderMinutes)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (uiState.isBuiltIn) {
                BuiltInDetailsInfo(
                    habit = habit,
                    settings = uiState.settings,
                    todayMinimumMinutes = uiState.todayMinimumMinutes,
                    todayMinutes = uiState.entriesByDate[viewModel.today],
                    packageLabels = uiState.packageLabels,
                )
            } else if (habit.description.isNotBlank()) {
                Text(
                    text = habit.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (habit.isMeasurable && !habit.archived) {
                MeasurableDetailsCard(
                    habit = habit,
                    todayValue = uiState.entriesByDate[viewModel.today] ?: 0,
                    stopwatch = StopwatchState.from(uiState.settings),
                    habitColor = habitColor,
                    onOpenToday = { editingDate = viewModel.today },
                )
            }

            PeriodSelector(selected = uiState.period, onSelect = viewModel::selectPeriod)

            uiState.stats?.let { stats ->
                StatsGrid(habit = habit, stats = stats, period = uiState.period, accent = habitColor)
            }

            uiState.dedicatedStats?.let { dedicated ->
                DedicatedStatsSection(stats = dedicated, period = uiState.period, accent = habitColor)
            }

            Text(
                text = "Historia",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
            HabitMonthCalendar(
                doneDates = uiState.doneDates,
                isScheduled = { habit.isActiveOn(it) },
                habitColor = habitColor,
                isNegative = habit.isNegative,
                today = viewModel.today,
                onDayClick = { date ->
                    when {
                        habit.archived -> Unit
                        habit.kind == HabitKind.WAKE_UP -> editingDate = date
                        habit.kind == HabitKind.SCREEN_TIME -> Unit
                        uiState.isBuiltIn -> Unit
                        habit.isMeasurable -> editingDate = date
                        else -> viewModel.toggleDay(date)
                    }
                },
            )
            Spacer(Modifier.height(16.dp))
        }
    }

    editingDate?.let { date ->
        if (habit.isMeasurable) {
            MeasurableEntryDialog(
                habit = habit,
                date = date,
                isToday = date == viewModel.today,
                currentValue = uiState.entriesByDate[date] ?: 0,
                stopwatch = StopwatchState.from(uiState.settings),
                onSetValue = { value -> viewModel.setMeasurableValue(date, value) },
                onStartStopwatch = viewModel::startStopwatch,
                onPauseStopwatch = viewModel::pauseStopwatch,
                onResetStopwatch = viewModel::resetStopwatch,
                onCommitStopwatch = viewModel::commitStopwatch,
                onDismiss = { editingDate = null },
            )
        } else {
            BuiltInDayDialog(
                habit = habit,
                settings = uiState.settings,
                date = date,
                value = uiState.entriesByDate[date],
                priorSuccessCount = uiState.doneDates.count { it.isBefore(date) },
                onSave = { minutes ->
                    viewModel.setDayValue(date, minutes)
                    editingDate = null
                },
                onRemove = {
                    viewModel.setDayValue(date, null)
                    editingDate = null
                },
                onDismiss = { editingDate = null },
            )
        }
    }

    if (showArchiveDialog) {
        AlertDialog(
            onDismissRequest = { showArchiveDialog = false },
            title = { Text("Zakończyć nawyk?") },
            text = {
                Text(
                    "Nawyk zniknie z aktywnej listy, ale cała jego historia i statystyki zostaną zachowane. " +
                        "W każdej chwili możesz go przywrócić."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showArchiveDialog = false
                    viewModel.setArchived(true)
                }) {
                    Text("Zakończ")
                }
            },
            dismissButton = {
                TextButton(onClick = { showArchiveDialog = false }) { Text("Anuluj") }
            },
        )
    }
}

@Composable
private fun ArchivedBanner(
    archivedOn: LocalDate?,
    onRestore: () -> Unit,
) {
    val label = archivedOn?.let { date ->
        "Nawyk zakończony ${date.dayOfMonth}.${"%02d".format(date.monthValue)}.${date.year}"
    } ?: "Nawyk zakończony"
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRestore) { Text("Przywróć") }
        }
    }
}

@Composable
private fun MeasurableDetailsCard(
    habit: Habit,
    todayValue: Int,
    stopwatch: StopwatchState,
    habitColor: Color,
    onOpenToday: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val nowMillis by produceState(System.currentTimeMillis(), stopwatch.isRunning) {
        value = System.currentTimeMillis()
        while (stopwatch.isRunning) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }
    val elapsed = if (habit.isTimeBased) stopwatch.elapsedSeconds(nowMillis) else 0
    val liveValue = todayValue + elapsed
    val isExceeded = habit.isNegative && habit.isMarked(liveValue)
    val accent = if (isExceeded) colors.tertiary else habitColor

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = formatGoalDescription(habit),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Dziś: ${formatProgress(habit, todayValue)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    if (habit.isTimeBased && stopwatch.hasTime) {
                        Text(
                            text = if (stopwatch.isRunning) {
                                "Stoper: ${formatSeconds(elapsed)}"
                            } else {
                                "Pauza: ${formatSeconds(elapsed)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.primary,
                        )
                    }
                }
                FilledTonalButton(
                    onClick = onOpenToday,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Icon(
                        imageVector = when {
                            habit.isTimeBased && stopwatch.isRunning -> Icons.Rounded.Timer
                            habit.isTimeBased -> Icons.Rounded.PlayArrow
                            else -> Icons.Rounded.Add
                        },
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(if (habit.isTimeBased) "Stoper" else "Dodaj")
                }
            }
            LinearProgressIndicator(
                progress = { habit.progressFraction(liveValue) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = accent.copy(alpha = 0.15f),
            )
        }
    }
}

@Composable
internal fun PeriodSelector(selected: StatsPeriod, onSelect: (StatsPeriod) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StatsPeriod.entries.forEach { period ->
            FilterChip(
                selected = period == selected,
                onClick = { onSelect(period) },
                label = { Text(if (period == StatsPeriod.WEEK) "Tydzień" else "Miesiąc") },
            )
        }
    }
}

@Composable
private fun StatsGrid(
    habit: Habit,
    stats: HabitStats,
    period: StatsPeriod,
    accent: Color,
) {
    val hasSchedule = habit.frequencyType != FrequencyType.NONE
    val inPeriod = if (period == StatsPeriod.WEEK) "w tym tygodniu" else "w tym miesiącu"
    val rate = stats.successRate?.let { "${(it * 100).roundToInt()}%" } ?: "—"

    val tiles: List<Pair<String, String>> = buildList {
        if (habit.isNegative) {
            add("Bez potknięcia" to dayCountText(stats.daysSinceLastSlip ?: 0))
            if (hasSchedule) {
                add("Najdłuższa seria" to streakText(stats.longestStreak, stats.streakUnit))
                add("Skuteczność" to rate)
            }
            add("Potknięcia $inPeriod" to stats.periodCompletions.toString())
            if (!hasSchedule) add("Potknięcia łącznie" to stats.totalCompletions.toString())
        } else if (hasSchedule) {
            add("Aktualna seria" to streakText(stats.currentStreak, stats.streakUnit))
            add("Najdłuższa seria" to streakText(stats.longestStreak, stats.streakUnit))
            add("Skuteczność" to rate)
            add("Wykonania $inPeriod" to stats.periodCompletions.toString())
        } else {
            add("Wykonania $inPeriod" to stats.periodCompletions.toString())
            add("Łącznie" to stats.totalCompletions.toString())
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        tiles.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { (label, value) ->
                    StatTile(label = label, value = value, accent = accent, modifier = Modifier.weight(1f))
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

internal fun streakText(count: Int, unit: StreakUnit): String = when (unit) {
    StreakUnit.DAYS -> dayCountText(count)
    StreakUnit.WEEKS -> {
        val word = when {
            count == 1 -> "tydzień"
            count % 10 in 2..4 && count % 100 !in 12..14 -> "tygodnie"
            else -> "tygodni"
        }
        "$count $word"
    }
}
