package org.lumina.ledger

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.lumina.ledger.core.calculator.MortgageCalculator
import org.lumina.ledger.model.MortgageLoanType
import org.lumina.ledger.model.MortgageRepaymentMethod

class MortgageCalculatorTest {

    @Test
    fun testCommercialEqualPrincipalAndInterestMathematicalExactness() {
        // 100万人民币 (100,000,000 分), 30年 (360期), 年利率 3.5%
        val principalCents = 100_000_000L
        val ratePercent = 3.5
        val years = 30

        val result = MortgageCalculator.calculateSingle(
            principalCents = principalCents,
            annualRatePercent = ratePercent,
            years = years,
            method = MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST,
            loanType = MortgageLoanType.COMMERCIAL
        )

        // 月供约为 4490.45 元 (449045 分)
        val monthlyYuan = result.firstMonthPaymentCents / 100.0
        assertTrue("Monthly payment should be around 4490.45, was $monthlyYuan", monthlyYuan in 4485.0..4495.0)

        // 核心财务基准：逐月本金总和必须 100% 精确等于初始本金，不能相差 1 分钱
        val sumPrincipal = result.schedule.sumOf { it.principalCents }
        assertEquals("Sum of amortization principals must exactly equal loan principal", principalCents, sumPrincipal)

        // 逐月利息总和必须等于计算出的总利息
        val sumInterest = result.schedule.sumOf { it.interestCents }
        assertEquals("Sum of amortization interest must equal total interest", result.totalInterestCents, sumInterest)

        // 还款总额必须等于本金 + 利息
        assertEquals(principalCents + result.totalInterestCents, result.totalRepaymentCents)

        // 最后一期剩余本金必须为 0
        assertEquals(0L, result.schedule.last().remainingPrincipalCents)
    }

    @Test
    fun testCommercialEqualPrincipalMathematicalExactness() {
        // 100万人民币, 30年, 年利率 3.5%, 等额本金
        val principalCents = 100_000_000L
        val ratePercent = 3.5
        val years = 30

        val result = MortgageCalculator.calculateSingle(
            principalCents = principalCents,
            annualRatePercent = ratePercent,
            years = years,
            method = MortgageRepaymentMethod.EQUAL_PRINCIPAL,
            loanType = MortgageLoanType.COMMERCIAL
        )

        // 首月月供约为 5694.44 元 (569444 分)
        val firstMonthYuan = result.firstMonthPaymentCents / 100.0
        assertTrue("First month payment should be around 5694.44, was $firstMonthYuan", firstMonthYuan in 5685.0..5705.0)

        // 每月递减额约为 8.10 元
        val decreaseYuan = result.monthlyDecreaseCents / 100.0
        assertTrue("Monthly decrease should be around 8.10, was $decreaseYuan", decreaseYuan in 7.5..8.5)

        // 逐月本金总和必须 100% 精确等于初始本金
        val sumPrincipal = result.schedule.sumOf { it.principalCents }
        assertEquals("Sum of amortization principals must exactly equal loan principal", principalCents, sumPrincipal)

        // 逐月利息总和必须等于计算出的总利息
        val sumInterest = result.schedule.sumOf { it.interestCents }
        assertEquals("Sum of amortization interest must equal total interest", result.totalInterestCents, sumInterest)

        // 最后一期剩余本金必须为 0
        assertEquals(0L, result.schedule.last().remainingPrincipalCents)
    }

    @Test
    fun testCombinedLoanMathematicalExactness() {
        // 商业贷款 100万 @ 3.5% + 公积金贷款 50万 @ 2.85%, 30年
        val commPrincipal = 100_000_000L
        val provPrincipal = 50_000_000L
        val years = 30

        val result = MortgageCalculator.calculateCombined(
            commercialPrincipalCents = commPrincipal,
            commercialRatePercent = 3.5,
            providentPrincipalCents = provPrincipal,
            providentRatePercent = 2.85,
            years = years,
            method = MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST
        )

        val totalPrincipal = commPrincipal + provPrincipal
        assertEquals(totalPrincipal, result.totalPrincipalCents)

        // 逐月本金总和精确等于 150万
        val sumPrincipal = result.schedule.sumOf { it.principalCents }
        assertEquals(totalPrincipal, sumPrincipal)

        val sumInterest = result.schedule.sumOf { it.interestCents }
        assertEquals(result.totalInterestCents, sumInterest)
        assertEquals(0L, result.schedule.last().remainingPrincipalCents)
    }

    @Test
    fun testZeroInterestLoanEdgeCase() {
        // 0% 免息贷款测试 (例如 12万元, 1年免息分期)
        val principalCents = 12_000_000L
        val result = MortgageCalculator.calculateSingle(
            principalCents = principalCents,
            annualRatePercent = 0.0,
            years = 1,
            method = MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST
        )

        assertEquals(0L, result.totalInterestCents)
        assertEquals(principalCents, result.totalRepaymentCents)
        assertEquals(1_000_000L, result.firstMonthPaymentCents) // 每月刚好 1 万元
        val sumPrincipal = result.schedule.sumOf { it.principalCents }
        assertEquals(principalCents, sumPrincipal)
    }
}
