package org.lumina.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.evaluateExpression
import org.lumina.ledger.ui.components.parseAmountCents

class LedgerUnitTest {

    @Test
    fun testKeypadExpressionEvaluation() {
        assertEquals("30", evaluateExpression("10+20"))
        assertEquals("15.50", evaluateExpression("20-4.5"))
        assertEquals("100", evaluateExpression("100"))
    }

    @Test
    fun testParseAmountCents() {
        assertEquals(2550L, parseAmountCents("25.50"))
        assertEquals(100L, parseAmountCents("1.00"))
        assertEquals(99L, parseAmountCents("0.99"))
        assertEquals(3000L, parseAmountCents("10+20"))
        assertEquals(1550L, parseAmountCents("20-4.5"))
    }

    @Test
    fun testAccountNetWorthCalculation() {
        val cash = AccountItem(id = 1, name = "Cash", type = AccountType.CASH, balanceCents = 50000L) // 500.00
        val bank = AccountItem(id = 2, name = "Bank", type = AccountType.BANK_CARD, balanceCents = 150000L) // 1500.00
        val credit = AccountItem(id = 3, name = "Credit Card", type = AccountType.CREDIT_CARD, balanceCents = -30000L) // -300.00 debt

        val accounts = listOf(cash, bank, credit)
        var totalAssets = 0L
        var totalLiabilities = 0L

        for (acc in accounts) {
            if (acc.balanceCents >= 0) {
                totalAssets += acc.balanceCents
            } else {
                totalLiabilities += -acc.balanceCents
            }
        }
        val netWorth = totalAssets - totalLiabilities

        assertEquals(200000L, totalAssets) // 2000.00
        assertEquals(30000L, totalLiabilities) // 300.00
        assertEquals(170000L, netWorth) // 1700.00
    }

    @Test
    fun testTransactionRecordProperties() {
        val record = TransactionRecord(
            id = 1,
            type = TransactionType.EXPENSE,
            amountCents = 3500L,
            categoryId = 1,
            sourceAccountId = 1,
            note = "Coffee at Starbucks"
        )
        assertEquals(TransactionType.EXPENSE, record.type)
        assertEquals(3500L, record.amountCents)
        assertEquals("Coffee at Starbucks", record.note)
    }
}
