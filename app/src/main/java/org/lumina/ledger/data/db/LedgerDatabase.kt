package org.lumina.ledger.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LedgerDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _transactionsFlow = MutableStateFlow<List<TransactionRecord>>(emptyList())
    val transactionsFlow: StateFlow<List<TransactionRecord>> = _transactionsFlow.asStateFlow()

    private val _accountsFlow = MutableStateFlow<List<AccountItem>>(emptyList())
    val accountsFlow: StateFlow<List<AccountItem>> = _accountsFlow.asStateFlow()

    private val _categoriesFlow = MutableStateFlow<List<CategoryItem>>(emptyList())
    val categoriesFlow: StateFlow<List<CategoryItem>> = _categoriesFlow.asStateFlow()

    init {
        refreshAll()
    }

    override fun onCreate(db: SQLiteDatabase) {
        // Accounts table
        db.execSQL(
            """
            CREATE TABLE $TABLE_ACCOUNTS (
                $COL_ACC_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_ACC_NAME TEXT NOT NULL,
                $COL_ACC_TYPE TEXT NOT NULL,
                $COL_ACC_BALANCE INTEGER NOT NULL DEFAULT 0,
                $COL_ACC_COLOR TEXT NOT NULL DEFAULT '#0284C7',
                $COL_ACC_ICON TEXT NOT NULL DEFAULT 'account_balance_wallet',
                $COL_ACC_EXCLUDED INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )

        // Categories table
        db.execSQL(
            """
            CREATE TABLE $TABLE_CATEGORIES (
                $COL_CAT_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_CAT_NAME TEXT NOT NULL,
                $COL_CAT_TYPE TEXT NOT NULL,
                $COL_CAT_ICON TEXT NOT NULL,
                $COL_CAT_COLOR TEXT NOT NULL,
                $COL_CAT_SORT INTEGER NOT NULL DEFAULT 0,
                $COL_CAT_DEFAULT INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )

        // Transactions table
        db.execSQL(
            """
            CREATE TABLE $TABLE_TRANSACTIONS (
                $COL_TX_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_TX_TYPE TEXT NOT NULL,
                $COL_TX_AMOUNT INTEGER NOT NULL,
                $COL_TX_CAT_ID INTEGER NOT NULL,
                $COL_TX_SRC_ACC_ID INTEGER NOT NULL,
                $COL_TX_TGT_ACC_ID INTEGER,
                $COL_TX_TIMESTAMP INTEGER NOT NULL,
                $COL_TX_NOTE TEXT NOT NULL DEFAULT '',
                $COL_TX_TAGS TEXT NOT NULL DEFAULT '',
                $COL_TX_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )

        // Seed default accounts
        seedDefaultAccounts(db)

        // Seed default categories
        seedDefaultCategories(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Migrations when schema updates
    }

    private fun seedDefaultAccounts(db: SQLiteDatabase) {
        val initialAccounts = listOf(
            Triple("现金 (Cash)", AccountType.CASH, "#10B981"),
            Triple("微信支付 (WeChat)", AccountType.E_WALLET, "#059669"),
            Triple("支付宝 (Alipay)", AccountType.E_WALLET, "#0284C7"),
            Triple("招商银行储蓄卡", AccountType.BANK_CARD, "#E11D48"),
            Triple("工行信用卡", AccountType.CREDIT_CARD, "#F59E0B")
        )
        for ((name, type, color) in initialAccounts) {
            val cv = ContentValues().apply {
                put(COL_ACC_NAME, name)
                put(COL_ACC_TYPE, type.name)
                put(COL_ACC_BALANCE, 0L)
                put(COL_ACC_COLOR, color)
                put(COL_ACC_ICON, when(type) {
                    AccountType.CASH -> "payments"
                    AccountType.E_WALLET -> "account_balance_wallet"
                    AccountType.BANK_CARD -> "credit_card"
                    AccountType.CREDIT_CARD -> "payment"
                    AccountType.INVESTMENT -> "trending_up"
                })
                put(COL_ACC_EXCLUDED, 0)
            }
            db.insert(TABLE_ACCOUNTS, null, cv)
        }
    }

    private fun seedDefaultCategories(db: SQLiteDatabase) {
        val expenseCats = listOf(
            Triple("餐饮美食", "restaurant", "#F59E0B"),
            Triple("日用买菜", "shopping_cart", "#10B981"),
            Triple("购物消费", "shopping_bag", "#EC4899"),
            Triple("交通出行", "directions_car", "#3B82F6"),
            Triple("休闲娱乐", "sports_esports", "#8B5CF6"),
            Triple("住房物业", "home", "#6366F1"),
            Triple("医疗保健", "local_hospital", "#EF4444"),
            Triple("学习进修", "school", "#14B8A6"),
            Triple("其他支出", "more_horiz", "#64748B")
        )
        expenseCats.forEachIndexed { index, (name, icon, color) ->
            val cv = ContentValues().apply {
                put(COL_CAT_NAME, name)
                put(COL_CAT_TYPE, TransactionType.EXPENSE.name)
                put(COL_CAT_ICON, icon)
                put(COL_CAT_COLOR, color)
                put(COL_CAT_SORT, index)
                put(COL_CAT_DEFAULT, 1)
            }
            db.insert(TABLE_CATEGORIES, null, cv)
        }

        val incomeCats = listOf(
            Triple("工资薪酬", "account_balance_wallet", "#10B981"),
            Triple("奖金津贴", "card_giftcard", "#F59E0B"),
            Triple("理财收益", "trending_up", "#06B6D4"),
            Triple("兼职副业", "work", "#8B5CF6"),
            Triple("其他收入", "add_circle", "#64748B")
        )
        incomeCats.forEachIndexed { index, (name, icon, color) ->
            val cv = ContentValues().apply {
                put(COL_CAT_NAME, name)
                put(COL_CAT_TYPE, TransactionType.INCOME.name)
                put(COL_CAT_ICON, icon)
                put(COL_CAT_COLOR, color)
                put(COL_CAT_SORT, index)
                put(COL_CAT_DEFAULT, 1)
            }
            db.insert(TABLE_CATEGORIES, null, cv)
        }
    }

    fun refreshAll() {
        scope.launch {
            val accounts = queryAccounts()
            val categories = queryCategories()
            val transactions = queryTransactions()
            _accountsFlow.value = accounts
            _categoriesFlow.value = categories
            _transactionsFlow.value = transactions
        }
    }

    private fun queryAccounts(): List<AccountItem> {
        val list = mutableListOf<AccountItem>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_ACCOUNTS ORDER BY $COL_ACC_ID ASC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToAccount(cursor))
            }
        }
        return list
    }

    private fun queryCategories(): List<CategoryItem> {
        val list = mutableListOf<CategoryItem>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_CATEGORIES ORDER BY $COL_CAT_SORT ASC, $COL_CAT_ID ASC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToCategory(cursor))
            }
        }
        return list
    }

    private fun queryTransactions(): List<TransactionRecord> {
        val list = mutableListOf<TransactionRecord>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_TRANSACTIONS ORDER BY $COL_TX_TIMESTAMP DESC, $COL_TX_ID DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToTransaction(cursor))
            }
        }
        return list
    }

    // --- Atomic Transaction Operations ---

    fun insertTransaction(record: TransactionRecord): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val cv = ContentValues().apply {
                put(COL_TX_TYPE, record.type.name)
                put(COL_TX_AMOUNT, record.amountCents)
                put(COL_TX_CAT_ID, record.categoryId)
                put(COL_TX_SRC_ACC_ID, record.sourceAccountId)
                if (record.targetAccountId != null) {
                    put(COL_TX_TGT_ACC_ID, record.targetAccountId)
                } else {
                    putNull(COL_TX_TGT_ACC_ID)
                }
                put(COL_TX_TIMESTAMP, record.timestamp)
                put(COL_TX_NOTE, record.note)
                put(COL_TX_TAGS, record.tags)
                put(COL_TX_CREATED_AT, record.createdAt)
            }
            val id = db.insert(TABLE_TRANSACTIONS, null, cv)

            // Update Account balance
            when (record.type) {
                TransactionType.EXPENSE -> {
                    db.execSQL(
                        "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                        arrayOf(record.amountCents, record.sourceAccountId)
                    )
                }
                TransactionType.INCOME -> {
                    db.execSQL(
                        "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE + ? WHERE $COL_ACC_ID = ?",
                        arrayOf(record.amountCents, record.sourceAccountId)
                    )
                }
                TransactionType.TRANSFER -> {
                    if (record.targetAccountId != null) {
                        db.execSQL(
                            "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                            arrayOf(record.amountCents, record.sourceAccountId)
                        )
                        db.execSQL(
                            "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE + ? WHERE $COL_ACC_ID = ?",
                            arrayOf(record.amountCents, record.targetAccountId)
                        )
                    }
                }
            }

            db.setTransactionSuccessful()
            refreshAll()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun deleteTransaction(id: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            var record: TransactionRecord? = null
            db.rawQuery("SELECT * FROM $TABLE_TRANSACTIONS WHERE $COL_TX_ID = ?", arrayOf(id.toString())).use { cursor ->
                if (cursor.moveToFirst()) {
                    record = cursorToTransaction(cursor)
                }
            }

            if (record != null) {
                // Revert account balance effect
                when (record!!.type) {
                    TransactionType.EXPENSE -> {
                        db.execSQL(
                            "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE + ? WHERE $COL_ACC_ID = ?",
                            arrayOf(record!!.amountCents, record!!.sourceAccountId)
                        )
                    }
                    TransactionType.INCOME -> {
                        db.execSQL(
                            "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                            arrayOf(record!!.amountCents, record!!.sourceAccountId)
                        )
                    }
                    TransactionType.TRANSFER -> {
                        if (record!!.targetAccountId != null) {
                            db.execSQL(
                                "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE + ? WHERE $COL_ACC_ID = ?",
                                arrayOf(record!!.amountCents, record!!.sourceAccountId)
                            )
                            db.execSQL(
                                "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                                arrayOf(record!!.amountCents, record!!.targetAccountId)
                            )
                        }
                    }
                }

                db.delete(TABLE_TRANSACTIONS, "$COL_TX_ID = ?", arrayOf(id.toString()))
            }

            db.setTransactionSuccessful()
            refreshAll()
        } finally {
            db.endTransaction()
        }
    }

    // --- Account Operations ---

    fun insertAccount(name: String, type: AccountType, initialBalanceCents: Long, colorHex: String, iconName: String): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_ACC_NAME, name)
            put(COL_ACC_TYPE, type.name)
            put(COL_ACC_BALANCE, initialBalanceCents)
            put(COL_ACC_COLOR, colorHex)
            put(COL_ACC_ICON, iconName)
            put(COL_ACC_EXCLUDED, 0)
        }
        val id = db.insert(TABLE_ACCOUNTS, null, cv)
        refreshAll()
        return id
    }

    fun updateAccount(id: Long, name: String, type: AccountType, colorHex: String, isExcluded: Boolean) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_ACC_NAME, name)
            put(COL_ACC_TYPE, type.name)
            put(COL_ACC_COLOR, colorHex)
            put(COL_ACC_EXCLUDED, if (isExcluded) 1 else 0)
        }
        db.update(TABLE_ACCOUNTS, cv, "$COL_ACC_ID = ?", arrayOf(id.toString()))
        refreshAll()
    }

    // --- Category Operations ---

    fun insertCategory(name: String, type: TransactionType, iconName: String, colorHex: String): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_CAT_NAME, name)
            put(COL_CAT_TYPE, type.name)
            put(COL_CAT_ICON, iconName)
            put(COL_CAT_COLOR, colorHex)
            put(COL_CAT_DEFAULT, 0)
        }
        val id = db.insert(TABLE_CATEGORIES, null, cv)
        refreshAll()
        return id
    }

    // --- Export & Import Helpers ---

    suspend fun exportToCsv(destinationFile: File): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val transactions = queryTransactions()
            val accountsMap = queryAccounts().associateBy { it.id }
            val categoriesMap = queryCategories().associateBy { it.id }
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

            destinationFile.bufferedWriter().use { writer ->
                // Header
                writer.write("ID,Type,Amount(Cents),Amount(Formatted),Category,SourceAccount,TargetAccount,Timestamp,DateTime,Note,Tags\n")
                for (tx in transactions) {
                    val catName = categoriesMap[tx.categoryId]?.name ?: "Uncategorized"
                    val srcAcc = accountsMap[tx.sourceAccountId]?.name ?: "Unknown"
                    val tgtAcc = tx.targetAccountId?.let { accountsMap[it]?.name } ?: ""
                    val formattedAmt = String.format(Locale.US, "%.2f", tx.amountCents / 100.0)
                    val dateStr = sdf.format(Date(tx.timestamp))
                    val escapedNote = tx.note.replace("\"", "\"\"")
                    writer.write("${tx.id},${tx.type.name},${tx.amountCents},$formattedAmt,\"$catName\",\"$srcAcc\",\"$tgtAcc\",${tx.timestamp},\"$dateStr\",\"$escapedNote\",\"${tx.tags}\"\n")
                }
            }
            Result.success(transactions.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportToJson(destinationFile: File): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val root = JSONObject()
            val accountsArr = JSONArray()
            for (acc in queryAccounts()) {
                val obj = JSONObject().apply {
                    put("id", acc.id)
                    put("name", acc.name)
                    put("type", acc.type.name)
                    put("balanceCents", acc.balanceCents)
                    put("colorHex", acc.colorHex)
                    put("iconName", acc.iconName)
                    put("isExcluded", acc.isExcludedFromTotal)
                }
                accountsArr.put(obj)
            }
            root.put("accounts", accountsArr)

            val catsArr = JSONArray()
            for (cat in queryCategories()) {
                val obj = JSONObject().apply {
                    put("id", cat.id)
                    put("name", cat.name)
                    put("type", cat.type.name)
                    put("iconName", cat.iconName)
                    put("colorHex", cat.colorHex)
                    put("sortOrder", cat.sortOrder)
                    put("isDefault", cat.isDefault)
                }
                catsArr.put(obj)
            }
            root.put("categories", catsArr)

            val txArr = JSONArray()
            val txList = queryTransactions()
            for (tx in txList) {
                val obj = JSONObject().apply {
                    put("id", tx.id)
                    put("type", tx.type.name)
                    put("amountCents", tx.amountCents)
                    put("categoryId", tx.categoryId)
                    put("sourceAccountId", tx.sourceAccountId)
                    if (tx.targetAccountId != null) put("targetAccountId", tx.targetAccountId)
                    put("timestamp", tx.timestamp)
                    put("note", tx.note)
                    put("tags", tx.tags)
                    put("createdAt", tx.createdAt)
                }
                txArr.put(obj)
            }
            root.put("transactions", txArr)

            destinationFile.writeText(root.toString(2))
            Result.success(txList.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromJson(jsonString: String): Result<Int> = withContext(Dispatchers.IO) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val root = JSONObject(jsonString)
            val txArr = root.optJSONArray("transactions") ?: JSONArray()
            var importedCount = 0

            for (i in 0 until txArr.length()) {
                val obj = txArr.getJSONObject(i)
                val type = TransactionType.valueOf(obj.getString("type"))
                val amount = obj.getLong("amountCents")
                val catId = obj.getLong("categoryId")
                val srcAccId = obj.getLong("sourceAccountId")
                val tgtAccId = if (obj.has("targetAccountId") && !obj.isNull("targetAccountId")) obj.getLong("targetAccountId") else null
                val timestamp = obj.getLong("timestamp")
                val note = obj.optString("note", "")
                val tags = obj.optString("tags", "")
                val createdAt = obj.optLong("createdAt", System.currentTimeMillis())

                val cv = ContentValues().apply {
                    put(COL_TX_TYPE, type.name)
                    put(COL_TX_AMOUNT, amount)
                    put(COL_TX_CAT_ID, catId)
                    put(COL_TX_SRC_ACC_ID, srcAccId)
                    if (tgtAccId != null) put(COL_TX_TGT_ACC_ID, tgtAccId) else putNull(COL_TX_TGT_ACC_ID)
                    put(COL_TX_TIMESTAMP, timestamp)
                    put(COL_TX_NOTE, note)
                    put(COL_TX_TAGS, tags)
                    put(COL_TX_CREATED_AT, createdAt)
                }
                db.insert(TABLE_TRANSACTIONS, null, cv)
                importedCount++
            }

            db.setTransactionSuccessful()
            refreshAll()
            Result.success(importedCount)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            db.endTransaction()
        }
    }

    // --- Cursor Mappings ---

    private fun cursorToAccount(cursor: Cursor): AccountItem {
        return AccountItem(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ACC_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_NAME)),
            type = AccountType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_TYPE))),
            balanceCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ACC_BALANCE)),
            colorHex = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_COLOR)),
            iconName = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_ICON)),
            isExcludedFromTotal = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ACC_EXCLUDED)) == 1
        )
    }

    private fun cursorToCategory(cursor: Cursor): CategoryItem {
        return CategoryItem(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CAT_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_NAME)),
            type = TransactionType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_TYPE))),
            iconName = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_ICON)),
            colorHex = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_COLOR)),
            sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow(COL_CAT_SORT)),
            isDefault = cursor.getInt(cursor.getColumnIndexOrThrow(COL_CAT_DEFAULT)) == 1
        )
    }

    private fun cursorToTransaction(cursor: Cursor): TransactionRecord {
        val tgtIdx = cursor.getColumnIndexOrThrow(COL_TX_TGT_ACC_ID)
        val targetAccountId = if (cursor.isNull(tgtIdx)) null else cursor.getLong(tgtIdx)

        return TransactionRecord(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TX_ID)),
            type = TransactionType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_TX_TYPE))),
            amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TX_AMOUNT)),
            categoryId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TX_CAT_ID)),
            sourceAccountId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TX_SRC_ACC_ID)),
            targetAccountId = targetAccountId,
            timestamp = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TX_TIMESTAMP)),
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_TX_NOTE)),
            tags = cursor.getString(cursor.getColumnIndexOrThrow(COL_TX_TAGS)),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_TX_CREATED_AT))
        )
    }

    companion object {
        const val DB_NAME = "lumina_ledger.db"
        const val DB_VERSION = 1

        // Accounts
        const val TABLE_ACCOUNTS = "accounts"
        const val COL_ACC_ID = "id"
        const val COL_ACC_NAME = "name"
        const val COL_ACC_TYPE = "type"
        const val COL_ACC_BALANCE = "balance_cents"
        const val COL_ACC_COLOR = "color_hex"
        const val COL_ACC_ICON = "icon_name"
        const val COL_ACC_EXCLUDED = "is_excluded"

        // Categories
        const val TABLE_CATEGORIES = "categories"
        const val COL_CAT_ID = "id"
        const val COL_CAT_NAME = "name"
        const val COL_CAT_TYPE = "type"
        const val COL_CAT_ICON = "icon_name"
        const val COL_CAT_COLOR = "color_hex"
        const val COL_CAT_SORT = "sort_order"
        const val COL_CAT_DEFAULT = "is_default"

        // Transactions
        const val TABLE_TRANSACTIONS = "transactions"
        const val COL_TX_ID = "id"
        const val COL_TX_TYPE = "type"
        const val COL_TX_AMOUNT = "amount_cents"
        const val COL_TX_CAT_ID = "category_id"
        const val COL_TX_SRC_ACC_ID = "source_account_id"
        const val COL_TX_TGT_ACC_ID = "target_account_id"
        const val COL_TX_TIMESTAMP = "timestamp"
        const val COL_TX_NOTE = "note"
        const val COL_TX_TAGS = "tags"
        const val COL_TX_CREATED_AT = "created_at"
    }
}
