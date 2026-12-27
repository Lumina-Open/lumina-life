package org.lumina.ledger.model

import androidx.compose.runtime.Immutable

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

@Immutable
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

@Immutable
data class CategoryItem(
    val id: Long = 0,
    val name: String,
    val type: TransactionType, // EXPENSE or INCOME
    val iconName: String,
    val colorHex: String,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
    val parentId: Long? = null
)

fun formatCategoryDisplayName(
    category: CategoryItem?,
    categoriesMap: Map<Long, CategoryItem>,
    fallback: String = "未分类"
): String {
    if (category == null) return fallback
    val parent = category.parentId?.let { categoriesMap[it] }
    return if (parent != null) "${parent.name} · ${category.name}" else category.name
}

@Immutable
data class AccountItem(
    val id: Long = 0,
    val name: String,
    val type: AccountType,
    val balanceCents: Long = 0L,
    val colorHex: String = "#0284C7",
    val iconName: String = "account_balance_wallet",
    val isExcludedFromTotal: Boolean = false,
    val sortOrder: Int = 0
)

@Immutable
data class DailyGroup(
    val dateEpochDay: Long, // LocalDate.toEpochDay()
    val dateString: String, // e.g. "2026-10-23"
    val dayOfWeek: String, // e.g. "Friday"
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val transactions: List<TransactionRecord>
)

@Immutable
data class CategoryBreakdown(
    val category: CategoryItem,
    val totalCents: Long,
    val percentage: Float, // 0.0 to 1.0
    val transactionCount: Int,
    val subBreakdowns: List<CategoryBreakdown> = emptyList()
)

@Immutable
data class MonthlySummary(
    val yearMonth: String, // "YYYY-MM"
    val totalExpenseCents: Long,
    val totalIncomeCents: Long,
    val netBalanceCents: Long,
    val categoryBreakdowns: List<CategoryBreakdown>
)

@Immutable
data class BudgetStatus(
    val totalBudgetCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val usagePercentage: Float, // 0.0f to 1.0f+
    val isOverBudget: Boolean
)

enum class RecurringFrequency {
    DAILY,
    MONTHLY,
    YEARLY
}

@Immutable
data class RecurringTransaction(
    val id: Long = 0,
    val name: String,
    val type: TransactionType,
    val amountCents: Long,
    val categoryId: Long,
    val sourceAccountId: Long,
    val targetAccountId: Long? = null,
    val frequency: RecurringFrequency = RecurringFrequency.MONTHLY,
    val monthOfYear: Int = 1,                  // 1..12, used when frequency == YEARLY
    val dayOfMonth: Int = 1,                   // 1..31, used when frequency == MONTHLY or YEARLY
    val hourOfDay: Int = 9,                    // 0..23
    val minute: Int = 0,                       // 0..59
    val isEnabled: Boolean = true,
    val startDate: String,                     // "YYYY-MM-DD"
    val endDate: String? = null,               // "YYYY-MM-DD", null means never ends
    val lastExecutedDate: String? = null,      // "YYYY-MM-DD"
    val tags: String = "周期账",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
