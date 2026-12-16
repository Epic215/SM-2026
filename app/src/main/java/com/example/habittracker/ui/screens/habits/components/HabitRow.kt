package com.example.habittracker.ui.screens.habits.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.domain.formatCompactAmount
import com.example.habittracker.domain.formatProgress
import com.example.habittracker.domain.formatSeconds
import com.example.habittracker.domain.isMarked
import com.example.habittracker.domain.isMeasurable
import com.example.habittracker.domain.isNegative
import com.example.habittracker.domain.isTimeBased
import com.example.habittracker.domain.progressFraction
import com.example.habittracker.ui.screens.habits.DayCell
import com.example.habittracker.ui.screens.habits.HabitRowState
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDate

internal val DayCellWidth = 40.dp
internal val RowStartPadding = 12.dp
internal val RowEndPadding = 8.dp

internal fun DayOfWeek.shortLabel(): String = when (this) {
    DayOfWeek.MONDAY -> "Pn"
    DayOfWeek.TUESDAY -> "Wt"
    DayOfWeek.WEDNESDAY -> "Śr"
    DayOfWeek.THURSDAY -> "Cz"
    DayOfWeek.FRIDAY -> "Pt"
    DayOfWeek.SATURDAY -> "So"
    DayOfWeek.SUNDAY -> "Nd"
}

internal fun dayCountText(count: Int): String = if (count == 1) "1 dzień" else "$count dni"

@Composable
fun HabitRow(
    row: HabitRowState,
    today: LocalDate,
    onToggle: (LocalDate) -> Unit,
    onEditMeasurable: (LocalDate) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val habitColor = Color(row.habit.color)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column {
            Row(
                modifier = Modifier.padding(
                    start = RowStartPadding,
                    end = RowEndPadding,
                    top = 12.dp,
                    bottom = 12.dp,
                ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ColorBar(habitColor)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = row.habit.name,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = row.frequencyLabel(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                row.days.forEach { day ->
                    Box(Modifier.width(DayCellWidth), contentAlignment = Alignment.Center) {
                        DayCircle(
                            habit = row.habit,
                            day = day,
                            habitColor = habitColor,
                            onClick = {
                                if (row.habit.isMeasurable) onEditMeasurable(day.date) else onToggle(day.date)
                            },
                        )
                    }
                }
            }

            if (row.habit.isMeasurable) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                MeasurableTodayBar(
                    row = row,
                    habitColor = habitColor,
                    onAction = { onEditMeasurable(today) },
                )
            }
        }
    }
}

@Composable
private fun MeasurableTodayBar(
    row: HabitRowState,
    habitColor: Color,
    onAction: () -> Unit,
) {
    val habit = row.habit
    val colors = MaterialTheme.colorScheme
    val stopwatch = row.stopwatch

    val nowMillis by produceState(System.currentTimeMillis(), stopwatch.isRunning) {
        value = System.currentTimeMillis()
        while (stopwatch.isRunning) {
            delay(500)
            value = System.currentTimeMillis()
        }
    }
    val elapsed = if (habit.isTimeBased) stopwatch.elapsedSeconds(nowMillis) else 0
    val liveValue = row.todayValue + elapsed
    val isExceeded = habit.isNegative && habit.isMarked(liveValue)
    val isReached = !habit.isNegative && habit.isMarked(liveValue)
    val barColor = if (isExceeded) colors.tertiary else habitColor

    val statusText = when {
        habit.isTimeBased && stopwatch.isRunning ->
            "Stoper: ${formatSeconds(elapsed)} · Dziś: ${formatProgress(habit, row.todayValue)}"
        habit.isTimeBased && stopwatch.hasTime ->
            "Pauza: ${formatSeconds(elapsed)} · Dziś: ${formatProgress(habit, row.todayValue)}"
        else -> "Dziś: ${formatProgress(habit, row.todayValue)}"
    }
    val statusColor = when {
        isExceeded -> colors.tertiary
        habit.isTimeBased && stopwatch.isRunning -> colors.primary
        isReached -> colors.secondary
        else -> colors.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Text(
                text = statusText,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (stopwatch.isRunning || isExceeded || isReached) {
                    FontWeight.Medium
                } else {
                    FontWeight.Normal
                },
                color = statusColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LinearProgressIndicator(
                progress = { habit.progressFraction(liveValue) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp)),
                color = barColor,
                trackColor = barColor.copy(alpha = 0.15f),
            )
        }
        Spacer(Modifier.width(12.dp))
        FilledTonalButton(
            onClick = onAction,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
            modifier = Modifier.height(34.dp),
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
            Text(
                text = if (habit.isTimeBased) "Stoper" else "Dodaj",
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}

@Composable
private fun ColorBar(color: Color) {
    Box(
        Modifier
            .size(width = 4.dp, height = 32.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(color)
    )
}

@Composable
private fun DayCircle(
    habit: Habit,
    day: DayCell,
    habitColor: Color,
    onClick: () -> Unit,
) {
    val isNegative = habit.isNegative
    val isMeasurable = habit.isMeasurable
    val hasPartial = isMeasurable && !day.done && day.value > 0
    val markColor = if (isNegative) MaterialTheme.colorScheme.tertiary else habitColor

    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .then(
                when {
                    day.done -> Modifier.background(markColor)
                    hasPartial -> Modifier
                        .background(habitColor.copy(alpha = 0.2f))
                        .border(1.5.dp, habitColor, CircleShape)
                    day.scheduled -> Modifier.border(2.dp, habitColor.copy(alpha = 0.35f), CircleShape)
                    else -> Modifier
                }
            ),
        contentAlignment = Alignment.Center,
    ) {
        when {
            isMeasurable && day.value > 0 -> Text(
                text = formatCompactAmount(habit, day.value),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (day.done) Color.White else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            day.done -> Icon(
                if (isNegative) Icons.Rounded.Close else Icons.Rounded.Check,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
            !day.scheduled -> Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outline)
            )
        }
    }
}

private fun HabitRowState.frequencyLabel(): String {
    if (habit.isNegative) return "${dayCountText(daysSinceLastSlip ?: 0)} bez potknięcia"
    return when (habit.frequencyType) {
        FrequencyType.DAILY -> "Codziennie"
        FrequencyType.TIMES_PER_WEEK -> "$doneThisWeek/${habit.target} w tym tygodniu"
        FrequencyType.SPECIFIC_DAYS -> habit.daysOfWeek.sorted().joinToString(", ") { it.shortLabel() }
        FrequencyType.NONE -> "W tym tygodniu: $doneThisWeek×"
    }
}
