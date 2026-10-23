package org.lumina.ledger.core.calculator

import org.lumina.ledger.model.AmortizationMonth
import org.lumina.ledger.model.MortgageLoanType
import org.lumina.ledger.model.MortgageRepaymentMethod
import org.lumina.ledger.model.MortgageResult
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

object MortgageCalculator {

    private val MC = MathContext.DECIMAL128
    private val BD_100 = BigDecimal(100)
    private val BD_12 = BigDecimal(12)

    /**
     * 计算单项贷款（商业贷款或公积金贷款）
     *
     * @param principalCents 贷款本金（单位：分）
     * @param annualRatePercent 年利率百分比（如 3.5 代表 3.5%）
     * @param years 贷款年限（如 30）
     * @param method 还款方式（等额本息 / 等额本金）
     * @param loanType 贷款类型
     */
    fun calculateSingle(
        principalCents: Long,
        annualRatePercent: Double,
        years: Int,
        method: MortgageRepaymentMethod,
        loanType: MortgageLoanType = MortgageLoanType.COMMERCIAL
    ): MortgageResult {
        if (principalCents <= 0 || years <= 0) {
            return MortgageResult(
                loanType = loanType,
                repaymentMethod = method,
                totalPrincipalCents = 0L,
                totalInterestCents = 0L,
                totalRepaymentCents = 0L,
                firstMonthPaymentCents = 0L,
                monthlyDecreaseCents = 0L,
                totalMonths = 0,
                schedule = emptyList()
            )
        }

        val totalMonths = years * 12
        return when (method) {
            MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST -> {
                calculateEqualPrincipalAndInterest(principalCents, annualRatePercent, totalMonths, loanType)
            }
            MortgageRepaymentMethod.EQUAL_PRINCIPAL -> {
                calculateEqualPrincipal(principalCents, annualRatePercent, totalMonths, loanType)
            }
        }
    }

    /**
     * 计算组合贷款（商业贷款 + 公积金贷款）
     */
    fun calculateCombined(
        commercialPrincipalCents: Long,
        commercialRatePercent: Double,
        providentPrincipalCents: Long,
        providentRatePercent: Double,
        years: Int,
        method: MortgageRepaymentMethod
    ): MortgageResult {
        val totalMonths = years * 12
        val commResult = calculateSingle(
            principalCents = commercialPrincipalCents,
            annualRatePercent = commercialRatePercent,
            years = years,
            method = method,
            loanType = MortgageLoanType.COMMERCIAL
        )
        val provResult = calculateSingle(
            principalCents = providentPrincipalCents,
            annualRatePercent = providentRatePercent,
            years = years,
            method = method,
            loanType = MortgageLoanType.PROVIDENT_FUND
        )

        val totalPrincipal = commercialPrincipalCents + providentPrincipalCents
        val totalInterest = commResult.totalInterestCents + provResult.totalInterestCents
        val totalRepayment = totalPrincipal + totalInterest
        val firstMonthPayment = commResult.firstMonthPaymentCents + provResult.firstMonthPaymentCents
        val monthlyDecrease = commResult.monthlyDecreaseCents + provResult.monthlyDecreaseCents

        // Merge schedules
        val mergedSchedule = ArrayList<AmortizationMonth>(totalMonths)
        for (i in 0 until totalMonths) {
            val cMonth = commResult.schedule.getOrNull(i)
            val pMonth = provResult.schedule.getOrNull(i)

            val pPay = (cMonth?.paymentCents ?: 0L) + (pMonth?.paymentCents ?: 0L)
            val pPrin = (cMonth?.principalCents ?: 0L) + (pMonth?.principalCents ?: 0L)
            val pInt = (cMonth?.interestCents ?: 0L) + (pMonth?.interestCents ?: 0L)
            val pRem = (cMonth?.remainingPrincipalCents ?: 0L) + (pMonth?.remainingPrincipalCents ?: 0L)

            mergedSchedule.add(
                AmortizationMonth(
                    period = i + 1,
                    paymentCents = pPay,
                    principalCents = pPrin,
                    interestCents = pInt,
                    remainingPrincipalCents = pRem
                )
            )
        }

        return MortgageResult(
            loanType = MortgageLoanType.COMBINED,
            repaymentMethod = method,
            totalPrincipalCents = totalPrincipal,
            totalInterestCents = totalInterest,
            totalRepaymentCents = totalRepayment,
            firstMonthPaymentCents = firstMonthPayment,
            monthlyDecreaseCents = monthlyDecrease,
            totalMonths = totalMonths,
            schedule = mergedSchedule
        )
    }

