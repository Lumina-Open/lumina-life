package org.lumina.ledger.core.recurring

import org.lumina.ledger.model.RecurringFrequency
import org.lumina.ledger.model.RecurringTransaction
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/**
 * Pure date/time calculator for recurring transactions supporting daily, monthly,
 * and yearly frequencies with inclusive start/end date bounds.
 */
object RecurringScheduleCalculator {

    private const val DEFAULT_MAX_CATCH_UP_COUNT = 366

    data class PendingExecution(
        val occurrenceDate: LocalDate,
        val scheduledDateTime: LocalDateTime
    )

    /**
     * Clamps [dayOfMonth] into the valid day range of [yearMonth] (1..lengthOfMonth),
     * adapting days 29-31 for shorter months and leap years.
     */
    fun resolveDayInMonth(yearMonth: YearMonth, dayOfMonth: Int): Int {
        return dayOfMonth.coerceIn(1, yearMonth.lengthOfMonth())
    }

    /**
     * Computes the exact scheduled [LocalDateTime] for [date] at [hourOfDay]:[minute].
     */
    fun scheduledDateTime(
        date: LocalDate,
        hourOfDay: Int,
        minute: Int
    ): LocalDateTime {
        return date.atTime(
            hourOfDay.coerceIn(0, 23),
            minute.coerceIn(0, 59),
            0,
            0
        )
    }

    /**
     * Returns all unexecuted occurrences for [rule] that fall within [startDate, endDate]
     * and are due on or before [now], ordered chronologically.
     */
    fun calculatePendingExecutions(
        rule: RecurringTransaction,
        now: LocalDateTime,
        maxCatchUpCount: Int = DEFAULT_MAX_CATCH_UP_COUNT
    ): List<PendingExecution> {
        if (!rule.isEnabled || maxCatchUpCount <= 0) return emptyList()

        val start = safeParseDate(rule.startDate) ?: return emptyList()
        val end = rule.endDate?.takeIf { it.isNotBlank() }?.let { safeParseDate(it) }
        if (end != null && end.isBefore(start)) return emptyList()

        val lastExecuted = rule.lastExecutedDate?.takeIf { it.isNotBlank() }?.let { safeParseDate(it) }
        val minDate = if (lastExecuted != null) {
            maxDate(start, lastExecuted.plusDays(1))
        } else {
            start
        }

        val pending = mutableListOf<PendingExecution>()
        var candidateDate = firstOccurrenceOnOrAfter(rule, minDate)

        for (i in 0 until maxCatchUpCount) {
            if (end != null && candidateDate.isAfter(end)) break
            val scheduledDt = scheduledDateTime(candidateDate, rule.hourOfDay, rule.minute)
            if (scheduledDt.isAfter(now)) break
            pending.add(PendingExecution(occurrenceDate = candidateDate, scheduledDateTime = scheduledDt))
            candidateDate = nextOccurrenceAfter(rule, candidateDate)
        }

        return pending
    }

    /**
     * Returns the next future scheduled [LocalDateTime] strictly after [now] and within
     * [startDate, endDate], or null if disabled or ended.
     */
    fun calculateNextTriggerDateTime(
        rule: RecurringTransaction,
        now: LocalDateTime
    ): LocalDateTime? {
        if (!rule.isEnabled) return null

        val start = safeParseDate(rule.startDate) ?: return null
        val end = rule.endDate?.takeIf { it.isNotBlank() }?.let { safeParseDate(it) }
        if (end != null && end.isBefore(start)) return null

        val lastExecuted = rule.lastExecutedDate?.takeIf { it.isNotBlank() }?.let { safeParseDate(it) }
        val baseMin = if (lastExecuted != null) {
            maxDate(start, lastExecuted.plusDays(1))
        } else {
            start
        }

        // Jump directly near 'now' to avoid scanning thousands of historical days
        val searchFloor = maxDate(baseMin, now.toLocalDate())
        var candidateDate = firstOccurrenceOnOrAfter(rule, searchFloor)

        for (i in 0 until 4) {
            if (end != null && candidateDate.isAfter(end)) return null
            val scheduledDt = scheduledDateTime(candidateDate, rule.hourOfDay, rule.minute)
            if (scheduledDt.isAfter(now)) {
                return scheduledDt
            }
            candidateDate = nextOccurrenceAfter(rule, candidateDate)
        }
        return null
    }

    /**
     * Returns true if [rule] has an explicit end date and no remaining pending or future triggers.
     */
    fun isEnded(rule: RecurringTransaction, now: LocalDateTime): Boolean {
        val end = rule.endDate?.takeIf { it.isNotBlank() }?.let { safeParseDate(it) } ?: return false
        val start = safeParseDate(rule.startDate) ?: return false
        if (end.isBefore(start)) return true
        val checkRule = rule.copy(isEnabled = true)
        return calculateNextTriggerDateTime(checkRule, now) == null &&
            calculatePendingExecutions(checkRule, now, maxCatchUpCount = 1).isEmpty()
    }

    fun toEpochMillis(
        dateTime: LocalDateTime,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        return dateTime.atZone(zoneId).toInstant().toEpochMilli()
    }

    fun safeParseDate(value: String): LocalDate? {
        return try {
            LocalDate.parse(value.trim())
        } catch (_: Exception) {
            null
        }
    }

    private fun firstOccurrenceOnOrAfter(rule: RecurringTransaction, minDate: LocalDate): LocalDate {
        return when (rule.frequency) {
            RecurringFrequency.DAILY -> minDate
            RecurringFrequency.MONTHLY -> {
                var ym = YearMonth.from(minDate)
                var candidate = ym.atDay(resolveDayInMonth(ym, rule.dayOfMonth))
                if (candidate.isBefore(minDate)) {
                    ym = ym.plusMonths(1)
                    candidate = ym.atDay(resolveDayInMonth(ym, rule.dayOfMonth))
                }
                candidate
            }
            RecurringFrequency.YEARLY -> {
                val month = rule.monthOfYear.coerceIn(1, 12)
                var year = minDate.year
                var ym = YearMonth.of(year, month)
                var candidate = ym.atDay(resolveDayInMonth(ym, rule.dayOfMonth))
                if (candidate.isBefore(minDate)) {
                    year += 1
                    ym = YearMonth.of(year, month)
                    candidate = ym.atDay(resolveDayInMonth(ym, rule.dayOfMonth))
                }
                candidate
            }
        }
    }

    private fun nextOccurrenceAfter(rule: RecurringTransaction, current: LocalDate): LocalDate {
        return when (rule.frequency) {
            RecurringFrequency.DAILY -> current.plusDays(1)
            RecurringFrequency.MONTHLY -> {
                val nextYm = YearMonth.from(current).plusMonths(1)
                nextYm.atDay(resolveDayInMonth(nextYm, rule.dayOfMonth))
            }
            RecurringFrequency.YEARLY -> {
                val month = rule.monthOfYear.coerceIn(1, 12)
                val nextYm = YearMonth.of(current.year + 1, month)
                nextYm.atDay(resolveDayInMonth(nextYm, rule.dayOfMonth))
            }
        }
    }

    private fun maxDate(a: LocalDate, b: LocalDate): LocalDate {
        return if (a.isAfter(b)) a else b
    }
}
