package com.example.habittracker.domain

import com.example.habittracker.data.model.FocusSession
import com.example.habittracker.data.model.FrequencyType
import com.example.habittracker.data.model.Habit
import com.example.habittracker.data.model.HabitKind
import com.example.habittracker.domain.builtin.DayOutcome
import com.example.habittracker.domain.builtin.FocusSettings
import com.example.habittracker.domain.builtin.ScreenTimeSettings
import com.example.habittracker.domain.builtin.WakeUpHabit
import com.example.habittracker.domain.builtin.WakeUpSettings
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

enum class BarTone { SUCCESS, NEUTRAL, FAILURE, EMPTY }

data class ChartDay(
    val date: LocalDate,
    val value: Float?,
    val tone: BarTone,
)

sealed interface DedicatedStats {

    val days: List<ChartDay>

    data class WakeUp(
        val averageMinutes: Int?,
        val earliestMinutes: Int?,
        val lateDays: Int,
        val currentMinimumMinutes: Int,
        val startMinutes: Int,
        val targetMinutes: Int,
        val progressToGoal: Float,
        override val days: List<ChartDay>,
    ) : DedicatedStats

    data class ScreenTime(
        val limitMinutes: Int,
        val averageMinutes: Int?,
        val totalMinutes: Int,
        val bestDayMinutes: Int?,
        /** Positive = average spare minutes under limit; negative = average minutes over limit. */
        val averageDeltaFromLimit: Int?,
        val daysOverLimit: Int,
        override val days: List<ChartDay>,
    ) : DedicatedStats

    data class Focus(
        val targetSessions: Int,
        val completedSessions: Int,
        val interruptedSessions: Int,
        val focusedMinutes: Int,
        /** Share of ended sessions that were completed; null when no sessions were ended in period. */
        val persistenceRate: Float?,
        val fullBlocks: Int,
        val partialBlocks: Int,
        override val days: List<ChartDay>,
    ) : DedicatedStats

    data class Measurable(
        val habit: Habit,
        val goal: Int,
        val total: Int,
        val averagePerDay: Int?,
        /** Maximum value in period (best day for positive, worst peak for negative). */
        val peakValue: Int?,
        /** Days reaching goal (positive) or staying within limit (negative). */
        val qualifyingDays: Int,
        val activeDaysInPeriod: Int,
        override val days: List<ChartDay>,
    ) : DedicatedStats
}

fun calculateDedicatedStats(
    habit: Habit,
    entriesByDate: Map<LocalDate, Int>,
    settings: Map<String, String>,
    focusSessions: List<FocusSession>,
    period: StatsPeriod,
    now: LocalDateTime,
): DedicatedStats? = when {
    habit.kind == HabitKind.WAKE_UP ->
        calculateWakeUpStats(habit, WakeUpSettings.from(settings), entriesByDate, period, now)
    habit.kind == HabitKind.SCREEN_TIME ->
        calculateScreenTimeStats(ScreenTimeSettings.from(settings), entriesByDate, period, now.toLocalDate())
    habit.kind == HabitKind.FOCUS ->
        calculateFocusStats(FocusSettings.from(settings), entriesByDate, focusSessions, period, now.toLocalDate())
    habit.isMeasurable ->
        calculateMeasurableStats(habit, entriesByDate, period, now.toLocalDate())
    else -> null
}

private fun daysIn(range: DateRange): List<LocalDate> =
    generateSequence(range.start) { it.plusDays(1) }
        .takeWhile { !it.isAfter(range.end) }
        .toList()

private fun calculateWakeUpStats(
    habit: Habit,
    settings: WakeUpSettings,
    entriesByDate: Map<LocalDate, Int>,
    period: StatsPeriod,
    now: LocalDateTime,
): DedicatedStats.WakeUp {
    val today = now.toLocalDate()
    val range = period.rangeContaining(today)
    val outcomesByDate = mutableMapOf<LocalDate, DayOutcome>()
    var successCount = 0
    var currentMinimum = WakeUpHabit.minimumMinutes(settings, 0)

    val evalEnd = if (habit.archived && habit.archivedOn != null && habit.archivedOn.isBefore(today)) {
        habit.archivedOn
    } else {
        today
    }
    val firstEntry = entriesByDate.keys.minByOrNull { it.toEpochDay() }
    val evalStart = if (firstEntry != null && firstEntry.isBefore(habit.startDate)) firstEntry else habit.startDate
    var cursor = evalStart
    while (!cursor.isAfter(evalEnd)) {
        val minimum = WakeUpHabit.minimumMinutes(settings, successCount)
        val outcome = WakeUpHabit.outcomeForMinimum(settings, minimum, cursor, entriesByDate[cursor], now)
        outcomesByDate[cursor] = outcome
        if (cursor == evalEnd) currentMinimum = minimum
        if (outcome == DayOutcome.SUCCESS) successCount++
        cursor = cursor.plusDays(1)
    }

    val periodEntries = entriesByDate.filterKeys { it in range && !it.isAfter(today) }
    val diff = settings.startMinutes - settings.targetMinutes
    val progress = if (diff <= 0) {
        1f
    } else {
        ((settings.startMinutes - currentMinimum).toFloat() / diff).coerceIn(0f, 1f)
    }

    val chartDays = daysIn(range).map { date ->
        val value = entriesByDate[date]
        val tone = when {
            value == null -> BarTone.EMPTY
            outcomesByDate[date] == DayOutcome.SUCCESS -> BarTone.SUCCESS
            outcomesByDate[date] == DayOutcome.NEUTRAL -> BarTone.NEUTRAL
            else -> BarTone.FAILURE
        }
        ChartDay(date, value?.toFloat(), tone)
    }

    return DedicatedStats.WakeUp(
        averageMinutes = if (periodEntries.isEmpty()) null else periodEntries.values.average().roundToInt(),
        earliestMinutes = periodEntries.values.minOrNull(),
        lateDays = outcomesByDate.count { (date, outcome) -> date in range && outcome == DayOutcome.NEUTRAL },
        currentMinimumMinutes = currentMinimum,
        startMinutes = settings.startMinutes,
        targetMinutes = settings.targetMinutes,
        progressToGoal = progress,
        days = chartDays,
    )
}