    /**
     * 等额本息计算公式：
     * M = P * [r * (1 + r)^N] / [(1 + r)^N - 1]
     */
    private fun calculateEqualPrincipalAndInterest(
        principalCents: Long,
        annualRatePercent: Double,
        totalMonths: Int,
        loanType: MortgageLoanType
    ): MortgageResult {
        if (annualRatePercent <= 0.0) {
            // 0% interest edge case
            val monthlyPrincipal = principalCents / totalMonths
            val schedule = ArrayList<AmortizationMonth>(totalMonths)
            var rem = principalCents
            for (i in 1..totalMonths) {
                val p = if (i == totalMonths) rem else monthlyPrincipal
                rem -= p
                schedule.add(AmortizationMonth(i, p, p, 0L, rem))
            }
            return MortgageResult(
                loanType = loanType,
                repaymentMethod = MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST,
                totalPrincipalCents = principalCents,
                totalInterestCents = 0L,
                totalRepaymentCents = principalCents,
                firstMonthPaymentCents = monthlyPrincipal,
                monthlyDecreaseCents = 0L,
                totalMonths = totalMonths,
                schedule = schedule
            )
        }

        val P = BigDecimal(principalCents)
        // 月利率 r = 年利率 / 100 / 12
        val r = BigDecimal.valueOf(annualRatePercent)
            .divide(BD_100, MC)
            .divide(BD_12, MC)

        // (1 + r)^N
        val onePlusRPowN = (BigDecimal.ONE.add(r)).pow(totalMonths, MC)

        // M = P * [r * (1 + r)^N] / [(1 + r)^N - 1]
        val numerator = P.multiply(r.multiply(onePlusRPowN, MC), MC)
        val denominator = onePlusRPowN.subtract(BigDecimal.ONE, MC)
        val monthlyPaymentBD = numerator.divide(denominator, MC)
        val monthlyPaymentCents = monthlyPaymentBD.setScale(0, RoundingMode.HALF_UP).toLong()

        val schedule = ArrayList<AmortizationMonth>(totalMonths)
        var remainingPrincipalCents = principalCents
        var totalInterestCalculated = 0L

        for (month in 1..totalMonths) {
            // 当月利息 = 剩余本金 * 月利率
            val interestBD = BigDecimal(remainingPrincipalCents).multiply(r, MC)
            var monthInterestCents = interestBD.setScale(0, RoundingMode.HALF_UP).toLong()

            var monthPrincipalCents = monthlyPaymentCents - monthInterestCents
            var monthPaymentCents = monthlyPaymentCents

            // 最后一期处理银行尾差，确保剩余本金完全清零且各项总和精确到分
            if (month == totalMonths) {
                monthPrincipalCents = remainingPrincipalCents
                monthPaymentCents = monthPrincipalCents + monthInterestCents
                remainingPrincipalCents = 0L
            } else {
                remainingPrincipalCents -= monthPrincipalCents
                if (remainingPrincipalCents < 0L) {
                    monthPrincipalCents += remainingPrincipalCents
                    remainingPrincipalCents = 0L
                }
            }

            totalInterestCalculated += monthInterestCents

            schedule.add(
                AmortizationMonth(
                    period = month,
                    paymentCents = monthPaymentCents,
                    principalCents = monthPrincipalCents,
                    interestCents = monthInterestCents,
                    remainingPrincipalCents = remainingPrincipalCents
                )
            )
        }

        val totalRepayment = principalCents + totalInterestCalculated

        return MortgageResult(
            loanType = loanType,
            repaymentMethod = MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST,
            totalPrincipalCents = principalCents,
            totalInterestCents = totalInterestCalculated,
            totalRepaymentCents = totalRepayment,
            firstMonthPaymentCents = schedule.firstOrNull()?.paymentCents ?: monthlyPaymentCents,
            monthlyDecreaseCents = 0L,
            totalMonths = totalMonths,
            schedule = schedule
        )
    }

    /**
     * 等额本金计算公式：
     * 每月本金 = P / N
     * 第 k 个月利息 = (P - (k - 1) * 每月本金) * r
     * 第 k 个月月供 = 每月本金 + 第 k 个月利息
     * 每月递减额 = 每月本金 * r
     */
    private fun calculateEqualPrincipal(
        principalCents: Long,
        annualRatePercent: Double,
        totalMonths: Int,
        loanType: MortgageLoanType
    ): MortgageResult {
        val P = BigDecimal(principalCents)
        val r = if (annualRatePercent > 0.0) {
            BigDecimal.valueOf(annualRatePercent).divide(BD_100, MC).divide(BD_12, MC)
        } else {
            BigDecimal.ZERO
        }

        val baseMonthlyPrincipalBD = P.divide(BigDecimal(totalMonths), MC)
        val baseMonthlyPrincipalCents = baseMonthlyPrincipalBD.setScale(0, RoundingMode.HALF_UP).toLong()

        val schedule = ArrayList<AmortizationMonth>(totalMonths)
        var remainingPrincipalCents = principalCents
        var totalInterestCalculated = 0L

        for (month in 1..totalMonths) {
            val monthInterestBD = BigDecimal(remainingPrincipalCents).multiply(r, MC)
            val monthInterestCents = monthInterestBD.setScale(0, RoundingMode.HALF_UP).toLong()

            val monthPrincipalCents = if (month == totalMonths) {
                remainingPrincipalCents
            } else {
                baseMonthlyPrincipalCents
            }

            remainingPrincipalCents -= monthPrincipalCents
            totalInterestCalculated += monthInterestCents

            val monthPaymentCents = monthPrincipalCents + monthInterestCents

            schedule.add(
                AmortizationMonth(
                    period = month,
                    paymentCents = monthPaymentCents,
                    principalCents = monthPrincipalCents,
                    interestCents = monthInterestCents,
                    remainingPrincipalCents = remainingPrincipalCents.coerceAtLeast(0L)
                )
            )
        }

        val firstMonthPayment = schedule.firstOrNull()?.paymentCents ?: 0L
        val secondMonthPayment = schedule.getOrNull(1)?.paymentCents ?: firstMonthPayment
        val monthlyDecrease = (firstMonthPayment - secondMonthPayment).coerceAtLeast(0L)
        val totalRepayment = principalCents + totalInterestCalculated

        return MortgageResult(
            loanType = loanType,
            repaymentMethod = MortgageRepaymentMethod.EQUAL_PRINCIPAL,
            totalPrincipalCents = principalCents,
            totalInterestCents = totalInterestCalculated,
            totalRepaymentCents = totalRepayment,
            firstMonthPaymentCents = firstMonthPayment,
            monthlyDecreaseCents = monthlyDecrease,
            totalMonths = totalMonths,
            schedule = schedule
        )
    }
}
