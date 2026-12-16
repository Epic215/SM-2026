package com.example.habittracker.ui.screens.details.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.habittracker.data.model.Habit
import com.example.habittracker.domain.DedicatedStats
import com.example.habittracker.domain.StatsPeriod
import com.example.habittracker.domain.formatCompactAmount
import com.example.habittracker.domain.formatGoalValue
import com.example.habittracker.domain.formatSeconds
import com.example.habittracker.domain.isNegative
import com.example.habittracker.domain.isTimeBased
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes
import kotlin.math.roundToInt

@Composable
fun DedicatedStatsSection(
    stats: DedicatedStats,
    period: StatsPeriod,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val title = when (stats) {
            is DedicatedStats.WakeUp -> "Statystyki wstawania"
            is DedicatedStats.ScreenTime -> "Statystyki czasu w aplikacjach"
            is DedicatedStats.Focus -> "Statystyki skupienia"
            is DedicatedStats.Measurable ->
                if (stats.habit.isTimeBased) "Statystyki czasu" else "Statystyki ilościowe"
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 4.dp),
        )

        when (stats) {
            is DedicatedStats.WakeUp -> WakeUpDedicatedContent(stats, period, accent)
            is DedicatedStats.ScreenTime -> ScreenTimeDedicatedContent(stats, period, accent)
            is DedicatedStats.Focus -> FocusDedicatedContent(stats, period, accent)
            is DedicatedStats.Measurable -> MeasurableDedicatedContent(stats, period, accent)
        }
    }
}

@Composable
private fun WakeUpDedicatedContent(
    stats: DedicatedStats.WakeUp,
    period: StatsPeriod,
    accent: Color,
) {
    val inPeriod = if (period == StatsPeriod.WEEK) "w tym tygodniu" else "w tym miesiącu"
    val colors = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Postęp do celu głównego",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = "${(stats.progressToGoal * 100).roundToInt()}%",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = accent,
                )
            }
            LinearProgressIndicator(
                progress = { stats.progressToGoal },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent,
                trackColor = accent.copy(alpha = 0.15f),
            )
            Text(
                text = "Start ${formatMinutes(stats.startMinutes)} → teraz ${formatMinutes(stats.currentMinimumMinutes)} " +
                    "(cel ${formatMinutes(stats.targetMinutes)})",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }

    TilePairs(
        tiles = listOf(
            "Średnia $inPeriod" to (stats.averageMinutes?.let(::formatMinutes) ?: "—"),
            "Najwcześniej" to (stats.earliestMinutes?.let(::formatMinutes) ?: "—"),
            "Spóźnienia $inPeriod" to stats.lateDays.toString(),
            "Dzisiejszy cel min." to formatMinutes(stats.currentMinimumMinutes),
        ),
        accent = accent,
    )

    WakeUpLineChart(
        days = stats.days,
        targetMinutes = stats.targetMinutes,
        currentMinimumMinutes = stats.currentMinimumMinutes,
        habitColor = accent,
    )
}

@Composable
private fun ScreenTimeDedicatedContent(
    stats: DedicatedStats.ScreenTime,
    period: StatsPeriod,
    accent: Color,
) {
    val inPeriod = if (period == StatsPeriod.WEEK) "w tym tygodniu" else "w tym miesiącu"
    val deltaText = stats.averageDeltaFromLimit?.let { delta ->
        if (delta >= 0) "+${delta} min zapasu" else "${delta} min ponad"
    } ?: "—"

    TilePairs(
        tiles = listOf(
            "Średnio dziennie" to (stats.averageMinutes?.let(::formatDurationMinutes) ?: "—"),
            "Łącznie $inPeriod" to formatDurationMinutes(stats.totalMinutes),
            "Najlepszy dzień" to (stats.bestDayMinutes?.let(::formatDurationMinutes) ?: "—"),
            "Względem limitu" to deltaText,
        ),
        accent = accent,
    )

    HabitBarChart(
        title = "Czas dziennie",
        legend = "Limit: ${stats.limitMinutes} min",
        days = stats.days,
        targetValue = stats.limitMinutes.toFloat(),
        formatY = { "${it.roundToInt()}m" },
        habitColor = accent,
    )
}

