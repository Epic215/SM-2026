package com.example.habittracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.habittracker.data.model.Habit
import com.example.habittracker.domain.StopwatchState
import com.example.habittracker.domain.formatProgress
import com.example.habittracker.domain.formatSeconds
import com.example.habittracker.domain.isMarked
import com.example.habittracker.domain.isNegative
import com.example.habittracker.domain.isTimeBased
import com.example.habittracker.domain.progressFraction
import kotlinx.coroutines.delay
import java.time.LocalDate

private enum class EntryMode { ADD, SET }

private enum class TimeTab { STOPWATCH, MANUAL }

private const val MAX_QUANTITY = 10_000_000
private const val MAX_DAY_SECONDS = 24 * 3600

private fun formatDialogDate(date: LocalDate, isToday: Boolean): String =
    if (isToday) "dziś" else "${date.dayOfMonth}.${"%02d".format(date.monthValue)}"

@Composable
fun MeasurableEntryDialog(
    habit: Habit,
    date: LocalDate,
    isToday: Boolean,
    currentValue: Int,
    stopwatch: StopwatchState,
    onSetValue: (Int) -> Unit,
    onStartStopwatch: () -> Unit,
    onPauseStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onCommitStopwatch: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (habit.isTimeBased) {
        TimeEntryDialog(
            habit = habit,
            date = date,
            isToday = isToday,
            currentSeconds = currentValue,
            stopwatch = stopwatch,
            onStartStopwatch = onStartStopwatch,
            onPauseStopwatch = onPauseStopwatch,
            onResetStopwatch = onResetStopwatch,
            onCommitStopwatch = onCommitStopwatch,
            onSetSeconds = onSetValue,
            onDismiss = onDismiss,
        )
    } else {
        QuantityEntryDialog(
            habit = habit,
            date = date,
            isToday = isToday,
            currentValue = currentValue,
            onSetValue = onSetValue,
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun QuantityEntryDialog(
    habit: Habit,
    date: LocalDate,
    isToday: Boolean,
    currentValue: Int,
    onSetValue: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var mode by rememberSaveable(habit.id, date) { mutableStateOf(EntryMode.ADD) }
    var baseValue by remember(habit.id, date, currentValue) { mutableIntStateOf(currentValue) }
    var addText by rememberSaveable(habit.id, date) { mutableStateOf("") }
    var exactText by rememberSaveable(habit.id, date, currentValue) {
        mutableStateOf(if (currentValue > 0) currentValue.toString() else "")
    }

    val added = addText.toIntOrNull() ?: 0
    val previewValue = when (mode) {
        EntryMode.ADD -> (baseValue + added).coerceIn(0, MAX_QUANTITY)
        EntryMode.SET -> (exactText.toIntOrNull() ?: 0).coerceIn(0, MAX_QUANTITY)
    }
    val habitColor = Color(habit.color)
    val accent = if (habit.isNegative && habit.isMarked(previewValue)) {
        MaterialTheme.colorScheme.tertiary
    } else {
        habitColor
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${habit.name} (${formatDialogDate(date, isToday)})",
                    style = MaterialTheme.typography.titleMedium,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        if (mode == EntryMode.ADD) {
                            IconButton(
                                onClick = { baseValue = (baseValue - 1).coerceAtLeast(0) },
                                enabled = baseValue > 0,
                            ) {
                                Icon(Icons.Rounded.Remove, contentDescription = "Odejmij 1")
                            }
                        }
                        Text(
                            text = formatProgress(habit, previewValue),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f),
                        )
                        if (mode == EntryMode.ADD) {
                            IconButton(
                                onClick = { baseValue = (baseValue + 1).coerceAtMost(MAX_QUANTITY) },
                                enabled = baseValue < MAX_QUANTITY,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Dodaj 1")
                            }
                        }
                    }
                    LinearProgressIndicator(
                        progress = { habit.progressFraction(previewValue) },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.15f),
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == EntryMode.ADD,
                        onClick = { mode = EntryMode.ADD },
                        label = { Text("Dodaj") },
                    )
                    FilterChip(
                        selected = mode == EntryMode.SET,
                        onClick = {
                            exactText = if (previewValue > 0) previewValue.toString() else ""
                            mode = EntryMode.SET
                        },
                        label = { Text("Ustaw wartość") },
                    )
                }

                if (mode == EntryMode.ADD) {
                    OutlinedTextField(
                        value = addText,
                        onValueChange = { input ->
                            if (input.length <= 7 && input.all(Char::isDigit)) addText = input
                        },
                        label = { Text("Ile dodać") },
                        placeholder = { Text("np. 300") },
                        suffix = if (habit.unit.isNotBlank()) ({ Text(habit.unit) }) else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    OutlinedTextField(
                        value = exactText,
                        onValueChange = { input ->
                            if (input.length <= 7 && input.all(Char::isDigit)) exactText = input
                        },
                        label = { Text("Łączna wartość dnia") },
                        suffix = if (habit.unit.isNotBlank()) ({ Text(habit.unit) }) else null,
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    if (currentValue > 0) {
                        TextButton(onClick = {
                            onSetValue(0)
                            onDismiss()
                        }) {
                            Text("Wyczyść", color = MaterialTheme.colorScheme.tertiary)
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = onDismiss) { Text("Anuluj") }
                    TextButton(
                        onClick = {
                            onSetValue(previewValue)
                            onDismiss()
                        },
                        enabled = previewValue != currentValue,
                    ) {
                        Text(if (mode == EntryMode.ADD && added > 0) "Dodaj" else "Zapisz")
                    }
                }
            }
        }
    }
}

