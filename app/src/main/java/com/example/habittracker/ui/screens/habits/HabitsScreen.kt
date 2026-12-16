package com.example.habittracker.ui.screens.habits

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.habittracker.data.model.Habit
import com.example.habittracker.ui.AppViewModelProvider
import com.example.habittracker.ui.components.MeasurableEntryDialog
import com.example.habittracker.ui.screens.builtin.BuiltInHabitRow
import com.example.habittracker.ui.screens.habits.components.DailySummaryCard
import com.example.habittracker.ui.screens.habits.components.DayCellWidth
import com.example.habittracker.ui.screens.habits.components.HabitRow
import com.example.habittracker.ui.screens.habits.components.RowEndPadding
import com.example.habittracker.ui.screens.habits.components.RowStartPadding
import com.example.habittracker.ui.screens.habits.components.shortLabel
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val dateFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl"))

@Composable
fun HabitsScreen(
    onAddHabit: () -> Unit,
    onAddSporadic: () -> Unit,
    onAddBuiltIn: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onOpenFocus: (habitId: Long, autoStart: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: HabitsViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val uiState by viewModel.uiState.collectAsState()
    var editingHabitId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editingDateEpoch by rememberSaveable { mutableStateOf<Long?>(null) }

    val editingRow = editingHabitId?.let { id ->
        (uiState.scheduled + uiState.avoid + uiState.sporadic).firstOrNull { it.habit.id == id }
    }
    val editingDate = editingDateEpoch?.let(LocalDate::ofEpochDay)

    Box(modifier = modifier.fillMaxSize()) {
        when {
            uiState.isLoading -> Unit
            uiState.isEmpty ->
                EmptyState(
                    modifier = Modifier.align(Alignment.Center),
                    onAddBuiltIn = onAddBuiltIn,
                )
            else -> HabitsList(
                uiState = uiState,
                onToggle = viewModel::toggle,
                onEditMeasurable = { id, date ->
                    editingHabitId = id
                    editingDateEpoch = date.toEpochDay()
                },
                onSetBuiltInValue = viewModel::setBuiltInValue,
                onOpenUsageAccess = viewModel::openUsageAccessSettings,
                onAddSporadic = onAddSporadic,
                onAddBuiltIn = onAddBuiltIn,
                onOpenHabit = onOpenHabit,
                onOpenFocus = onOpenFocus,
            )
        }

        FloatingActionButton(
            onClick = onAddHabit,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Dodaj nawyk")
        }
    }

    if (editingRow != null && editingDate != null) {
        val today = uiState.days.last()
        val currentVal = editingRow.days.firstOrNull { it.date == editingDate }?.value ?: 0
        MeasurableEntryDialog(
            habit = editingRow.habit,
            date = editingDate,
            isToday = editingDate == today,
            currentValue = currentVal,
            stopwatch = editingRow.stopwatch,
            onSetValue = { value -> viewModel.setMeasurableValue(editingRow.habit.id, editingDate, value) },
            onStartStopwatch = { viewModel.startStopwatch(editingRow.habit.id) },
            onPauseStopwatch = { viewModel.pauseStopwatch(editingRow.habit.id) },
            onResetStopwatch = { viewModel.resetStopwatch(editingRow.habit.id) },
            onCommitStopwatch = { viewModel.commitStopwatch(editingRow.habit.id) },
            onDismiss = {
                editingHabitId = null
                editingDateEpoch = null
            },
        )
    }
}

@Composable
private fun HabitsList(
    uiState: HabitsUiState,
    onToggle: (Long, LocalDate) -> Unit,
    onEditMeasurable: (Long, LocalDate) -> Unit,
    onSetBuiltInValue: (Long, Int?) -> Unit,
    onOpenUsageAccess: () -> Unit,
    onAddSporadic: () -> Unit,
    onAddBuiltIn: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onOpenFocus: (habitId: Long, autoStart: Boolean) -> Unit,
) {
    val today = uiState.days.last()
    var showArchived by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { Header(today = today) }

        if (uiState.dueToday > 0 || uiState.avoid.isNotEmpty()) {
            item {
                DailySummaryCard(
                    done = uiState.doneToday,
                    total = uiState.dueToday,
                    slipsToday = uiState.slipsToday,
                    showSlips = uiState.avoid.isNotEmpty(),
                )
            }
        }

        if (uiState.scheduled.isNotEmpty()) {
            item { DaysHeader(days = uiState.days) }
            items(uiState.scheduled, key = { it.habit.id }) { row ->
                HabitRow(
                    row = row,
                    today = today,
                    onToggle = { date -> onToggle(row.habit.id, date) },
                    onEditMeasurable = { date -> onEditMeasurable(row.habit.id, date) },
                    onClick = { onOpenHabit(row.habit.id) },
                )
            }
        }

        item { SectionTitle("Wbudowane", actionLabel = "Dodaj", onAction = onAddBuiltIn) }
        if (uiState.builtIn.isEmpty()) {
            item {
                Text(
                    text = "Gotowe nawyki z własnymi zasadami, np. wstawanie.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        } else {
            items(uiState.builtIn, key = { it.habit.id }) { row ->
                BuiltInHabitRow(
                    row = row,
                    today = today,
                    hasUsageAccess = uiState.hasUsageAccess,
                    onOpenUsageAccess = onOpenUsageAccess,
                    onSetValue = { value -> onSetBuiltInValue(row.habit.id, value) },
                    onOpenFocus = { autoStart -> onOpenFocus(row.habit.id, autoStart) },
                    onClick = { onOpenHabit(row.habit.id) },
                )
            }
        }

        if (uiState.avoid.isNotEmpty()) {
            item { SectionTitle("Do unikania") }
            item { DaysHeader(days = uiState.days) }
            items(uiState.avoid, key = { it.habit.id }) { row ->
                HabitRow(
                    row = row,
                    today = today,
                    onToggle = { date -> onToggle(row.habit.id, date) },
                    onEditMeasurable = { date -> onEditMeasurable(row.habit.id, date) },
                    onClick = { onOpenHabit(row.habit.id) },
                )
            }
        }

        if (uiState.sporadic.isNotEmpty()) {
            item { SectionTitle("Sporadyczne", actionLabel = "Dodaj", onAction = onAddSporadic) }
            item { DaysHeader(days = uiState.days) }
            items(uiState.sporadic, key = { it.habit.id }) { row ->
                HabitRow(
                    row = row,
                    today = today,
                    onToggle = { date -> onToggle(row.habit.id, date) },
                    onEditMeasurable = { date -> onEditMeasurable(row.habit.id, date) },
                    onClick = { onOpenHabit(row.habit.id) },
                )
            }
        }

        if (uiState.archived.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, start = 4.dp)
                        .clickable { showArchived = !showArchived }
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Zakończone (${uiState.archived.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (showArchived) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (showArchived) "Zwiń zakończone" else "Rozwiń zakończone",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (showArchived) {
                items(uiState.archived, key = { "archived_${it.id}" }) { habit ->
                    ArchivedHabitRow(habit = habit, onClick = { onOpenHabit(habit.id) })
                }
            }
        }
    }
}

@Composable
private fun ArchivedHabitRow(habit: Habit, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val finishedText = habit.archivedOn?.let { date ->
        "Zakończony ${date.dayOfMonth}.${"%02d".format(date.monthValue)}.${date.year}"
    } ?: "Zakończony"

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 4.dp, height = 32.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(habit.color).copy(alpha = 0.45f))
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = habit.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = finishedText,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun Header(today: LocalDate) {
    Column(Modifier.padding(bottom = 4.dp)) {
        Text(
            text = "Dzisiaj",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = today.format(dateFormatter),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DaysHeader(days: List<LocalDate>) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = RowStartPadding, end = RowEndPadding, top = 8.dp),
    ) {
        Spacer(Modifier.weight(1f))
        days.forEachIndexed { index, date ->
            val isToday = index == days.lastIndex
            val color = if (isToday) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant
            Column(
                modifier = Modifier.width(DayCellWidth),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(date.dayOfWeek.shortLabel(), style = MaterialTheme.typography.labelSmall, color = color)
                Text(
                    text = date.dayOfMonth.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                    color = color,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp, start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (actionLabel != null) {
            TextButton(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
private fun EmptyState(onAddBuiltIn: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Nie masz jeszcze nawyków",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = "Dodaj pierwszy przyciskiem + albo wybierz wbudowany.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        TextButton(onClick = onAddBuiltIn) { Text("Wbudowane nawyki") }
    }
}