private fun calculateScreenTimeStats(
    settings: ScreenTimeSettings,
    entriesByDate: Map<LocalDate, Int>,
    period: StatsPeriod,
    today: LocalDate,
): DedicatedStats.ScreenTime {
    val range = period.rangeContaining(today)
    val periodValues = entriesByDate.filterKeys { it in range && !it.isAfter(today) }
    val avg = if (periodValues.isEmpty()) null else periodValues.values.average().roundToInt()

    val chartDays = daysIn(range).map { date ->
        val minutes = entriesByDate[date]
        val tone = when {
            minutes == null -> BarTone.EMPTY
            minutes > settings.limitMinutes -> BarTone.FAILURE
            else -> BarTone.SUCCESS
        }
        ChartDay(date, minutes?.toFloat(), tone)
    }

    return DedicatedStats.ScreenTime(
        limitMinutes = settings.limitMinutes,
        averageMinutes = avg,
        totalMinutes = periodValues.values.sum(),
        bestDayMinutes = periodValues.values.minOrNull(),
        averageDeltaFromLimit = avg?.let { settings.limitMinutes - it },
        daysOverLimit = periodValues.values.count { it > settings.limitMinutes },
        days = chartDays,
    )
}

private fun calculateFocusStats(
    settings: FocusSettings,
    entriesByDate: Map<LocalDate, Int>,
    sessions: List<FocusSession>,
    period: StatsPeriod,
    today: LocalDate,
): DedicatedStats.Focus {
    val range = period.rangeContaining(today)
    val endedInPeriod = sessions.filter { it.date in range && !it.date.isAfter(today) && it.endedAt != null }
    val completed = endedInPeriod.count { it.completed }
    val interrupted = endedInPeriod.count { !it.completed }
    val focusedMs = endedInPeriod.sumOf { session ->
        ((session.endedAt ?: session.startedAt) - session.startedAt).coerceAtLeast(0L)
    }
    val focusedMinutes = (focusedMs / 60_000L).toInt()
    val persistence = if (endedInPeriod.isEmpty()) null else completed.toFloat() / endedInPeriod.size

    val periodEntries = entriesByDate.filterKeys { it in range && !it.isAfter(today) }
    val fullBlocks = periodEntries.values.count { it >= settings.sessions }
    val partialBlocks = periodEntries.values.count { it in 1 until settings.sessions }

    val chartDays = daysIn(range).map { date ->
        val count = entriesByDate[date]
        val tone = when {
            count == null -> BarTone.EMPTY
            count >= settings.sessions -> BarTone.SUCCESS
            count > 0 -> BarTone.NEUTRAL
            else -> BarTone.FAILURE
        }
        ChartDay(date, count?.toFloat(), tone)
    }

    return DedicatedStats.Focus(
        targetSessions = settings.sessions,
        completedSessions = completed,
        interruptedSessions = interrupted,
        focusedMinutes = focusedMinutes,
        persistenceRate = persistence,
        fullBlocks = fullBlocks,
        partialBlocks = partialBlocks,
        days = chartDays,
    )
}

private fun calculateMeasurableStats(
    habit: Habit,
    entriesByDate: Map<LocalDate, Int>,
    period: StatsPeriod,
    today: LocalDate,
): DedicatedStats.Measurable {
    val goal = habit.goalValue ?: 1
    val range = period.rangeContaining(today)
    val periodEntries = entriesByDate.filterKeys { it in range && !it.isAfter(today) }.filterValues { it > 0 }
    val total = periodEntries.values.sum()

    val activeDates = if (habit.frequencyType == FrequencyType.NONE) {
        periodEntries.keys.toList()
    } else {
        daysIn(range).filter { !it.isAfter(today) && habit.isActiveOn(it) }
    }
    val average = if (activeDates.isEmpty()) null else (total.toFloat() / activeDates.size).roundToInt()

    val qualifyingDays = if (habit.isNegative) {
        activeDates.count { date -> (entriesByDate[date] ?: 0) <= goal }
    } else {
        periodEntries.values.count { it >= goal }
    }

    val chartDays = daysIn(range).map { date ->
        val value = entriesByDate[date]?.takeIf { it > 0 }
        val tone = when {
            value == null -> BarTone.EMPTY
            habit.isNegative -> if (value > goal) BarTone.FAILURE else BarTone.SUCCESS
            value >= goal -> BarTone.SUCCESS
            else -> BarTone.NEUTRAL
        }
        ChartDay(date, value?.toFloat(), tone)
    }

    return DedicatedStats.Measurable(
        habit = habit,
        goal = goal,
        total = total,
        averagePerDay = average,
        peakValue = periodEntries.values.maxOrNull(),
        qualifyingDays = qualifyingDays,
        activeDaysInPeriod = activeDates.size,
        days = chartDays,
    )
}