@Composable
fun TimeEntryDialog(
    habit: Habit,
    date: LocalDate,
    isToday: Boolean,
    currentSeconds: Int,
    stopwatch: StopwatchState,
    onStartStopwatch: () -> Unit,
    onPauseStopwatch: () -> Unit,
    onResetStopwatch: () -> Unit,
    onCommitStopwatch: () -> Unit,
    onSetSeconds: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    var tab by rememberSaveable(habit.id, date) {
        mutableStateOf(if (isToday) TimeTab.STOPWATCH else TimeTab.MANUAL)
    }
    var manualMode by rememberSaveable(habit.id, date) { mutableStateOf(EntryMode.ADD) }
    var hoursText by rememberSaveable(habit.id, date) { mutableStateOf("") }
    var minutesText by rememberSaveable(habit.id, date) { mutableStateOf("") }
    var secondsText by rememberSaveable(habit.id, date) { mutableStateOf("") }

    val nowMillis by produceState(System.currentTimeMillis(), stopwatch.isRunning) {
        value = System.currentTimeMillis()
        while (stopwatch.isRunning) {
            delay(250)
            value = System.currentTimeMillis()
        }
    }
    val elapsedSeconds = stopwatch.elapsedSeconds(nowMillis)

    val enteredSeconds = (
        (hoursText.toIntOrNull() ?: 0) * 3600 +
            (minutesText.toIntOrNull() ?: 0) * 60 +
            (secondsText.toIntOrNull() ?: 0)
        ).coerceIn(0, MAX_DAY_SECONDS)

    val previewSeconds = when {
        tab == TimeTab.STOPWATCH && isToday -> (currentSeconds + elapsedSeconds).coerceAtMost(MAX_DAY_SECONDS)
        manualMode == EntryMode.ADD -> (currentSeconds + enteredSeconds).coerceAtMost(MAX_DAY_SECONDS)
        else -> enteredSeconds
    }

    val habitColor = Color(habit.color)
    val accent = if (habit.isNegative && habit.isMarked(previewSeconds)) {
        MaterialTheme.colorScheme.tertiary
    } else {
        habitColor
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "${habit.name} (${formatDialogDate(date, isToday)})",
                    style = MaterialTheme.typography.titleMedium,
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = formatProgress(habit, previewSeconds),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = accent,
                    )
                    LinearProgressIndicator(
                        progress = { habit.progressFraction(previewSeconds) },
                        modifier = Modifier.fillMaxWidth(),
                        color = accent,
                        trackColor = accent.copy(alpha = 0.15f),
                    )
                }

                if (isToday) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = tab == TimeTab.STOPWATCH,
                            onClick = { tab = TimeTab.STOPWATCH },
                            label = { Text("Stoper") },
                        )
                        FilterChip(
                            selected = tab == TimeTab.MANUAL,
                            onClick = { tab = TimeTab.MANUAL },
                            label = { Text("Ręcznie") },
                        )
                    }
                }

                if (tab == TimeTab.STOPWATCH && isToday) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = formatSeconds(elapsedSeconds),
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (stopwatch.isRunning) habitColor else MaterialTheme.colorScheme.onSurface,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (stopwatch.isRunning) {
                                FilledTonalButton(onClick = onPauseStopwatch) {
                                    Icon(Icons.Rounded.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Pauza")
                                }
                            } else {
                                FilledTonalButton(onClick = onStartStopwatch) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (stopwatch.hasTime) "Wznów" else "Start")
                                }
                            }
                            if (stopwatch.hasTime) {
                                OutlinedButton(onClick = onResetStopwatch) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset")
                                }
                            }
                        }
                        Text(
                            text = if (stopwatch.isRunning) {
                                "Stoper działa w tle — możesz zamknąć okno lub zablokować ekran."
                            } else {
                                "Czas zapisywany jest co do sekundy i doliczany do dzisiejszego wyniku."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = onDismiss) { Text("Zamknij") }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onCommitStopwatch()
                                onDismiss()
                            },
                            enabled = elapsedSeconds > 0,
                        ) {
                            Text("Zapisz (+${formatSeconds(elapsedSeconds)})")
                        }
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = manualMode == EntryMode.ADD,
                            onClick = {
                                manualMode = EntryMode.ADD
                                hoursText = ""
                                minutesText = ""
                                secondsText = ""
                            },
                            label = { Text("Dodaj czas") },
                        )
                        FilterChip(
                            selected = manualMode == EntryMode.SET,
                            onClick = {
                                manualMode = EntryMode.SET
                                val h = currentSeconds / 3600
                                val m = (currentSeconds % 3600) / 60
                                val s = currentSeconds % 60
                                hoursText = if (h > 0) h.toString() else ""
                                minutesText = if (m > 0 || h > 0) m.toString() else ""
                                secondsText = if (s > 0) s.toString() else ""
                            },
                            label = { Text("Ustaw czas") },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TimeNumberField(
                            value = hoursText,
                            onValueChange = { hoursText = it },
                            label = "Godz",
                            maxLen = 2,
                            modifier = Modifier.weight(1f),
                        )
                        TimeNumberField(
                            value = minutesText,
                            onValueChange = { minutesText = it },
                            label = "Min",
                            maxLen = 4,
                            modifier = Modifier.weight(1f),
                        )
                        TimeNumberField(
                            value = secondsText,
                            onValueChange = { secondsText = it },
                            label = "Sek",
                            maxLen = 4,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (currentSeconds > 0) {
                            TextButton(onClick = {
                                onSetSeconds(0)
                                onDismiss()
                            }) {
                                Text("Wyczyść", color = MaterialTheme.colorScheme.tertiary)
                            }
                            Spacer(Modifier.weight(1f))
                        }
                        TextButton(onClick = onDismiss) { Text("Anuluj") }
                        TextButton(
                            onClick = {
                                onSetSeconds(previewSeconds)
                                onDismiss()
                            },
                            enabled = previewSeconds != currentSeconds,
                        ) {
                            Text(if (manualMode == EntryMode.ADD) "Dodaj" else "Zapisz")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeNumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    maxLen: Int,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { input ->
            if (input.length <= maxLen && input.all(Char::isDigit)) onValueChange(input)
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    )
}
