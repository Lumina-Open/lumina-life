package org.lumina.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lumina.ledger.core.recurring.RecurringScheduleCalculator
import org.lumina.ledger.model.RecurringFrequency
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

class RecurringScheduleCalculatorTest {

    private fun sampleRule(
        frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
        monthOfYear: Int = 1,
        dayOfMonth: Int = 10,
        hourOfDay: Int = 9,
        minute: Int = 0,
        isEnabled: Boolean = true,
        startDate: String = "2026-10-01",
        endDate: String? = null,
        lastExecutedDate: String? = null
    ): RecurringTransaction {
        return RecurringTransaction(
            id = 1L,
            name = "Periodic Entry",
            type = TransactionType.EXPENSE,
            amountCents = 250000L,
            categoryId = 6L,
            sourceAccountId = 2L,
            frequency = frequency,
            monthOfYear = monthOfYear,
            dayOfMonth = dayOfMonth,
            hourOfDay = hourOfDay,
            minute = minute,
            isEnabled = isEnabled,
            startDate = startDate,
            endDate = endDate,
            lastExecutedDate = lastExecutedDate
        )
    }

    @Test
    fun testShortMonthAndLeapYearDayClamping() {
        assertEquals(31, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2026, 1), 31))
        assertEquals(28, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2026, 2), 31))
        assertEquals(29, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2028, 2), 31))
        assertEquals(30, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2026, 4), 31))
    }

    @Test
    fun testDailyScheduleWithEndDateBounds() {
        val rule = sampleRule(
            frequency = RecurringFrequency.DAILY,
            hourOfDay = 8,
            minute = 30,
            startDate = "2026-12-03",
            endDate = "2026-12-05"
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        val pending = RecurringScheduleCalculator.calculatePendingExecutions(rule, now)
        assertEquals(3, pending.size)
        assertEquals(LocalDate.of(2026, 12, 3), pending[0].occurrenceDate)
        assertEquals(LocalDate.of(2026, 12, 4), pending[1].occurrenceDate)
        assertEquals(LocalDate.of(2026, 12, 5), pending[2].occurrenceDate)

        // After final occurrence is recorded, no next trigger and isEnded == true
        val completedRule = rule.copy(lastExecutedDate = "2026-12-05")
        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(completedRule, now).isEmpty())
        assertNull(RecurringScheduleCalculator.calculateNextTriggerDateTime(completedRule, now))
        assertTrue(RecurringScheduleCalculator.isEnded(completedRule, now))
    }

    @Test
    fun testMonthlyCatchUpAndIdempotency() {
        val rule = sampleRule(
            frequency = RecurringFrequency.MONTHLY,
            dayOfMonth = 10,
            hourOfDay = 9,
            minute = 30,
            startDate = "2026-08-01",
            endDate = null,
            lastExecutedDate = "2026-09-10"
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        val pending = RecurringScheduleCalculator.calculatePendingExecutions(rule, now)
        assertEquals(2, pending.size)
        assertEquals(LocalDate.of(2026, 10, 10), pending[0].occurrenceDate)
        assertEquals(LocalDateTime.of(2026, 10, 10, 9, 30), pending[0].scheduledDateTime)
        assertEquals(LocalDate.of(2026, 11, 10), pending[1].occurrenceDate)
        assertEquals(LocalDateTime.of(2026, 11, 10, 9, 30), pending[1].scheduledDateTime)

        // Next trigger for never-ending monthly rule
        assertEquals(
            LocalDateTime.of(2026, 12, 10, 9, 30),
            RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now)
        )
        assertFalse(RecurringScheduleCalculator.isEnded(rule, now))

        // Idempotent when 2026-12-10 is already recorded
        val decDone = rule.copy(dayOfMonth = 5, lastExecutedDate = "2026-12-05")
        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(decDone, now).isEmpty())
        assertEquals(
            LocalDateTime.of(2027, 1, 5, 9, 30),
            RecurringScheduleCalculator.calculateNextTriggerDateTime(decDone, now)
        )
    }

    @Test
    fun testYearlyScheduleIncludingLeapDayClamping() {
        val rule = sampleRule(
            frequency = RecurringFrequency.YEARLY,
            monthOfYear = 2,
            dayOfMonth = 29,
            hourOfDay = 9,
            minute = 33,
            startDate = "2026-01-01",
            endDate = null
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        // 2026 is not a leap year -> 2026-02-28 was due
        val pending = RecurringScheduleCalculator.calculatePendingExecutions(rule, now)
        assertEquals(1, pending.size)
        assertEquals(LocalDate.of(2026, 2, 28), pending[0].occurrenceDate)

        // Next trigger after 2026-02-28 executed is 2027-02-28, then 2028-02-29
        val after2026 = rule.copy(lastExecutedDate = "2026-02-28")
        assertEquals(
            LocalDateTime.of(2027, 2, 28, 9, 33),
            RecurringScheduleCalculator.calculateNextTriggerDateTime(after2026, now)
        )

        val nowIn2027 = LocalDateTime.of(2027, 3, 1, 10, 0)
        val after2027 = rule.copy(lastExecutedDate = "2027-02-28")
        assertEquals(
            LocalDateTime.of(2028, 2, 29, 9, 33),
            RecurringScheduleCalculator.calculateNextTriggerDateTime(after2027, nowIn2027)
        )
    }

    @Test
    fun testEndDateBeforeStartDateYieldsNoTriggers() {
        val rule = sampleRule(
            frequency = RecurringFrequency.DAILY,
            startDate = "2026-12-10",
            endDate = "2026-12-05"
        )
        val now = LocalDateTime.of(2026, 12, 12, 10, 0)

        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(rule, now).isEmpty())
        assertNull(RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now))
        assertTrue(RecurringScheduleCalculator.isEnded(rule, now))
    }

    @Test
    fun testDisabledRuleProducesNoPendingAndNullNextTrigger() {
        val rule = sampleRule(
            frequency = RecurringFrequency.MONTHLY,
            dayOfMonth = 1,
            hourOfDay = 8,
            minute = 0,
            isEnabled = false,
            startDate = "2026-10-01"
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(rule, now).isEmpty())
        assertNull(RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now))
    }
}
