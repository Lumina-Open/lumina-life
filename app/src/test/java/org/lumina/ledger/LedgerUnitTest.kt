package org.lumina.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.BudgetStatus
import org.lumina.ledger.model.DebtItem
import org.lumina.ledger.model.DebtType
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
    fun testComprehensiveNetAssetsWithLongTermDebts() {
        // 总资产: 银行存款 50万 (50,000,000 分)
        val bank = AccountItem(id = 1, name = "招商银行", type = AccountType.BANK_CARD, balanceCents = 50_000_000L)
        // 信用卡欠款: 1万元
        val credit = AccountItem(id = 2, name = "信用卡", type = AccountType.CREDIT_CARD, balanceCents = -1_000_000L)

        // 房贷负债: 剩余本金 100万元
        val mortgage = DebtItem(
            id = 1,
            name = "首套房房贷",
            type = DebtType.MORTGAGE,
            totalPrincipalCents = 120_000_000L,
            remainingPrincipalCents = 100_000_000L,
            interestRatePercent = 3.5,
            monthlyPaymentCents = 450_000L,
            dueDayOfMonth = 10,
            totalPeriods = 360,
            remainingPeriods = 300
        )

        val totalAssets = bank.balanceCents
        val accountLiabilities = -credit.balanceCents
        val debtLiabilities = mortgage.remainingPrincipalCents
        val totalLiabilities = accountLiabilities + debtLiabilities
        val netWorth = totalAssets - totalLiabilities

        assertEquals(50_000_000L, totalAssets) // 50万
        assertEquals(101_000_000L, totalLiabilities) // 101万 (100万房贷 + 1万信用卡)
        assertEquals(-51_000_000L, netWorth) // 净负债 51万

        // 资产负债率: 101万 / 50万 = 202%
        val debtRatio = (totalLiabilities.toFloat() / totalAssets.toFloat()) * 100f
        assertEquals(202f, debtRatio, 0.01f)
    }

    @Test
    fun testDebtRepaymentLogic() {
        var remainingPrincipal = 100_000_000L // 100万
        var remainingPeriods = 360
        val repayPrincipal = 500_000L // 还本金 5000 元

        // 模拟还款扣减
        remainingPrincipal -= repayPrincipal
        remainingPeriods -= 1

        assertEquals(99_500_000L, remainingPrincipal) // 99.5 万元
        assertEquals(359, remainingPeriods)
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

    @Test
    fun testBudgetStatusCalculation() {
        val totalBudget = 500000L // 5000.00
        val spentNormal = 250000L // 2500.00
        val remainingNormal = totalBudget - spentNormal
        val pctNormal = spentNormal.toFloat() / totalBudget.toFloat()

        val statusNormal = BudgetStatus(
            totalBudgetCents = totalBudget,
            spentCents = spentNormal,
            remainingCents = remainingNormal,
            usagePercentage = pctNormal,
            isOverBudget = spentNormal > totalBudget
        )

        assertEquals(250000L, statusNormal.remainingCents)
        assertEquals(0.5f, statusNormal.usagePercentage, 0.001f)
        assertFalse(statusNormal.isOverBudget)

        // Over-budget condition
        val spentOver = 600000L // 6000.00
        val statusOver = BudgetStatus(
            totalBudgetCents = totalBudget,
            spentCents = spentOver,
            remainingCents = totalBudget - spentOver,
            usagePercentage = spentOver.toFloat() / totalBudget.toFloat(),
            isOverBudget = spentOver > totalBudget
        )

        assertEquals(-100000L, statusOver.remainingCents)
        assertEquals(1.2f, statusOver.usagePercentage, 0.001f)
        assertTrue(statusOver.isOverBudget)
    }

    @Test
    fun testTransactionUpdateBalanceReversalLogic() {
        var account1Balance = 100000L // 1000.00
        var account2Balance = 200000L // 2000.00

        // 1. Initial Expense: 300.00 on Account 1
        val initialAmount = 30000L
        account1Balance -= initialAmount
        assertEquals(70000L, account1Balance)

        // 2. User edits transaction: amount changed to 500.00 and account changed to Account 2
        // Step A: Revert old transaction on Account 1
        account1Balance += initialAmount
        assertEquals(100000L, account1Balance) // Fully restored

        // Step B: Apply new transaction on Account 2
        val updatedAmount = 50000L
        account2Balance -= updatedAmount
        assertEquals(150000L, account2Balance)
    }
}
