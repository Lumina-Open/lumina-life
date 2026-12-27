package org.lumina.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.BudgetStatus
import org.lumina.ledger.model.CategoryBreakdown
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.DebtItem
import org.lumina.ledger.model.DebtType
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.model.formatCategoryDisplayName
import org.lumina.ledger.ui.components.evaluateExpression
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.screens.accounts.canDeleteAccount
import org.lumina.ledger.ui.screens.accounts.countRelatedTransactions
import org.lumina.ledger.ui.screens.accounts.formatAccountBalanceForInput
import org.lumina.ledger.ui.screens.accounts.moveListItem
import org.lumina.ledger.ui.screens.accounts.parseSignedBalanceCents
import org.lumina.ledger.ui.screens.entry.localTimestampToUtcDatePickerMillis
import org.lumina.ledger.ui.screens.entry.utcDatePickerMillisToLocalTimestamp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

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

    @Test
    fun testTwoLevelCategoryDisplayFormatting() {
        val parent = CategoryItem(
            id = 1L,
            name = "餐饮美食",
            type = TransactionType.EXPENSE,
            iconName = "restaurant",
            colorHex = "#F59E0B",
            parentId = null
        )
        val child = CategoryItem(
            id = 10L,
            name = "咖啡奶茶",
            type = TransactionType.EXPENSE,
            iconName = "local_cafe",
            colorHex = "#F59E0B",
            parentId = 1L
        )
        val map = mapOf(1L to parent, 10L to child)

        assertEquals("餐饮美食", formatCategoryDisplayName(parent, map))
        assertEquals("餐饮美食 · 咖啡奶茶", formatCategoryDisplayName(child, map))
        assertEquals("未分类", formatCategoryDisplayName(null, map))
    }

    @Test
    fun testLevelOneBreakdownWithSubcategoryDrillDown() {
        val food = CategoryItem(1L, "餐饮美食", TransactionType.EXPENSE, "restaurant", "#F59E0B", parentId = null)
        val breakfast = CategoryItem(11L, "早餐", TransactionType.EXPENSE, "bakery_dining", "#F59E0B", parentId = 1L)
        val coffee = CategoryItem(12L, "咖啡奶茶", TransactionType.EXPENSE, "local_cafe", "#F59E0B", parentId = 1L)

        val sub1 = CategoryBreakdown(coffee, totalCents = 3000L, percentage = 0.6f, transactionCount = 1)
        val sub2 = CategoryBreakdown(breakfast, totalCents = 2000L, percentage = 0.4f, transactionCount = 1)
        val level1 = CategoryBreakdown(
            category = food,
            totalCents = 5000L,
            percentage = 1.0f,
            transactionCount = 2,
            subBreakdowns = listOf(sub1, sub2)
        )

        assertEquals(2, level1.subBreakdowns.size)
        assertEquals(5000L, level1.subBreakdowns.sumOf { it.totalCents })
        assertEquals(1.0f, level1.subBreakdowns.sumOf { it.percentage.toDouble() }.toFloat(), 0.001f)
    }

    @Test
    fun testMoveListItemReordering() {
        val items = listOf("A", "B", "C", "D")
        assertEquals(listOf("B", "C", "A", "D"), moveListItem(items, 0, 2))
        assertEquals(listOf("A", "D", "B", "C"), moveListItem(items, 3, 1))
        assertEquals(listOf("D", "A", "B", "C"), moveListItem(items, 3, 0))
        assertEquals(listOf("B", "C", "D", "A"), moveListItem(items, 0, 3))
        assertEquals(items, moveListItem(items, 1, 1))
        assertEquals(items, moveListItem(items, -1, 2))
        assertEquals(items, moveListItem(items, 1, 99))
    }

    @Test
    fun testAccountBalanceFormattingAndSignedParsing() {
        assertEquals("0", formatAccountBalanceForInput(0L))
        assertEquals("500", formatAccountBalanceForInput(50_000L))
        assertEquals("-125.50", formatAccountBalanceForInput(-12_550L))
        assertEquals("99.05", formatAccountBalanceForInput(9_905L))

        assertEquals(0L, parseSignedBalanceCents("0"))
        assertEquals(50_000L, parseSignedBalanceCents(" 500 "))
        assertEquals(-50_025L, parseSignedBalanceCents("-500.25"))
        assertEquals(1234L, parseSignedBalanceCents("12.34"))
        assertNull(parseSignedBalanceCents(""))
        assertNull(parseSignedBalanceCents("abc"))
        assertNull(parseSignedBalanceCents("12.3.4"))
    }

    @Test
    fun testAccountSortOrderOrdering() {
        val cash = AccountItem(id = 1, name = "Cash", type = AccountType.CASH, sortOrder = 2)
        val bank = AccountItem(id = 2, name = "Bank", type = AccountType.BANK_CARD, sortOrder = 0)
        val wallet = AccountItem(id = 3, name = "Wallet", type = AccountType.E_WALLET, sortOrder = 1)

        val sorted = listOf(cash, bank, wallet).sortedWith(compareBy({ it.sortOrder }, { it.id }))
        assertEquals(listOf(2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun testCanDeleteAccountAndRelatedTransactionCount() {
        assertFalse(canDeleteAccount(0))
        assertFalse(canDeleteAccount(1))
        assertTrue(canDeleteAccount(2))
        assertTrue(canDeleteAccount(5))

        val txs = listOf(
            TransactionRecord(id = 1, type = TransactionType.EXPENSE, amountCents = 1000L, categoryId = 1, sourceAccountId = 2),
            TransactionRecord(id = 2, type = TransactionType.TRANSFER, amountCents = 2000L, categoryId = 0, sourceAccountId = 1, targetAccountId = 2),
            TransactionRecord(id = 3, type = TransactionType.INCOME, amountCents = 3000L, categoryId = 1, sourceAccountId = 3)
        )
        assertEquals(2, countRelatedTransactions(txs, 2L))
        assertEquals(1, countRelatedTransactions(txs, 1L))
        assertEquals(1, countRelatedTransactions(txs, 3L))
        assertEquals(0, countRelatedTransactions(txs, 99L))
    }

    @Test
    fun testUtcDatePickerConversionPreservesLocalDateAcrossTimezones() {
        // Asia/Shanghai (UTC+8) early morning 01:30 -> UTC is still the previous day
        val shanghaiZone = ZoneId.of("Asia/Shanghai")
        val shanghaiLocal = LocalDateTime.of(2026, 12, 27, 1, 30)
        val shanghaiMillis = shanghaiLocal.atZone(shanghaiZone).toInstant().toEpochMilli()
        val shanghaiPickerUtc = localTimestampToUtcDatePickerMillis(shanghaiMillis, shanghaiZone)
        val shanghaiRoundTrip = utcDatePickerMillisToLocalTimestamp(
            utcPickerMillis = shanghaiPickerUtc,
            preserveTime = LocalTime.of(1, 30),
            zoneId = shanghaiZone
        )
        assertEquals(
            LocalDate.of(2026, 12, 27),
            Instant.ofEpochMilli(shanghaiRoundTrip).atZone(shanghaiZone).toLocalDate()
        )

        // America/Los_Angeles (UTC-8) late night 22:30 -> UTC is already the next day
        val laZone = ZoneId.of("America/Los_Angeles")
        val laLocal = LocalDateTime.of(2026, 12, 27, 22, 30)
        val laMillis = laLocal.atZone(laZone).toInstant().toEpochMilli()
        val laPickerUtc = localTimestampToUtcDatePickerMillis(laMillis, laZone)
        val laRoundTrip = utcDatePickerMillisToLocalTimestamp(
            utcPickerMillis = laPickerUtc,
            preserveTime = LocalTime.of(22, 30),
            zoneId = laZone
        )
        assertEquals(
            LocalDate.of(2026, 12, 27),
            Instant.ofEpochMilli(laRoundTrip).atZone(laZone).toLocalDate()
        )
    }
}
