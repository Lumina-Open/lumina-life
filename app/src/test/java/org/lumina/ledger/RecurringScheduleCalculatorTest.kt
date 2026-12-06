package org.lumina.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lumina.ledger.core.recurring.RecurringScheduleCalculator
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionType
import java.time.LocalDateTime
import java.time.YearMonth

class RecurringScheduleCalculatorTest {

    private fun sampleRule(
        dayOfMonth: Int = 10,
        hourOfDay: Int = 9,
        minute: Int = 0,
        isEnabled: Boolean = true,
        startYearMonth: String = "2026-10",
        lastExecutedYearMonth: String? = null
    ): RecurringTransaction {
        return RecurringTransaction(
            id = 1L,
            name = "Rent",
            type = TransactionType.EXPENSE,
            amountCents = 250000L,
            categoryId = 6L,
            sourceAccountId = 2L,
            dayOfMonth = dayOfMonth,
            hourOfDay = hourOfDay,
            minute = minute,
            isEnabled = isEnabled,
            startYearMonth = startYearMonth,
            lastExecutedYearMonth = lastExecutedYearMonth
        )
    }

    @Test
    fun testShortMonthDayClamping() {
        assertEquals(31, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2026, 1), 31))
        assertEquals(28, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2026, 2), 31))
        assertEquals(29, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2028, 2), 31))
        assertEquals(30, RecurringScheduleCalculator.resolveDayInMonth(YearMonth.of(2026, 4), 31))
    }

    @Test
    fun testPendingExecutionsBeforeAtAndAfterDueTime() {
        val rule = sampleRule(dayOfMonth = 6, hourOfDay = 9, minute = 0, startYearMonth = "2026-12")

        // Before due time
        val before = LocalDateTime.of(2026, 12, 6, 8, 59)
        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(rule, before).isEmpty())

        // Exactly at due time
        val exact = LocalDateTime.of(2026, 12, 6, 9, 0)
        val exactPending = RecurringScheduleCalculator.calculatePendingExecutions(rule, exact)
        assertEquals(1, exactPending.size)
        assertEquals(YearMonth.of(2026, 12), exactPending[0].yearMonth)
        assertEquals(LocalDateTime.of(2026, 12, 6, 9, 0), exactPending[0].scheduledDateTime)

        // After due time
        val after = LocalDateTime.of(2026, 12, 6, 12, 30)
        val afterPending = RecurringScheduleCalculator.calculatePendingExecutions(rule, after)
        assertEquals(1, afterPending.size)
        assertEquals(YearMonth.of(2026, 12), afterPending[0].yearMonth)
    }

    @Test
    fun testMultiMonthCatchUpInChronologicalOrder() {
        val rule = sampleRule(
            dayOfMonth = 10,
            hourOfDay = 9,
            minute = 30,
            startYearMonth = "2026-08",
            lastExecutedYearMonth = "2026-09"
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        val pending = RecurringScheduleCalculator.calculatePendingExecutions(rule, now)
        assertEquals(2, pending.size)
        assertEquals(YearMonth.of(2026, 10), pending[0].yearMonth)
        assertEquals(LocalDateTime.of(2026, 10, 10, 9, 30), pending[0].scheduledDateTime)
        assertEquals(YearMonth.of(2026, 11), pending[1].yearMonth)
        assertEquals(LocalDateTime.of(2026, 11, 10, 9, 30), pending[1].scheduledDateTime)
    }

    @Test
    fun testIdempotencyWhenCurrentMonthAlreadyExecuted() {
        val rule = sampleRule(
            dayOfMonth = 5,
            hourOfDay = 8,
            minute = 0,
            startYearMonth = "2026-10",
            lastExecutedYearMonth = "2026-12"
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(rule, now).isEmpty())
        assertEquals(
            LocalDateTime.of(2027, 1, 5, 8, 0),
            RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now)
        )
    }

    @Test
    fun testDisabledRuleProducesNoPendingAndNullNextTrigger() {
        val rule = sampleRule(
            dayOfMonth = 1,
            hourOfDay = 8,
            minute = 0,
            isEnabled = false,
            startYearMonth = "2026-10"
        )
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        assertTrue(RecurringScheduleCalculator.calculatePendingExecutions(rule, now).isEmpty())
        assertNull(RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now))
    }

    @Test
    fun testInitialStartYearMonthWhenDatePassedVsUpcoming() {
        val now = LocalDateTime.of(2026, 12, 6, 10, 0)

        // Passed today (day 6, 09:00) -> next month when includeCurrentMonthIfPassed = false
        assertTrue(RecurringScheduleCalculator.isCurrentMonthAlreadyPassed(6, 9, 0, now))
        assertEquals(
            YearMonth.of(2027, 1),
            RecurringScheduleCalculator.calculateInitialStartYearMonth(6, 9, 0, now, includeCurrentMonthIfPassed = false)
        )
        // Included when user explicitly opts to record current month
        assertEquals(
            YearMonth.of(2026, 12),
            RecurringScheduleCalculator.calculateInitialStartYearMonth(6, 9, 0, now, includeCurrentMonthIfPassed = true)
        )

        // Upcoming this month (day 15, 09:00) -> current month regardless of flag
        assertFalse(RecurringScheduleCalculator.isCurrentMonthAlreadyPassed(15, 9, 0, now))
        assertEquals(
            YearMonth.of(2026, 12),
            RecurringScheduleCalculator.calculateInitialStartYearMonth(15, 9, 0, now, includeCurrentMonthIfPassed = false)
        )
    }

    @Test
    fun testNextTriggerDateTimeAdvancesAfterCurrentMonthPasses() {
        val rule = sampleRule(dayOfMonth = 6, hourOfDay = 9, minute = 0, startYearMonth = "2026-12")
        val now = LocalDateTime.of(2026, 12, 6, 9, 1)

        assertEquals(
            LocalDateTime.of(2027, 1, 6, 9, 0),
            RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now)
        )
    }
}