@Composable
private fun FocusDedicatedContent(
    stats: DedicatedStats.Focus,
    period: StatsPeriod,
    accent: Color,
) {
    val inPeriod = if (period == StatsPeriod.WEEK) "w tym tygodniu" else "w tym miesiącu"
    val persistenceText = stats.persistenceRate?.let { "${(it * 100).roundToInt()}%" } ?: "—"
    val blocksLabel = if (stats.partialBlocks > 0) {
        "${stats.fullBlocks} (+${stats.partialBlocks} częśc.)"
    } else {
        stats.fullBlocks.toString()
    }

    TilePairs(
        tiles = listOf(
            "Sesje $inPeriod" to stats.completedSessions.toString(),
            "Czas skupienia" to formatDurationMinutes(stats.focusedMinutes),
            "Wytrwałość (${stats.interruptedSessions} przer.)" to persistenceText,
            "Pełne bloki $inPeriod" to blocksLabel,
        ),
        accent = accent,
    )

    HabitBarChart(
        title = "Ukończone sesje dziennie",
        legend = "Cel: ${stats.targetSessions} sesji",
        days = stats.days,
        targetValue = stats.targetSessions.toFloat(),
        formatY = { it.roundToInt().toString() },
        habitColor = accent,
    )
}

@Composable
private fun MeasurableDedicatedContent(
    stats: DedicatedStats.Measurable,
    period: StatsPeriod,
    accent: Color,
) {
    val habit = stats.habit
    val inPeriod = if (period == StatsPeriod.WEEK) "w tym tygodniu" else "w tym miesiącu"

    val tiles = if (habit.isNegative) {
        listOf(
            "Łącznie $inPeriod" to formatMeasurableMetric(habit, stats.total),
            "Średnio dziennie" to (stats.averagePerDay?.let { formatMeasurableMetric(habit, it) } ?: "—"),
            "Najwyższy dzień" to (stats.peakValue?.let { formatMeasurableMetric(habit, it) } ?: "—"),
            "Dni w limicie" to "${stats.qualifyingDays}/${stats.activeDaysInPeriod}",
        )
    } else {
        listOf(
            "Suma $inPeriod" to formatMeasurableMetric(habit, stats.total),
            "Średnio dziennie" to (stats.averagePerDay?.let { formatMeasurableMetric(habit, it) } ?: "—"),
            "Najlepszy dzień" to (stats.peakValue?.let { formatMeasurableMetric(habit, it) } ?: "—"),
            "Dni z celem" to "${stats.qualifyingDays}/${stats.activeDaysInPeriod}",
        )
    }

    TilePairs(tiles = tiles, accent = accent)

    val legendPrefix = if (habit.isNegative) "Limit" else "Cel"
    HabitBarChart(
        title = if (habit.isTimeBased) "Czas dziennie" else "Wyniki dzienne",
        legend = "$legendPrefix: ${formatGoalValue(habit)}",
        days = stats.days,
        targetValue = stats.goal.toFloat(),
        formatY = { v -> formatCompactAmount(habit, v.roundToInt()).ifEmpty { "0" } },
        habitColor = accent,
    )
}

@Composable
private fun TilePairs(tiles: List<Pair<String, String>>, accent: Color) {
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

private fun formatDurationMinutes(minutes: Int): String {
    val safe = minutes.coerceAtLeast(0)
    val h = safe / 60
    val m = safe % 60
    return when {
        h == 0 -> "$m min"
        m == 0 -> "$h h"
        else -> "$h h $m min"
    }
}

private fun formatMeasurableMetric(habit: Habit, value: Int): String {
    if (habit.isTimeBased) return formatSeconds(value)
    val suffix = if (habit.unit.isBlank()) "" else " ${habit.unit}"
    return "$value$suffix"
}
