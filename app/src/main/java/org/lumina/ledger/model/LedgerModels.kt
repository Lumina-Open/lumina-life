package org.lumina.ledger.model

enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER
}

enum class AccountType {
    CASH,
    BANK_CARD,
    CREDIT_CARD,
    E_WALLET,
    INVESTMENT
}

data class TransactionRecord(
    val id: Long = 0,
    val type: TransactionType,
    val amountCents: Long, // Amount in cents to prevent floating point inaccuracies
    val categoryId: Long,
    val sourceAccountId: Long,
    val targetAccountId: Long? = null, // Only used when type == TRANSFER
    val timestamp: Long = System.currentTimeMillis(),
    val note: String = "",
    val tags: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

data class CategoryItem(
    val id: Long = 0,
    val name: String,
    val type: TransactionType, // EXPENSE or INCOME
    val iconName: String,
    val colorHex: String,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false
)

data class AccountItem(
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    val balanceCents: Long = 0L,
    val colorHex: String = "#0284C7",
    val iconName: String = "account_balance_wallet",
    val isExcludedFromTotal: Boolean = false
)

data class DailyGroup(
    val dateEpochDay: Long, // LocalDate.toEpochDay()
    val dateString: String, // e.g. "2026-10-23"
    val dayOfWeek: String, // e.g. "Friday"
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val transactions: List<TransactionRecord>
)

data class CategoryBreakdown(
    val category: CategoryItem,
    val totalCents: Long,
    val percentage: Float, // 0.0 to 1.0
    val transactionCount: Int
)

data class MonthlySummary(
    val yearMonth: String, // "YYYY-MM"
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val netBalanceCents: Long,
    val categoryBreakdowns: List<CategoryBreakdown>
)

data class BudgetStatus(
    val totalBudgetCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val usagePercentage: Float, // 0.0f to 1.0f+
    val isOverBudget: Boolean
)

data class RecurringTransaction(
    val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val amountCents: Long,
    val categoryId: Long,
    val sourceAccountId: Long,
    val targetAccountId: Long? = null,
    val dayOfMonth: Int,                        // 1..31
    val hourOfDay: Int = 9,                     // 0..23
    val minute: Int = 0,                        // 0..59
    val isEnabled: Boolean = true,
    val startYearMonth: String,                 // "YYYY-MM"
    val lastExecutedYearMonth: String? = null,  // "YYYY-MM"
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
