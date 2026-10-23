package org.lumina.ledger.model

enum class DebtType {
    MORTGAGE,          // 房贷 (Mortgage)
    CAR_LOAN,          // 车贷 (Car Loan)
    CREDIT_CARD,       // 信用卡分期 (Credit Card Installment)
    CONSUMER_LOAN,     // 消费贷 (Consumer Loan)
    PERSONAL_LOAN,     // 个人借款 (Personal Borrowing)
    OTHER              // 其他负债 (Other)
}

data class DebtItem(
    val id: Long = 0,
    val name: String,
    val type: DebtType,
    val totalPrincipalCents: Long,       // 初始总借款本金 (分)
    val remainingPrincipalCents: Long,   // 剩余待还本金 (分)
    val interestRatePercent: Double,     // 年化利率百分比 (如 3.5 代表 3.5%)
    val monthlyPaymentCents: Long,       // 每月应还金额 (分)
    val dueDayOfMonth: Int,              // 每月还款日 (1-31)
    val totalPeriods: Int,               // 总期数 (月)
    val remainingPeriods: Int,           // 剩余期数 (月)
    val linkedAccountId: Long? = null,   // 默认扣款/关联账户
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class DebtRepaymentRecord(
    val id: Long = 0,
    val debtId: Long,
    val amountCents: Long,               // 还款总额 (分)
    val principalCents: Long,            // 其中本金 (分)
    val interestCents: Long,             // 其中利息 (分)
    val paymentDate: Long = System.currentTimeMillis(),
    val sourceAccountId: Long? = null,   // 支付账户 ID
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

enum class MortgageLoanType {
    COMMERCIAL,     // 商业贷款
    PROVIDENT_FUND, // 公积金贷款
    COMBINED        // 组合贷款
}

enum class MortgageRepaymentMethod {
    EQUAL_PRINCIPAL_AND_INTEREST, // 等额本息 (每月还款额固定)
    EQUAL_PRINCIPAL               // 等额本金 (每月本金固定，还款额逐月递减)
}

data class AmortizationMonth(
    val period: Int,                     // 期数 (1..N)
    val paymentCents: Long,              // 当期月供 (分)
    val principalCents: Long,            // 当期本金 (分)
    val interestCents: Long,             // 当期利息 (分)
    val remainingPrincipalCents: Long    // 剩余本金 (分)
)

data class MortgageResult(
    val loanType: MortgageLoanType,
    val repaymentMethod: MortgageRepaymentMethod,
    val totalPrincipalCents: Long,       // 贷款总本金 (分)
    val totalInterestCents: Long,        // 支付总利息 (分)
    val totalRepaymentCents: Long,       // 还款总额 (分)
    val firstMonthPaymentCents: Long,    // 首月还款额 (等额本息为每月还款额)
    val monthlyDecreaseCents: Long,      // 每月递减额 (仅等额本金有效)
    val totalMonths: Int,                // 总期数 (月)
    val schedule: List<AmortizationMonth> // 逐月还款计划表
)
