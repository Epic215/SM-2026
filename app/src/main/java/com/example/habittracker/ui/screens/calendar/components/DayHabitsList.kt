package com.example.habittracker.ui.screens.calendar.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.domain.builtin.DayOutcome
import com.example.habittracker.domain.builtin.FocusSettings
import com.example.habittracker.domain.builtin.ScreenTimeSettings
import com.example.habittracker.domain.formatCompactAmount
import com.example.habittracker.domain.formatProgress
import com.example.habittracker.domain.isMeasurable
import com.example.habittracker.domain.isNegative
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes
import com.example.habittracker.ui.screens.calendar.DayHabitItem

@Composable
fun DayHabitsList(
    items: List<DayHabitItem>,
    onToggle: (Long) -> Unit,
    onEditBuiltIn: (DayHabitItem) -> Unit,
    onEditMeasurable: (DayHabitItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) {
        Text(
            text = "Brak nawyków tego dnia",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
        return
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item ->
            DayHabitRow(
                item = item,
                onClick = {
                    when {
                        item.isBuiltIn -> onEditBuiltIn(item)
                        item.habit.isMeasurable -> onEditMeasurable(item)
                        else -> onToggle(item.habit.id)
                    }
                },
            )
        }
    }
}

@Composable
private fun DayHabitRow(item: DayHabitItem, onClick: () -> Unit) {
    val habitColor = Color(item.habit.color)
    val isNegative = item.habit.isNegative
    val colors = MaterialTheme.colorScheme
    val outcome = item.outcome
    val isPending = outcome == DayOutcome.PENDING
    val isFailure = outcome == DayOutcome.FAILURE ||
        (item.isBuiltIn && !item.marked && !isPending && outcome != DayOutcome.NEUTRAL)
    val screenLimit = if (item.habit.kind == HabitKind.SCREEN_TIME) {
        ScreenTimeSettings.from(item.settings).limitMinutes
    } else {
        null
    }
    val focusSessions = if (item.habit.kind == HabitKind.FOCUS) {
        FocusSettings.from(item.settings).sessions
    } else {
        null
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.outline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(width = 4.dp, height = 28.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(habitColor)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = item.habit.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val subtitle = when {
                    item.habit.kind == HabitKind.WAKE_UP && item.marked && item.value != null ->
                        "Wstałeś o ${formatMinutes(item.value)}"
                    item.habit.kind == HabitKind.WAKE_UP && outcome == DayOutcome.NEUTRAL && item.value != null ->
                        "Spóźnienie: ${formatMinutes(item.value)}"
                    item.habit.kind == HabitKind.WAKE_UP && isPending ->
                        "Oczekuje na wpis"
                    item.habit.kind == HabitKind.SCREEN_TIME && isPending && item.value != null && screenLimit != null ->
                        "W trakcie: ${item.value} / $screenLimit min"
                    item.habit.kind == HabitKind.SCREEN_TIME && outcome == DayOutcome.SUCCESS && item.value != null ->
                        "Limit dotrzymany: ${item.value} min"
                    item.habit.kind == HabitKind.SCREEN_TIME && outcome == DayOutcome.FAILURE && item.value != null ->
                        "Przekroczono: ${item.value} min"
                    item.habit.kind == HabitKind.FOCUS && !item.scheduled && item.value == null ->
                        "Dzień wolny"
                    item.habit.kind == HabitKind.FOCUS && outcome == DayOutcome.SUCCESS &&
                        item.value != null && focusSessions != null ->
                        "Ukończono ${item.value}/$focusSessions sesji"
                    item.habit.kind == HabitKind.FOCUS && item.value != null && focusSessions != null ->
                        "Przerwano: ${item.value}/$focusSessions sesji"
                    item.habit.kind == HabitKind.FOCUS && outcome == DayOutcome.FAILURE ->
                        "Nie rozpoczęto"
                    item.isBuiltIn && isPending -> "W trakcie dnia"
                    item.isBuiltIn -> "Brak wpisu"
                    item.habit.isMeasurable -> {
                        val base = formatProgress(item.habit, item.value ?: 0)
                        when {
                            isNegative && item.marked -> "$base · Przekroczono"
                            !isNegative && !item.scheduled -> "$base · Niezaplanowany"
                            else -> base
                        }
                    }
                    isNegative && item.marked -> "Potknięcie"
                    isNegative -> "Do unikania"
                    !item.scheduled -> "Niezaplanowany"
                    else -> null
                }
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = when {
                            isNegative && item.marked -> colors.tertiary
                            isFailure -> colors.tertiary
                            else -> colors.onSurfaceVariant
                        },
                    )
                }
            }
            val markColor = when {
                isNegative -> colors.tertiary
                isFailure -> colors.tertiary
                else -> habitColor
            }
            val showFilled = item.marked ||
                outcome == DayOutcome.NEUTRAL ||
                (item.isBuiltIn && isFailure)
            val measurableValue = if (item.habit.isMeasurable) (item.value ?: 0) else 0
            val hasPartial = item.habit.isMeasurable && !item.marked && measurableValue > 0
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .then(
                        when {
                            showFilled -> Modifier.background(markColor)
                            hasPartial -> Modifier
                                .background(habitColor.copy(alpha = 0.2f))
                                .border(1.5.dp, habitColor, CircleShape)
                            else -> Modifier.border(2.dp, habitColor.copy(alpha = 0.35f), CircleShape)
                        }
                    )
                    .clickable(onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    item.habit.isMeasurable && measurableValue > 0 -> Text(
                        text = formatCompactAmount(item.habit, measurableValue),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (item.marked) Color.White else colors.onSurface,
                        maxLines = 1,
                    )
                    showFilled -> Icon(
                        if (isNegative || isFailure || outcome == DayOutcome.NEUTRAL) {
                            Icons.Rounded.Close
                        } else {
                            Icons.Rounded.Check
                        },
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}
