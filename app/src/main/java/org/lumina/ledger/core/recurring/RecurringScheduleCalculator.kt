package org.lumina.ledger.core.recurring

import org.lumina.ledger.model.RecurringTransaction
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Pure date/time calculator for monthly recurring transactions.
 * All methods operate deterministically on [LocalDateTime] and [YearMonth].
 */
object RecurringScheduleCalculator {

    private const val DEFAULT_MAX_CATCH_UP_MONTHS = 60

    data class PendingExecution(
        val yearMonth: YearMonth,
        val scheduledDateTime: LocalDateTime
    )

    /**
     * Clamps [dayOfMonth] into the valid day range of [yearMonth] (1..lengthOfMonth),
     * automatically adapting days 29-31 for shorter months such as February or April.
     */
    fun resolveDayInMonth(yearMonth: YearMonth, dayOfMonth: Int): Int {
        return dayOfMonth.coerceIn(1, yearMonth.lengthOfMonth())
    }

    /**
     * Computes the exact scheduled [LocalDateTime] for [yearMonth] with clamped day and time.
     */
    fun scheduledDateTime(
        yearMonth: YearMonth,
        dayOfMonth: Int,
        hourOfDay: Int,
        minute: Int
    ): LocalDateTime {
        val day = resolveDayInMonth(yearMonth, dayOfMonth)
        return yearMonth.atDay(day).atTime(
            hourOfDay.coerceIn(0, 23),
            minute.coerceIn(0, 59),
            0,
            0
        )
    }

    /**
     * Returns true if the scheduled date/time in [now]'s month has already arrived or passed.
     */
    fun isCurrentMonthAlreadyPassed(
        dayOfMonth: Int,
        hourOfDay: Int,
        minute: Int,
        now: LocalDateTime
    ): Boolean {
        val currentYm = YearMonth.from(now)
        val currentScheduled = scheduledDateTime(currentYm, dayOfMonth, hourOfDay, minute)
        return !currentScheduled.isAfter(now)
    }

    /**
     * Determines the starting [YearMonth] when creating a new rule.
     * If the scheduled time in the current month has already passed and [includeCurrentMonthIfPassed]
     * is false, starts from next month to avoid unexpected immediate backfill.
     */
    fun calculateInitialStartYearMonth(
        dayOfMonth: Int,
        hourOfDay: Int,
        minute: Int,
        now: LocalDateTime,
        includeCurrentMonthIfPassed: Boolean
    ): YearMonth {
        val currentYm = YearMonth.from(now)
        return if (isCurrentMonthAlreadyPassed(dayOfMonth, hourOfDay, minute, now) && !includeCurrentMonthIfPassed) {
            currentYm.plusMonths(1)
        } else {
            currentYm
        }
    }

    /**
     * Returns all unexecuted monthly occurrences for [rule] that are due on or before [now],
     * ordered chronologically.
     */
    fun calculatePendingExecutions(
        rule: RecurringTransaction,
        now: LocalDateTime,
        maxCatchUpMonths: Int = DEFAULT_MAX_CATCH_UP_MONTHS
    ): List<PendingExecution> {
        if (!rule.isEnabled || maxCatchUpMonths <= 0) return emptyList()

        var candidateYm = resolveFirstCandidateYearMonth(rule) ?: return emptyList()
        val pending = mutableListOf<PendingExecution>()

        for (i in 0 until maxCatchUpMonths) {
            val scheduledDt = scheduledDateTime(candidateYm, rule.dayOfMonth, rule.hourOfDay, rule.minute)
            if (scheduledDt.isAfter(now)) {
                break
            }
            pending.add(PendingExecution(yearMonth = candidateYm, scheduledDateTime = scheduledDt))
            candidateYm = candidateYm.plusMonths(1)
        }

        return pending
    }

    /**
     * Returns the next future scheduled [LocalDateTime] strictly after [now], or null if disabled.
     */
    fun calculateNextTriggerDateTime(
        rule: RecurringTransaction,
        now: LocalDateTime,
        maxSearchMonths: Int = DEFAULT_MAX_CATCH_UP_MONTHS + 1
    ): LocalDateTime? {
        if (!rule.isEnabled) return null

        var candidateYm = resolveFirstCandidateYearMonth(rule) ?: YearMonth.from(now)
        for (i in 0 until maxSearchMonths) {
            val scheduledDt = scheduledDateTime(candidateYm, rule.dayOfMonth, rule.hourOfDay, rule.minute)
            if (scheduledDt.isAfter(now)) {
                return scheduledDt
            }
            candidateYm = candidateYm.plusMonths(1)
        }

        // Fallback if candidateYm was far in the past beyond maxSearchMonths
        val currentYm = YearMonth.from(now)
        val thisMonthDt = scheduledDateTime(currentYm, rule.dayOfMonth, rule.hourOfDay, rule.minute)
        return if (thisMonthDt.isAfter(now)) {
            thisMonthDt
        } else {
            scheduledDateTime(currentYm.plusMonths(1), rule.dayOfMonth, rule.hourOfDay, rule.minute)
        }
    }

    fun toEpochMillis(
        dateTime: LocalDateTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return dateTime.atZone(zoneId).toInstant().toEpochMilli()
    }

    private fun resolveFirstCandidateYearMonth(rule: RecurringTransaction): YearMonth? {
        val lastExecuted = rule.lastExecutedYearMonth?.takeIf { it.isNotBlank() }?.let { safeParseYearMonth(it) }
        if (lastExecuted != null) {
            return lastExecuted.plusMonths(1)
        }
        return safeParseYearMonth(rule.startYearMonth)
    }

    private fun safeParseYearMonth(value: String): YearMonth? {
        return try {
            YearMonth.parse(value.trim())
        } catch (_: Exception) {
            null
        }
    }
}
