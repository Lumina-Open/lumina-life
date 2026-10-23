package org.lumina.ledger.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import org.lumina.ledger.data.db.LedgerDatabase
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.CategoryBreakdown
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.DailyGroup
import org.lumina.ledger.model.MonthlySummary
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class LedgerRepository(private val database: LedgerDatabase) {

    val transactions: StateFlow<List<TransactionRecord>> = database.transactionsFlow
    val accounts: StateFlow<List<AccountItem>> = database.accountsFlow
    val categories: StateFlow<List<CategoryItem>> = database.categoriesFlow

    // Group transactions by date
    val dailyGroups: Flow<List<DailyGroup>> = transactions.map { txList ->
        val sdfDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val sdfDayOfWeek = SimpleDateFormat("EEEE", Locale.getDefault())
        val cal = Calendar.getInstance()

        txList.groupBy { tx ->
            sdfDate.format(Date(tx.timestamp))
        }.map { (dateStr, groupTxList) ->
            var dayExpense = 0L
            var dayIncome = 0L
            for (tx in groupTxList) {
                if (tx.type == TransactionType.EXPENSE) dayExpense += tx.amountCents
                if (tx.type == TransactionType.INCOME) dayIncome += tx.amountCents
            }
            val firstTimestamp = groupTxList.firstOrNull()?.timestamp ?: System.currentTimeMillis()
            cal.timeInMillis = firstTimestamp
            val dayOfWeek = sdfDayOfWeek.format(Date(firstTimestamp))
            val epochDay = firstTimestamp / (1000 * 60 * 60 * 24)

            DailyGroup(
                dateEpochDay = epochDay,
                dateString = dateStr,
                dayOfWeek = dayOfWeek,
                totalExpenseCents = dayExpense,
                totalIncomeCents = dayIncome,
                transactions = groupTxList
            )
        }
    }

    // Net assets calculation: (Total Positive Assets, Total Liabilities)
    val netAssetsSummary: Flow<Triple<Long, Long, Long>> = accounts.map { accList ->
        var totalAssets = 0L
        var totalLiabilities = 0L

        for (acc in accList) {
            if (acc.isExcludedFromTotal) continue
            if (acc.type == AccountType.CREDIT_CARD) {
                // If credit card balance is negative or positive
                if (acc.balanceCents < 0) {
                    totalLiabilities += -acc.balanceCents
                } else {
                    totalAssets += acc.balanceCents
                }
            } else {
                if (acc.balanceCents >= 0) {
                    totalAssets += acc.balanceCents
                } else {
                    totalLiabilities += -acc.balanceCents
                }
            }
        }
        val netWorth = totalAssets - totalLiabilities
        Triple(netWorth, totalAssets, totalLiabilities)
    }

    fun getMonthlySummary(yearMonth: String): Flow<MonthlySummary> {
        return combine(transactions, categories) { txList, catList ->
            val sdf = SimpleDateFormat("yyyy-MM", Locale.getDefault())
            val filtered = txList.filter { tx ->
                sdf.format(Date(tx.timestamp)) == yearMonth
            }

            var totalExpense = 0L
            var totalIncome = 0L
            val catExpenseMap = mutableMapOf<Long, Long>()
            val catCountMap = mutableMapOf<Long, Int>()

            for (tx in filtered) {
                if (tx.type == TransactionType.EXPENSE) {
                    totalExpense += tx.amountCents
                    catExpenseMap[tx.categoryId] = (catExpenseMap[tx.categoryId] ?: 0L) + tx.amountCents
                    catCountMap[tx.categoryId] = (catCountMap[tx.categoryId] ?: 0) + 1
                } else if (tx.type == TransactionType.INCOME) {
                    totalIncome += tx.amountCents
                }
            }

            val catItemMap = catList.associateBy { it.id }
            val breakdowns = catExpenseMap.mapNotNull { (catId, sumCents) ->
                val cat = catItemMap[catId] ?: return@mapNotNull null
                val pct = if (totalExpense > 0) sumCents.toFloat() / totalExpense else 0f
                CategoryBreakdown(
                    category = cat,
                    totalCents = sumCents,
                    percentage = pct,
                    transactionCount = catCountMap[catId] ?: 0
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

    fun addTransaction(record: TransactionRecord): Long {
        return database.insertTransaction(record)
    }

    fun deleteTransaction(id: Long) {
        database.deleteTransaction(id)
    }

    fun transfer(
        sourceAccountId: Long,
        targetAccountId: Long,
        amountCents: Long,
        note: String,
        timestamp: Long = System.currentTimeMillis()
    ): Long {
        val transferRecord = TransactionRecord(
            type = TransactionType.TRANSFER,
            amountCents = amountCents,
            categoryId = 0L,
            sourceAccountId = sourceAccountId,
            targetAccountId = targetAccountId,
            timestamp = timestamp,
            note = note
        )
        return database.insertTransaction(transferRecord)
    }

    fun addAccount(name: String, type: AccountType, initialBalanceCents: Long, colorHex: String, iconName: String): Long {
        return database.insertAccount(name, type, initialBalanceCents, colorHex, iconName)
    }

    fun updateAccount(id: Long, name: String, type: AccountType, colorHex: String, isExcluded: Boolean) {
        database.updateAccount(id, name, type, colorHex, isExcluded)
    }

    fun addCategory(name: String, type: TransactionType, iconName: String, colorHex: String): Long {
        return database.insertCategory(name, type, iconName, colorHex)
    }

    suspend fun exportToCsv(file: File): Result<Int> = database.exportToCsv(file)

    suspend fun exportToJson(file: File): Result<Int> = database.exportToJson(file)

    suspend fun importFromJson(jsonString: String): Result<Int> = database.importFromJson(jsonString)
}
