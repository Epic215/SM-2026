package com.example.habittracker.ui.screens.details.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.habittracker.domain.BarTone
import com.example.habittracker.domain.ChartDay
import com.example.habittracker.ui.screens.builtin.wakeup.formatMinutes
import com.example.habittracker.ui.screens.habits.components.shortLabel

private val ChartHeight = 156.dp
private val YAxisWidth = 46.dp

@Composable
fun HabitBarChart(
    title: String,
    legend: String,
    days: List<ChartDay>,
    targetValue: Float?,
    formatY: (Float) -> String,
    habitColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val dataMax = days.mapNotNull { it.value }.maxOrNull() ?: 0f
    val scaleMax = maxOf(dataMax, targetValue ?: 0f, 1f) * 1.15f
    val hasAnyData = days.any { it.value != null }

    ChartCard(title = title, legend = legend, modifier = modifier) {
        Row(modifier = Modifier.fillMaxWidth()) {
            YAxisLabels(
                top = formatY(scaleMax),
                middle = formatY(scaleMax / 2f),
                bottom = "0",
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(ChartHeight),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val gridColor = colors.outline.copy(alpha = 0.45f)
                    drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())

                    val count = days.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * if (count <= 7) 0.55f else 0.7f).coerceAtLeast(3f)
                    val radius = (barWidth / 3f).coerceAtMost(8f)

                    days.forEachIndexed { index, day ->
                        val v = day.value ?: return@forEachIndexed
                        val left = index * slotWidth + (slotWidth - barWidth) / 2f
                        val barColor = when (day.tone) {
                            BarTone.SUCCESS -> habitColor
                            BarTone.NEUTRAL -> habitColor.copy(alpha = 0.45f)
                            BarTone.FAILURE -> colors.tertiary
                            BarTone.EMPTY -> colors.outline
                        }
                        val barHeight = if (v <= 0f) {
                            4.dp.toPx()
                        } else {
                            ((v / scaleMax).coerceIn(0f, 1f) * size.height).coerceAtLeast(4.dp.toPx())
                        }
                        drawRoundRect(
                            color = barColor,
                            topLeft = Offset(left, size.height - barHeight),
                            size = Size(barWidth, barHeight),
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    }

                    if (targetValue != null && targetValue > 0f) {
                        val y = size.height - ((targetValue / scaleMax).coerceIn(0f, 1f) * size.height)
                        drawLine(
                            color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        )
                    }
                }
                if (!hasAnyData) {
                    Text(
                        text = "Brak wpisów w tym okresie",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        XAxisLabels(days = days)
    }
}

@Composable
fun WakeUpLineChart(
    days: List<ChartDay>,
    targetMinutes: Int,
    currentMinimumMinutes: Int,
    habitColor: Color,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val recorded = days.mapNotNull { it.value?.toInt() }
    val all = recorded + listOf(targetMinutes, currentMinimumMinutes)
    val minY = (((all.min() - 20).coerceAtLeast(0)) / 15) * 15
    val rawMax = (((all.max() + 20).coerceAtMost(24 * 60) + 14) / 15) * 15
    val maxY = maxOf(rawMax, minY + 60)
    val span = (maxY - minY).toFloat()

    ChartCard(
        title = "Godzina wstawania",
        legend = "Cel ${formatMinutes(targetMinutes)} · Min ${formatMinutes(currentMinimumMinutes)}",
        modifier = modifier,
    ) {
        Row(modifier = Modifier.fillMaxWidth()) {
            YAxisLabels(
                top = formatMinutes(maxY.coerceAtMost(23 * 60 + 59)),
                middle = formatMinutes((minY + maxY) / 2),
                bottom = formatMinutes(minY),
            )
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(ChartHeight),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    fun yOf(minutes: Float): Float =
                        size.height * (1f - ((minutes - minY) / span).coerceIn(0f, 1f))

                    val gridColor = colors.outline.copy(alpha = 0.45f)
                    drawLine(gridColor, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())

                    val targetY = yOf(targetMinutes.toFloat())
                    drawLine(
                        color = colors.secondary.copy(alpha = 0.8f),
                        start = Offset(0f, targetY),
                        end = Offset(size.width, targetY),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                    )
                    if (currentMinimumMinutes != targetMinutes) {
                        val minLineY = yOf(currentMinimumMinutes.toFloat())
                        drawLine(
                            color = habitColor.copy(alpha = 0.65f),
                            start = Offset(0f, minLineY),
                            end = Offset(size.width, minLineY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                        )
                    }

                    val count = days.size.coerceAtLeast(1)
                    val slotWidth = size.width / count
                    val points = days.mapIndexedNotNull { index, day ->
                        val v = day.value ?: return@mapIndexedNotNull null
                        val center = Offset(index * slotWidth + slotWidth / 2f, yOf(v))
                        center to day.tone
                    }

                    for (i in 0 until points.lastIndex) {
                        drawLine(
                            color = habitColor.copy(alpha = 0.65f),
                            start = points[i].first,
                            end = points[i + 1].first,
                            strokeWidth = 2.5.dp.toPx(),
                        )
                    }
                    val dotRadius = if (count <= 7) 5.dp.toPx() else 3.5.dp.toPx()
                    points.forEach { (center, tone) ->
                        val dotColor = when (tone) {
                            BarTone.SUCCESS -> colors.secondary
                            BarTone.NEUTRAL -> habitColor
                            BarTone.FAILURE -> colors.tertiary
                            BarTone.EMPTY -> colors.outline
                        }
                        drawCircle(color = dotColor, radius = dotRadius, center = center)
                    }
                }
                if (recorded.isEmpty()) {
                    Text(
                        text = "Brak wpisów w tym okresie",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        XAxisLabels(days = days)
    }
}

@Composable
private fun ChartCard(
    title: String,
    legend: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (legend.isNotBlank()) {
                    Text(
                        text = legend,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            content()
        }
    }
}

@Composable
private fun YAxisLabels(top: String, middle: String, bottom: String) {
    Column(
        modifier = Modifier
            .width(YAxisWidth)
            .height(ChartHeight),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.End,
    ) {
        val style = MaterialTheme.typography.labelSmall
        val color = MaterialTheme.colorScheme.onSurfaceVariant
        Text(text = top, style = style, color = color, maxLines = 1)
        Text(text = middle, style = style, color = color, maxLines = 1)
        Text(text = bottom, style = style, color = color, maxLines = 1)
    }
}

@Composable
private fun XAxisLabels(days: List<ChartDay>) {
    if (days.isEmpty()) return
    val style = MaterialTheme.typography.labelSmall
    val color = MaterialTheme.colorScheme.onSurfaceVariant

    Row(modifier = Modifier.fillMaxWidth()) {
        Spacer(Modifier.width(YAxisWidth + 6.dp))
        if (days.size <= 7) {
            Row(modifier = Modifier.weight(1f)) {
                days.forEach { day ->
                    Text(
                        text = day.date.dayOfWeek.shortLabel(),
                        style = style,
                        color = color,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        } else {
            val markers = listOf(0, 7, 14, 21, days.lastIndex).distinct().filter { it in days.indices }
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                markers.forEach { idx ->
                    Text(
                        text = days[idx].date.dayOfMonth.toString(),
                        style = style,
                        color = color,
                    )
                }
            }
        }
    }
}
