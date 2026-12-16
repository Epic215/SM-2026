package com.example.habittracker.domain

import com.example.habittracker.data.model.Habit
import java.util.Locale

/** Internal unit markers for time-based habits (stored in seconds in goalValue / HabitEntry.value). */
const val UNIT_MINUTES = "time:min"
const val UNIT_HOURS = "time:godz"

val PRESET_QUANTITY_UNITS = listOf("szt.", "szklanek", "ml", "stron", "kaw")

fun isTimeUnit(unit: String): Boolean = unit == UNIT_MINUTES || unit == UNIT_HOURS

fun timeUnitLabel(unit: String): String = if (unit == UNIT_HOURS) "godz" else "min"

val Habit.isMeasurable: Boolean get() = goalValue != null

val Habit.isTimeBased: Boolean get() = isMeasurable && isTimeUnit(unit)

/**
 * Whether [value] marks the day for statistics and calendar:
 * - yes/no habit: any entry (> 0)
 * - positive measurable: reached daily goal (>= goalValue)
 * - negative measurable: exceeded daily limit (> goalValue, i.e. a slip)
 */
fun Habit.isMarked(value: Int): Boolean {
    val goal = goalValue ?: return value > 0
    return if (isNegative) value > goal else value >= goal
}

/** Progress ratio in 0..1 for progress bars. */
fun Habit.progressFraction(value: Int): Float {
    val goal = goalValue?.takeIf { it > 0 } ?: return if (value > 0) 1f else 0f
    return (value.coerceAtLeast(0).toFloat() / goal).coerceIn(0f, 1f)
}

/** Formats seconds as "MM:SS" or "H:MM:SS" when >= 1 hour. */
fun formatSeconds(totalSeconds: Int): String {
    val s = totalSeconds.coerceAtLeast(0)
    val hours = s / 3600
    val minutes = (s % 3600) / 60
    val seconds = s % 60
    return if (hours > 0) {
        "%d:%02d:%02d".format(hours, minutes, seconds)
    } else {
        "%02d:%02d".format(minutes, seconds)
    }
}

/** Formats the daily goal in human-friendly units for descriptions (e.g. "30 min", "2 godz", "2000 ml"). */
fun formatGoalValue(habit: Habit): String {
    val goal = habit.goalValue ?: return ""
    if (habit.isTimeBased) {
        return when {
            habit.unit == UNIT_HOURS && goal % 3600 == 0 -> "${goal / 3600} godz"
            goal % 60 == 0 -> "${goal / 60} min"
            else -> formatSeconds(goal)
        }
    }
    val suffix = if (habit.unit.isBlank()) "" else " ${habit.unit}"
    return "$goal$suffix"
}

/** E.g. "800 / 2000 ml", "14:32 / 30:00", "1 / maks. 2 kaw". */
fun formatProgress(habit: Habit, value: Int): String {
    val goal = habit.goalValue ?: return value.toString()
    val safe = value.coerceAtLeast(0)
    val prefix = if (habit.isNegative) "maks. " else ""
    if (habit.isTimeBased) {
        return "${formatSeconds(safe)} / $prefix${formatSeconds(goal)}"
    }
    val suffix = if (habit.unit.isBlank()) "" else " ${habit.unit}"
    return "$safe / $prefix$goal$suffix"
}

fun formatGoalDescription(habit: Habit): String {
    val goal = formatGoalValue(habit)
    return if (habit.isNegative) {
        "Limit dzienny: co najwyżej $goal"
    } else {
        "Cel dzienny: co najmniej $goal"
    }
}

/** Compact label that fits inside a 32dp day circle. */
fun formatCompactAmount(habit: Habit, value: Int): String {
    if (value <= 0) return ""
    if (habit.isTimeBased) {
        return when {
            value >= 3600 -> "${value / 3600}h"
            value >= 60 -> "${value / 60}m"
            else -> "${value}s"
        }
    }
    return when {
        value >= 10_000 -> "${value / 1000}k"
        value >= 1_000 && value % 1000 == 0 -> "${value / 1000}k"
        value >= 1_000 -> "%.1fk".format(Locale.US, value / 1000f)
        else -> value.toString()
    }
}

/**
 * Stopwatch state persisted in `habit_settings` so it survives screen lock, leaving the app,
 * and process death without requiring a database migration.
 */
data class StopwatchState(
    val startedAt: Long? = null,
    val accumulatedMs: Long = 0L,
) {
    val isRunning: Boolean get() = startedAt != null
    val hasTime: Boolean get() = isRunning || accumulatedMs > 0L

    fun elapsedMillis(now: Long): Long =
        accumulatedMs + (startedAt?.let { (now - it).coerceAtLeast(0L) } ?: 0L)

    fun elapsedSeconds(now: Long): Int = (elapsedMillis(now) / 1000L).toInt()

    companion object {
        const val KEY_STARTED_AT = "stopwatch.started_at"
        const val KEY_ACCUMULATED_MS = "stopwatch.accumulated_ms"

        val IDLE = StopwatchState()

        fun from(settings: Map<String, String>): StopwatchState = StopwatchState(
            startedAt = settings[KEY_STARTED_AT]?.toLongOrNull(),
            accumulatedMs = settings[KEY_ACCUMULATED_MS]?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L,
        )
    }
}
