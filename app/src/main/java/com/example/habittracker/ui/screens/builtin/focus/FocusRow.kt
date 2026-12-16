package com.example.habittracker.ui.screens.builtin.focus

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.domain.builtin.FocusDayState
import com.example.habittracker.domain.builtin.FocusHabit
import com.example.habittracker.domain.builtin.FocusPhase
import com.example.habittracker.domain.builtin.FocusSettings
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes
import com.example.habittracker.ui.screens.habits.BuiltInRowState
import com.example.habittracker.ui.screens.habits.components.shortLabel
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.LocalDateTime

/** "12:40" from remaining millis, rounded up to whole seconds. */
fun formatCountdown(millis: Long): String {
    val seconds = (millis + 999) / 1000
    return "%d:%02d".format(seconds / 60, seconds % 60)
}

/** Current time, refreshed every second. */
@Composable
fun rememberTicker(): Long {
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(1_000)
            value = System.currentTimeMillis()
        }
    }
    return now
}

@Composable
fun FocusRow(
    row: BuiltInRowState,
    onOpenFocus: (autoStart: Boolean) -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val settings = remember(row.settings) { FocusSettings.from(row.settings) }
    val nowMillis = rememberTicker()
    val state = FocusHabit.todayState(row.habit, row.settings, row.todayValue, LocalDateTime.now())
    val habitColor = Color(row.habit.color)
    val colors = MaterialTheme.colorScheme
    val windowEnd = formatMinutes((settings.startMinutes + settings.toleranceMinutes) % (24 * 60))

    val (status, statusColor) = when (state) {
        FocusDayState.OFF_DAY -> "Dziś wolne" to colors.onSurfaceVariant
        FocusDayState.UPCOMING ->
            "Start od ${formatMinutes(settings.startMinutes)} do $windowEnd" to colors.onSurfaceVariant
        FocusDayState.READY -> "Możesz zacząć do $windowEnd" to colors.primary
        FocusDayState.RUNNING -> {
            val start = FocusHabit.activeBlockStart(row.settings) ?: nowMillis
            when (val phase = FocusHabit.phaseAt(settings, start, nowMillis)) {
                is FocusPhase.Session ->
                    "Sesja ${phase.number}/${settings.sessions} · ${formatCountdown(phase.remainingMillis)}" to colors.primary
                is FocusPhase.Break ->
                    "Przerwa · ${formatCountdown(phase.remainingMillis)}" to colors.onSurfaceVariant
                FocusPhase.Done -> "Kończenie bloku…" to colors.onSurfaceVariant
            }
        }
        FocusDayState.FINISHED -> {
            val done = row.todayValue ?: 0
            if (done >= settings.sessions) {
                "Ukończono $done/${settings.sessions}" to colors.secondary
            } else {
                "Przerwano: $done/${settings.sessions}" to colors.tertiary
            }
        }
        FocusDayState.MISSED -> "Nie rozpoczęto" to colors.tertiary
    }

    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 4.dp, height = 44.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(habitColor)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = row.habit.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Blok o ${formatMinutes(settings.startMinutes)} · " +
                        "${settings.sessions} × ${settings.sessionMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
                Text(
                    text = status,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                )
            }
            when (state) {
                FocusDayState.READY -> FilledTonalButton(onClick = { onOpenFocus(true) }) { Text("Start") }
                FocusDayState.RUNNING -> FilledTonalButton(onClick = { onOpenFocus(false) }) { Text("Otwórz") }
                else -> Unit
            }
        }
    }
}

@Composable
fun FocusDetailsInfo(
    habit: Habit,
    settings: Map<String, String>,
    modifier: Modifier = Modifier,
) {
    val focus = remember(settings) { FocusSettings.from(settings) }
    val days = if (habit.frequencyType == FrequencyType.SPECIFIC_DAYS) habit.daysOfWeek else DayOfWeek.entries.toSet()
    Column(modifier = modifier) {
        Text(
            text = "Plan: ${focus.planText()} · ${focus.sessions} × ${focus.sessionMinutes} min, " +
                "przerwy ${focus.breakMinutes} min",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "Dni: " + DayOfWeek.entries.filter { it in days }.joinToString(", ") { it.shortLabel() },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
