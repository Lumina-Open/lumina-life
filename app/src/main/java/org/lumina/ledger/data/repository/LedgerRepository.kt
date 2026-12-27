package org.lumina.ledger.data.repository

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.lumina.ledger.core.recurring.RecurringTransactionScheduler
import org.lumina.ledger.data.db.LedgerDatabase
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.BudgetStatus
import org.lumina.ledger.model.CategoryBreakdown
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.DailyGroup
import org.lumina.ledger.model.DebtItem
import org.lumina.ledger.model.DebtRepaymentRecord
import org.lumina.ledger.model.MonthlySummary
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.model.formatCategoryDisplayName
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class LedgerRepository(private val database: LedgerDatabase) {

    private val computeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val transactions: StateFlow<List<TransactionRecord>> = database.transactionsFlow
    val accounts: StateFlow<List<AccountItem>> = database.accountsFlow
    val categories: StateFlow<List<CategoryItem>> = database.categoriesFlow
    val debts: StateFlow<List<DebtItem>> = database.debtsFlow
    val repayments: StateFlow<List<DebtRepaymentRecord>> = database.repaymentsFlow
    val recurringTransactions: StateFlow<List<RecurringTransaction>> = database.recurringTransactionsFlow

    // Group transactions by date (computed off Main thread & shared across collectors)
    val dailyGroups: StateFlow<List<DailyGroup>> = transactions.map { txList ->
        val zoneId = ZoneId.systemDefault()
        val dayOfWeekFormatter = DateTimeFormatter.ofPattern("EEEE", Locale.getDefault())

        txList.groupBy { tx ->
            Instant.ofEpochMilli(tx.timestamp).atZone(zoneId).toLocalDate()
        }.map { (localDate, groupTxList) ->
            var dayExpense = 0L
            var dayIncome = 0L
            for (tx in groupTxList) {
                if (tx.type == TransactionType.EXPENSE) dayExpense += tx.amountCents
                if (tx.type == TransactionType.INCOME) dayIncome += tx.amountCents
            }

            DailyGroup(
                dateEpochDay = localDate.toEpochDay(),
                dateString = localDate.format(DateTimeFormatter.ISO_LOCAL_DATE),
                dayOfWeek = localDate.format(dayOfWeekFormatter),
                totalExpenseCents = dayExpense,
                totalIncomeCents = dayIncome,
                transactions = groupTxList
            )
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(computeScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // 综合净资产计算：总资产(正向资金) - 总负债(信用卡欠款 + 房贷等所有长期负债)
    val netAssetsSummary: StateFlow<Triple<Long, Long, Long>> = combine(accounts, debts) { accList, debtList ->
        var totalAssets = 0L
        var accountLiabilities = 0L

        for (acc in accList) {
            if (acc.isExcludedFromTotal) continue
            if (acc.balanceCents >= 0) {
                totalAssets += acc.balanceCents
            } else {
                accountLiabilities += -acc.balanceCents
            }
        }

        val totalDebtLiabilities = debtList.sumOf { it.remainingPrincipalCents }
        val grandTotalLiabilities = accountLiabilities + totalDebtLiabilities
        val netWorth = totalAssets - grandTotalLiabilities

        Triple(netWorth, totalAssets, grandTotalLiabilities)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(computeScope, SharingStarted.WhileSubscribed(5_000), Triple(0L, 0L, 0L))

    // 负债看板专用指标
    val debtOverview: StateFlow<Triple<Long, Long, Float>> = combine(accounts, debts) { accList, debtList ->
        val totalRemainingDebt = debtList.sumOf { it.remainingPrincipalCents }
        val monthlyDueTotal = debtList.sumOf { it.monthlyPaymentCents }

        val totalAssets = accList.filter { !it.isExcludedFromTotal && it.balanceCents > 0 }.sumOf { it.balanceCents }
        val debtToAssetRatio = if (totalAssets > 0) {
            (totalRemainingDebt.toFloat() / totalAssets.toFloat()) * 100f
        } else if (totalRemainingDebt > 0) 100f else 0f

        Triple(totalRemainingDebt, monthlyDueTotal, debtToAssetRatio)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(computeScope, SharingStarted.WhileSubscribed(5_000), Triple(0L, 0L, 0f))

    fun getMonthlySummary(yearMonth: String): Flow<MonthlySummary> {
        return combine(transactions, categories) { txList, catList ->
            val zoneId = ZoneId.systemDefault()
            val targetYm = try {
                YearMonth.parse(yearMonth)
            } catch (_: Exception) {
                YearMonth.now(zoneId)
            }
            val filtered = txList.filter { tx ->
                YearMonth.from(Instant.ofEpochMilli(tx.timestamp).atZone(zoneId)) == targetYm
            }

            var totalExpense = 0L
            var totalIncome = 0L
            val catItemMap = catList.associateBy { it.id }

            // Aggregate expenses by Level-1 primary category and keep child breakdowns per primary
            val primaryExpenseMap = mutableMapOf<Long, Long>()
            val primaryCountMap = mutableMapOf<Long, Int>()
            val childExpenseByPrimary = mutableMapOf<Long, MutableMap<Long, Long>>()
            val childCountByPrimary = mutableMapOf<Long, MutableMap<Long, Int>>()

            for (tx in filtered) {
                if (tx.type == TransactionType.EXPENSE) {
                    totalExpense += tx.amountCents
                    val rawCat = catItemMap[tx.categoryId] ?: continue
                    val primaryCat = rawCat.parentId?.let { catItemMap[it] } ?: rawCat
                    val primaryId = primaryCat.id

                    primaryExpenseMap[primaryId] = (primaryExpenseMap[primaryId] ?: 0L) + tx.amountCents
                    primaryCountMap[primaryId] = (primaryCountMap[primaryId] ?: 0) + 1

                    val childExpMap = childExpenseByPrimary.getOrPut(primaryId) { mutableMapOf() }
                    val childCntMap = childCountByPrimary.getOrPut(primaryId) { mutableMapOf() }
                    childExpMap[rawCat.id] = (childExpMap[rawCat.id] ?: 0L) + tx.amountCents
                    childCntMap[rawCat.id] = (childCntMap[rawCat.id] ?: 0) + 1
                } else if (tx.type == TransactionType.INCOME) {
                    totalIncome += tx.amountCents
                }
            }

            val subPalette = listOf(
                "#38BDF8", "#F59E0B", "#10B981", "#EC4899", "#8B5CF6",
                "#F97316", "#06B6D4", "#EF4444", "#14B8A6", "#6366F1"
            )

            val breakdowns = primaryExpenseMap.mapNotNull { (primaryId, primarySumCents) ->
                val primaryCat = catItemMap[primaryId] ?: return@mapNotNull null
                val pct = if (totalExpense > 0) primarySumCents.toFloat() / totalExpense else 0f

                val childExpMap = childExpenseByPrimary[primaryId].orEmpty()
                val childCntMap = childCountByPrimary[primaryId].orEmpty()
                val hasSubcategoryExpenses = childExpMap.keys.any { it != primaryId }

                val subBreakdowns = if (hasSubcategoryExpenses) {
                    childExpMap.entries
                        .sortedByDescending { it.value }
                        .mapIndexedNotNull { idx, (childId, childSumCents) ->
                            val rawChild = catItemMap[childId] ?: return@mapIndexedNotNull null
                            val subDisplayName = if (childId == primaryId) {
                                "${primaryCat.name} (未细分)"
                            } else {
                                rawChild.name
                            }
                            val subColor = subPalette[idx % subPalette.size]
                            val subPct = if (primarySumCents > 0) childSumCents.toFloat() / primarySumCents else 0f
                            CategoryBreakdown(
                                category = rawChild.copy(name = subDisplayName, colorHex = subColor),
                                totalCents = childSumCents,
                                percentage = subPct,
                                transactionCount = childCntMap[childId] ?: 0
                            )
                        }
                } else {
                    emptyList()
                }

                CategoryBreakdown(
                    category = primaryCat,
                    totalCents = primarySumCents,
                    percentage = pct,
                    transactionCount = primaryCountMap[primaryId] ?: 0,
                    subBreakdowns = subBreakdowns
                )
            }.sortedByDescending { it.totalCents }

            MonthlySummary(
                yearMonth = yearMonth,
                totalExpenseCents = totalExpense,
                totalIncomeCents = totalIncome,
                netBalanceCents = totalIncome - totalExpense,
                categoryBreakdowns = breakdowns
            )
        }
    }

    fun addTransaction(record: TransactionRecord) {
        database.enqueueWrite { database.insertTransaction(record) }
    }

    fun updateTransaction(record: TransactionRecord) {
        database.enqueueWrite { database.updateTransaction(record) }
    }

    fun deleteTransaction(id: Long) {
        database.enqueueWrite { database.deleteTransaction(id) }
    }

    fun getMonthlyBudgetStatus(yearMonth: String, budgetCentsFlow: Flow<Long>): Flow<BudgetStatus> {
        return combine(getMonthlySummary(yearMonth), budgetCentsFlow) { summary, budgetCents ->
            val spent = summary.totalExpenseCents
            val remaining = budgetCents - spent
            val pct = if (budgetCents > 0) spent.toFloat() / budgetCents.toFloat() else 0f
            BudgetStatus(
                totalBudgetCents = budgetCents,
                spentCents = spent,
                remainingCents = remaining,
                usagePercentage = pct,
                isOverBudget = budgetCents > 0 && spent > budgetCents
            )
        }
    }

    fun transfer(
        sourceAccountId: Long,
        targetAccountId: Long,
        amountCents: Long,
        note: String,
        timestamp: Long = System.currentTimeMillis()
    ) {
        val transferRecord = TransactionRecord(
            type = TransactionType.TRANSFER,
            amountCents = amountCents,
            categoryId = 0L,
            sourceAccountId = sourceAccountId,
            targetAccountId = targetAccountId,
            timestamp = timestamp,
            note = note
        )
        database.enqueueWrite { database.insertTransaction(transferRecord) }
    }

    fun addDebt(debt: DebtItem) {
        database.enqueueWrite { database.insertDebt(debt) }
    }

    fun deleteDebt(debtId: Long) {
        database.enqueueWrite { database.deleteDebt(debtId) }
    }

    fun recordDebtRepayment(
        debtId: Long,
        amountCents: Long,
        principalCents: Long,
        interestCents: Long,
        sourceAccountId: Long?,
        deductFromAccount: Boolean,
        note: String
    ) {
        database.enqueueWrite {
            database.recordDebtRepayment(
                debtId = debtId,
                amountCents = amountCents,
                principalCents = principalCents,
                interestCents = interestCents,
                sourceAccountId = sourceAccountId,
                deductFromAccount = deductFromAccount,
                note = note
            )
        }
    }

    fun addAccount(
        name: String,
        type: AccountType,
        initialBalanceCents: Long,
        colorHex: String,
        iconName: String,
        isExcluded: Boolean = false
    ) {
        database.enqueueWrite {
            database.insertAccount(name, type, initialBalanceCents, colorHex, iconName, isExcluded)
        }
    }

    fun updateAccount(
        id: Long,
        name: String,
        type: AccountType,
        balanceCents: Long,
        colorHex: String,
        iconName: String,
        isExcluded: Boolean
    ) {
        database.enqueueWrite {
            database.updateAccount(id, name, type, balanceCents, colorHex, iconName, isExcluded)
        }
    }

    fun reorderAccounts(orderedAccountIds: List<Long>) {
        database.enqueueWrite {
            database.updateAccountSortOrders(orderedAccountIds)
        }
    }

    suspend fun deleteAccount(accountId: Long): Boolean {
        return database.deleteAccountAsync(accountId)
    }

    fun addCategory(
        name: String,
        type: TransactionType,
        iconName: String,
        colorHex: String,
        parentId: Long? = null
    ) {
        database.enqueueWrite {
            database.insertCategory(name, type, iconName, colorHex, parentId)
        }
    }

    fun updateCategory(category: CategoryItem) {
        database.enqueueWrite { database.updateCategory(category) }
    }

    fun deleteCategory(categoryId: Long) {
        database.enqueueWrite { database.deleteCategory(categoryId) }
    }

    fun addRecurringTransaction(rule: RecurringTransaction) {
        database.enqueueWrite { database.insertRecurringTransaction(rule) }
    }

    fun updateRecurringTransaction(rule: RecurringTransaction) {
        database.enqueueWrite { database.updateRecurringTransaction(rule) }
    }

    fun setRecurringTransactionEnabled(id: Long, enabled: Boolean) {
        database.enqueueWrite { database.setRecurringTransactionEnabled(id, enabled) }
    }

    fun deleteRecurringTransaction(id: Long) {
        database.enqueueWrite { database.deleteRecurringTransaction(id) }
    }

    /**
     * Records an ad-hoc transaction immediately from a recurring template without altering
     * the rule's monthly schedule tracking.
     */
    fun executeRecurringNow(rule: RecurringTransaction) {
        val record = TransactionRecord(
            type = rule.type,
            amountCents = rule.amountCents,
            categoryId = rule.categoryId,
            sourceAccountId = rule.sourceAccountId,
            targetAccountId = rule.targetAccountId,
            timestamp = System.currentTimeMillis(),
            note = rule.note.ifBlank { rule.name },
            tags = rule.tags.ifBlank { "周期账" }
        )
        database.enqueueWrite { database.insertTransaction(record) }
    }

    fun syncRecurringSchedule(context: Context) {
        RecurringTransactionScheduler.triggerAsync(context, database)
    }

    suspend fun exportToCsv(file: File): Result<Int> = database.exportToCsv(file)

    suspend fun exportToCsv(outputStream: OutputStream): Result<Int> = database.exportToCsv(outputStream)

    suspend fun exportToJson(file: File): Result<Int> = database.exportToJson(file)

    suspend fun exportToJson(outputStream: OutputStream): Result<Int> = database.exportToJson(outputStream)

    suspend fun importFromJson(jsonString: String): Result<Int> = database.importFromJson(jsonString)
}
