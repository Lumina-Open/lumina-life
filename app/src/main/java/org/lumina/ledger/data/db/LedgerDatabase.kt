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
import org.lumina.ledger.model.DebtItem
import org.lumina.ledger.model.DebtRepaymentRecord
import org.lumina.ledger.model.DebtType
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 纯原生、高性能、零第三方依赖 SQLite 数据库
 * 支持 WAL (Write-Ahead Logging) 模式与高并发事务安全性
 */
class LedgerDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _transactionsFlow = MutableStateFlow<List<TransactionRecord>>(emptyList())
    val transactionsFlow: StateFlow<List<TransactionRecord>> = _transactionsFlow.asStateFlow()

    private val _accountsFlow = MutableStateFlow<List<AccountItem>>(emptyList())
    val accountsFlow: StateFlow<List<AccountItem>> = _accountsFlow.asStateFlow()

    private val _categoriesFlow = MutableStateFlow<List<CategoryItem>>(emptyList())
    val categoriesFlow: StateFlow<List<CategoryItem>> = _categoriesFlow.asStateFlow()

    private val _debtsFlow = MutableStateFlow<List<DebtItem>>(emptyList())
    val debtsFlow: StateFlow<List<DebtItem>> = _debtsFlow.asStateFlow()

    private val _repaymentsFlow = MutableStateFlow<List<DebtRepaymentRecord>>(emptyList())
    val repaymentsFlow: StateFlow<List<DebtRepaymentRecord>> = _repaymentsFlow.asStateFlow()

    private val _recurringTransactionsFlow = MutableStateFlow<List<RecurringTransaction>>(emptyList())
    val recurringTransactionsFlow: StateFlow<List<RecurringTransaction>> = _recurringTransactionsFlow.asStateFlow()

    init {
        refreshAll()
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        // 1. Accounts 表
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
            );
            """.trimIndent()
        )

        // 2. Categories 表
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
            );
            """.trimIndent()
        )

        // 3. Transactions 表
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
            );
            """.trimIndent()
        )

        // 4. Debts 表 (负债管理)
        db.execSQL(
            """
            CREATE TABLE $TABLE_DEBTS (
                $COL_DEBT_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_DEBT_NAME TEXT NOT NULL,
                $COL_DEBT_TYPE TEXT NOT NULL,
                $COL_DEBT_TOTAL_PRINCIPAL INTEGER NOT NULL,
                $COL_DEBT_REMAINING_PRINCIPAL INTEGER NOT NULL,
                $COL_DEBT_INTEREST_RATE REAL NOT NULL,
                $COL_DEBT_MONTHLY_PAYMENT INTEGER NOT NULL,
                $COL_DEBT_DUE_DAY INTEGER NOT NULL,
                $COL_DEBT_TOTAL_PERIODS INTEGER NOT NULL,
                $COL_DEBT_REMAINING_PERIODS INTEGER NOT NULL,
                $COL_DEBT_LINKED_ACC_ID INTEGER,
                $COL_DEBT_NOTE TEXT NOT NULL DEFAULT '',
                $COL_DEBT_CREATED_AT INTEGER NOT NULL
            );
            """.trimIndent()
        )

        // 5. Debt Repayments 表 (还款记录)
        db.execSQL(
            """
            CREATE TABLE $TABLE_DEBT_REPAYMENTS (
                $COL_REPAY_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_REPAY_DEBT_ID INTEGER NOT NULL,
                $COL_REPAY_AMOUNT INTEGER NOT NULL,
                $COL_REPAY_PRINCIPAL INTEGER NOT NULL,
                $COL_REPAY_INTEREST INTEGER NOT NULL,
                $COL_REPAY_DATE INTEGER NOT NULL,
                $COL_REPAY_SRC_ACC_ID INTEGER,
                $COL_REPAY_NOTE TEXT NOT NULL DEFAULT '',
                $COL_REPAY_CREATED_AT INTEGER NOT NULL
            );
            """.trimIndent()
        )

        // 建立关键查询索引
        db.execSQL("CREATE INDEX idx_tx_timestamp ON $TABLE_TRANSACTIONS ($COL_TX_TIMESTAMP);")
        db.execSQL("CREATE INDEX idx_tx_src_acc ON $TABLE_TRANSACTIONS ($COL_TX_SRC_ACC_ID);")
        db.execSQL("CREATE INDEX idx_repay_debt_id ON $TABLE_DEBT_REPAYMENTS ($COL_REPAY_DEBT_ID);")

        // 6. Recurring Transactions table (monthly auto-entry rules)
        createRecurringTable(db)

        // 填充初始数据
        seedDefaultAccounts(db)
        seedDefaultCategories(db)
    }

    private fun createRecurringTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_RECURRING (
                $COL_REC_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COL_REC_NAME TEXT NOT NULL,
                $COL_REC_TYPE TEXT NOT NULL,
                $COL_REC_AMOUNT INTEGER NOT NULL,
                $COL_REC_CAT_ID INTEGER NOT NULL,
                $COL_REC_SRC_ACC_ID INTEGER NOT NULL,
                $COL_REC_TGT_ACC_ID INTEGER,
                $COL_REC_DAY INTEGER NOT NULL,
                $COL_REC_HOUR INTEGER NOT NULL DEFAULT 9,
                $COL_REC_MINUTE INTEGER NOT NULL DEFAULT 0,
                $COL_REC_ENABLED INTEGER NOT NULL DEFAULT 1,
                $COL_REC_START_YM TEXT NOT NULL,
                $COL_REC_LAST_EXEC_YM TEXT,
                $COL_REC_NOTE TEXT NOT NULL DEFAULT '',
                $COL_REC_CREATED_AT INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rec_enabled ON $TABLE_RECURRING ($COL_REC_ENABLED);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 5) {
            createRecurringTable(db)
        }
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
            Triple("房贷/负债还款", "account_balance", "#E11D48"),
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
            val debts = queryDebts()
            val repayments = queryRepayments()
            val recurring = queryRecurringTransactions()

            _accountsFlow.value = accounts
            _categoriesFlow.value = categories
            _transactionsFlow.value = transactions
            _debtsFlow.value = debts
            _repaymentsFlow.value = repayments
            _recurringTransactionsFlow.value = recurring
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

    private fun queryDebts(): List<DebtItem> {
        val list = mutableListOf<DebtItem>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_DEBTS ORDER BY $COL_DEBT_REMAINING_PRINCIPAL DESC, $COL_DEBT_ID ASC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToDebt(cursor))
            }
        }
        return list
    }

    private fun queryRepayments(): List<DebtRepaymentRecord> {
        val list = mutableListOf<DebtRepaymentRecord>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_DEBT_REPAYMENTS ORDER BY $COL_REPAY_DATE DESC, $COL_REPAY_ID DESC", null).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToRepayment(cursor))
            }
        }
        return list
    }

    fun queryRecurringTransactions(): List<RecurringTransaction> {
        val list = mutableListOf<RecurringTransaction>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT * FROM $TABLE_RECURRING ORDER BY $COL_REC_ENABLED DESC, $COL_REC_DAY ASC, $COL_REC_HOUR ASC, $COL_REC_MINUTE ASC, $COL_REC_ID ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(cursorToRecurring(cursor))
            }
        }
        return list
    }

    // --- Atomic Transactions ---

    fun insertTransaction(record: TransactionRecord): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val id = insertTransactionInOpenTx(db, record)
            db.setTransactionSuccessful()
            refreshAll()
            return id
        } finally {
            db.endTransaction()
        }
    }

    private fun insertTransactionInOpenTx(db: SQLiteDatabase, record: TransactionRecord): Long {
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

        return id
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

    fun updateTransaction(record: TransactionRecord) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            var oldRecord: TransactionRecord? = null
            db.rawQuery("SELECT * FROM $TABLE_TRANSACTIONS WHERE $COL_TX_ID = ?", arrayOf(record.id.toString())).use { cursor ->
                if (cursor.moveToFirst()) {
                    oldRecord = cursorToTransaction(cursor)
                }
            }

            if (oldRecord != null) {
                // 1. Revert old record's account balance impact
                when (oldRecord!!.type) {
                    TransactionType.EXPENSE -> {
                        db.execSQL(
                            "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE + ? WHERE $COL_ACC_ID = ?",
                            arrayOf(oldRecord!!.amountCents, oldRecord!!.sourceAccountId)
                        )
                    }
                    TransactionType.INCOME -> {
                        db.execSQL(
                            "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                            arrayOf(oldRecord!!.amountCents, oldRecord!!.sourceAccountId)
                        )
                    }
                    TransactionType.TRANSFER -> {
                        if (oldRecord!!.targetAccountId != null) {
                            db.execSQL(
                                "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE + ? WHERE $COL_ACC_ID = ?",
                                arrayOf(oldRecord!!.amountCents, oldRecord!!.sourceAccountId)
                            )
                            db.execSQL(
                                "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                                arrayOf(oldRecord!!.amountCents, oldRecord!!.targetAccountId)
                            )
                        }
                    }
                }

                // 2. Apply new record's account balance impact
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

                // 3. Update transaction row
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
                }
                db.update(TABLE_TRANSACTIONS, cv, "$COL_TX_ID = ?", arrayOf(record.id.toString()))
            }

            db.setTransactionSuccessful()
            refreshAll()
        } finally {
            db.endTransaction()
        }
    }

    // --- Debt & Liability Operations ---

    fun insertDebt(debt: DebtItem): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_DEBT_NAME, debt.name)
            put(COL_DEBT_TYPE, debt.type.name)
            put(COL_DEBT_TOTAL_PRINCIPAL, debt.totalPrincipalCents)
            put(COL_DEBT_REMAINING_PRINCIPAL, debt.remainingPrincipalCents)
            put(COL_DEBT_INTEREST_RATE, debt.interestRatePercent)
            put(COL_DEBT_MONTHLY_PAYMENT, debt.monthlyPaymentCents)
            put(COL_DEBT_DUE_DAY, debt.dueDayOfMonth)
            put(COL_DEBT_TOTAL_PERIODS, debt.totalPeriods)
            put(COL_DEBT_REMAINING_PERIODS, debt.remainingPeriods)
            if (debt.linkedAccountId != null) {
                put(COL_DEBT_LINKED_ACC_ID, debt.linkedAccountId)
            } else {
                putNull(COL_DEBT_LINKED_ACC_ID)
            }
            put(COL_DEBT_NOTE, debt.note)
            put(COL_DEBT_CREATED_AT, debt.createdAt)
        }
        val id = db.insert(TABLE_DEBTS, null, cv)
        refreshAll()
        return id
    }

    fun deleteDebt(debtId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete(TABLE_DEBT_REPAYMENTS, "$COL_REPAY_DEBT_ID = ?", arrayOf(debtId.toString()))
            db.delete(TABLE_DEBTS, "$COL_DEBT_ID = ?", arrayOf(debtId.toString()))
            db.setTransactionSuccessful()
            refreshAll()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * 记录负债还款
     * @param deductFromAccount 用户可自主选择是否联动扣减资产账户资金
     */
    fun recordDebtRepayment(
        debtId: Long,
        amountCents: Long,
        principalCents: Long,
        interestCents: Long,
        sourceAccountId: Long?,
        deductFromAccount: Boolean,
        note: String
    ): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // 1. 扣减负债剩余本金与剩余期数
            db.execSQL(
                """
                UPDATE $TABLE_DEBTS 
                SET $COL_DEBT_REMAINING_PRINCIPAL = MAX(0, $COL_DEBT_REMAINING_PRINCIPAL - ?),
                    $COL_DEBT_REMAINING_PERIODS = MAX(0, $COL_DEBT_REMAINING_PERIODS - 1)
                WHERE $COL_DEBT_ID = ?
                """.trimIndent(),
                arrayOf(principalCents, debtId)
            )

            // 2. 如果开启联动扣款，扣减资产账户并记录支出交易
            if (deductFromAccount && sourceAccountId != null) {
                db.execSQL(
                    "UPDATE $TABLE_ACCOUNTS SET $COL_ACC_BALANCE = $COL_ACC_BALANCE - ? WHERE $COL_ACC_ID = ?",
                    arrayOf(amountCents, sourceAccountId)
                )

                // 查找或使用默认还款分类
                var repaymentCatId = 7L // 默认为预置的房贷/负债还款
                db.rawQuery("SELECT $COL_CAT_ID FROM $TABLE_CATEGORIES WHERE $COL_CAT_NAME LIKE '%还款%' LIMIT 1", null).use { c ->
                    if (c.moveToFirst()) repaymentCatId = c.getLong(0)
                }

                val txCv = ContentValues().apply {
                    put(COL_TX_TYPE, TransactionType.EXPENSE.name)
                    put(COL_TX_AMOUNT, amountCents)
                    put(COL_TX_CAT_ID, repaymentCatId)
                    put(COL_TX_SRC_ACC_ID, sourceAccountId)
                    putNull(COL_TX_TGT_ACC_ID)
                    put(COL_TX_TIMESTAMP, System.currentTimeMillis())
                    put(COL_TX_NOTE, if (note.isBlank()) "负债还款 (本金 $principalCents, 利息 $interestCents)" else note)
                    put(COL_TX_TAGS, "还款,负债")
                    put(COL_TX_CREATED_AT, System.currentTimeMillis())
                }
                db.insert(TABLE_TRANSACTIONS, null, txCv)
            }

            // 3. 记录还款流水
            val repayCv = ContentValues().apply {
                put(COL_REPAY_DEBT_ID, debtId)
                put(COL_REPAY_AMOUNT, amountCents)
                put(COL_REPAY_PRINCIPAL, principalCents)
                put(COL_REPAY_INTEREST, interestCents)
                put(COL_REPAY_DATE, System.currentTimeMillis())
                if (sourceAccountId != null) {
                    put(COL_REPAY_SRC_ACC_ID, sourceAccountId)
                } else {
                    putNull(COL_REPAY_SRC_ACC_ID)
                }
                put(COL_REPAY_NOTE, note)
                put(COL_REPAY_CREATED_AT, System.currentTimeMillis())
            }
            val id = db.insert(TABLE_DEBT_REPAYMENTS, null, repayCv)

            db.setTransactionSuccessful()
            refreshAll()
            return id
        } finally {
            db.endTransaction()
        }
    }

    // --- Accounts & Categories CRUD ---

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

    // --- Recurring Transactions CRUD & Idempotent Execution ---

    fun insertRecurringTransaction(rule: RecurringTransaction): Long {
        val db = writableDatabase
        val cv = recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = true)
        val id = db.insert(TABLE_RECURRING, null, cv)
        refreshAll()
        return id
    }

    fun updateRecurringTransaction(rule: RecurringTransaction) {
        val db = writableDatabase
        val cv = recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = false)
        db.update(TABLE_RECURRING, cv, "$COL_REC_ID = ?", arrayOf(rule.id.toString()))
        refreshAll()
    }

    fun setRecurringTransactionEnabled(id: Long, enabled: Boolean) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_REC_ENABLED, if (enabled) 1 else 0)
        }
        db.update(TABLE_RECURRING, cv, "$COL_REC_ID = ?", arrayOf(id.toString()))
        refreshAll()
    }

    fun deleteRecurringTransaction(id: Long) {
        val db = writableDatabase
        db.delete(TABLE_RECURRING, "$COL_REC_ID = ?", arrayOf(id.toString()))
        refreshAll()
    }

    /**
     * Atomically and idempotently records a monthly recurring bill for [yearMonth].
     * Returns the inserted transaction ID, or null if the rule is missing, disabled,
     * or already executed for [yearMonth] or later.
     */
    fun executeRecurringForMonth(
        ruleId: Long,
        yearMonth: String,
        scheduledTimestamp: Long
    ): Long? {
        val db = writableDatabase
        db.beginTransaction()
        try {
            var rule: RecurringTransaction? = null
            db.rawQuery(
                "SELECT * FROM $TABLE_RECURRING WHERE $COL_REC_ID = ? LIMIT 1",
                arrayOf(ruleId.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    rule = cursorToRecurring(cursor)
                }
            }

            val targetRule = rule ?: return null
            if (!targetRule.isEnabled) return null
            if (targetRule.lastExecutedYearMonth != null && targetRule.lastExecutedYearMonth >= yearMonth) {
                return null
            }

            val txRecord = TransactionRecord(
                type = targetRule.type,
                amountCents = targetRule.amountCents,
                categoryId = targetRule.categoryId,
                sourceAccountId = targetRule.sourceAccountId,
                targetAccountId = targetRule.targetAccountId,
                timestamp = scheduledTimestamp,
                note = targetRule.note.ifBlank { targetRule.name },
                tags = "固定账单",
                createdAt = System.currentTimeMillis()
            )
            val txId = insertTransactionInOpenTx(db, txRecord)

            val updateCv = ContentValues().apply {
                put(COL_REC_LAST_EXEC_YM, yearMonth)
            }
            db.update(TABLE_RECURRING, updateCv, "$COL_REC_ID = ?", arrayOf(ruleId.toString()))

            db.setTransactionSuccessful()
            refreshAll()
            return txId
        } finally {
            db.endTransaction()
        }
    }

    private fun recurringToContentValues(
        rule: RecurringTransaction,
        includeLastExecuted: Boolean,
        includeCreatedAt: Boolean
    ): ContentValues {
        return ContentValues().apply {
            put(COL_REC_NAME, rule.name)
            put(COL_REC_TYPE, rule.type.name)
            put(COL_REC_AMOUNT, rule.amountCents)
            put(COL_REC_CAT_ID, rule.categoryId)
            put(COL_REC_SRC_ACC_ID, rule.sourceAccountId)
            if (rule.targetAccountId != null) {
                put(COL_REC_TGT_ACC_ID, rule.targetAccountId)
            } else {
                putNull(COL_REC_TGT_ACC_ID)
            }
            put(COL_REC_DAY, rule.dayOfMonth.coerceIn(1, 31))
            put(COL_REC_HOUR, rule.hourOfDay.coerceIn(0, 23))
            put(COL_REC_MINUTE, rule.minute.coerceIn(0, 59))
            put(COL_REC_ENABLED, if (rule.isEnabled) 1 else 0)
            put(COL_REC_START_YM, rule.startYearMonth)
            if (includeLastExecuted) {
                if (rule.lastExecutedYearMonth != null) {
                    put(COL_REC_LAST_EXEC_YM, rule.lastExecutedYearMonth)
                } else {
                    putNull(COL_REC_LAST_EXEC_YM)
                }
            }
            put(COL_REC_NOTE, rule.note)
            if (includeCreatedAt) {
                put(COL_REC_CREATED_AT, rule.createdAt)
            }
        }
    }

    // --- Cursors ---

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

    private fun cursorToDebt(cursor: Cursor): DebtItem {
        val linkedIdx = cursor.getColumnIndexOrThrow(COL_DEBT_LINKED_ACC_ID)
        val linkedAccId = if (cursor.isNull(linkedIdx)) null else cursor.getLong(linkedIdx)

        return DebtItem(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DEBT_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_DEBT_NAME)),
            type = DebtType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_DEBT_TYPE))),
            totalPrincipalCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DEBT_TOTAL_PRINCIPAL)),
            remainingPrincipalCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DEBT_REMAINING_PRINCIPAL)),
            interestRatePercent = cursor.getDouble(cursor.getColumnIndexOrThrow(COL_DEBT_INTEREST_RATE)),
            monthlyPaymentCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DEBT_MONTHLY_PAYMENT)),
            dueDayOfMonth = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DEBT_DUE_DAY)),
            totalPeriods = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DEBT_TOTAL_PERIODS)),
            remainingPeriods = cursor.getInt(cursor.getColumnIndexOrThrow(COL_DEBT_REMAINING_PERIODS)),
            linkedAccountId = linkedAccId,
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_DEBT_NOTE)),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_DEBT_CREATED_AT))
        )
    }

    private fun cursorToRepayment(cursor: Cursor): DebtRepaymentRecord {
        val srcIdx = cursor.getColumnIndexOrThrow(COL_REPAY_SRC_ACC_ID)
        val srcAccId = if (cursor.isNull(srcIdx)) null else cursor.getLong(srcIdx)

        return DebtRepaymentRecord(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_ID)),
            debtId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_DEBT_ID)),
            amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_AMOUNT)),
            principalCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_PRINCIPAL)),
            interestCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_INTEREST)),
            paymentDate = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_DATE)),
            sourceAccountId = srcAccId,
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_REPAY_NOTE)),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REPAY_CREATED_AT))
        )
    }

    private fun cursorToRecurring(cursor: Cursor): RecurringTransaction {
        val tgtIdx = cursor.getColumnIndexOrThrow(COL_REC_TGT_ACC_ID)
        val targetAccId = if (cursor.isNull(tgtIdx)) null else cursor.getLong(tgtIdx)
        val lastExecIdx = cursor.getColumnIndexOrThrow(COL_REC_LAST_EXEC_YM)
        val lastExecYm = if (cursor.isNull(lastExecIdx)) null else cursor.getString(lastExecIdx)

        return RecurringTransaction(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_NAME)),
            type = TransactionType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_TYPE))),
            amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_AMOUNT)),
            categoryId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_CAT_ID)),
            sourceAccountId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_SRC_ACC_ID)),
            targetAccountId = targetAccId,
            dayOfMonth = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_DAY)),
            hourOfDay = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_HOUR)),
            minute = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_MINUTE)),
            isEnabled = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_ENABLED)) == 1,
            startYearMonth = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_START_YM)),
            lastExecutedYearMonth = lastExecYm,
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_NOTE)),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_CREATED_AT))
        )
    }

    // --- Export / Import ---

    suspend fun exportToCsv(destinationFile: File): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val transactions = queryTransactions()
            val accountsMap = queryAccounts().associateBy { it.id }
            val categoriesMap = queryCategories().associateBy { it.id }
            val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

            destinationFile.bufferedWriter().use { writer ->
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

            // Export Debts
            val debtsArr = JSONArray()
            for (d in queryDebts()) {
                val obj = JSONObject().apply {
                    put("id", d.id)
                    put("name", d.name)
                    put("type", d.type.name)
                    put("totalPrincipalCents", d.totalPrincipalCents)
                    put("remainingPrincipalCents", d.remainingPrincipalCents)
                    put("interestRatePercent", d.interestRatePercent)
                    put("monthlyPaymentCents", d.monthlyPaymentCents)
                    put("dueDayOfMonth", d.dueDayOfMonth)
                    put("totalPeriods", d.totalPeriods)
                    put("remainingPeriods", d.remainingPeriods)
                    if (d.linkedAccountId != null) put("linkedAccountId", d.linkedAccountId)
                    put("note", d.note)
                    put("createdAt", d.createdAt)
                }
                debtsArr.put(obj)
            }
            root.put("debts", debtsArr)

            // Export Recurring Transactions
            val recurringArr = JSONArray()
            for (rule in queryRecurringTransactions()) {
                val obj = JSONObject().apply {
                    put("id", rule.id)
                    put("name", rule.name)
                    put("type", rule.type.name)
                    put("amountCents", rule.amountCents)
                    put("categoryId", rule.categoryId)
                    put("sourceAccountId", rule.sourceAccountId)
                    if (rule.targetAccountId != null) put("targetAccountId", rule.targetAccountId)
                    put("dayOfMonth", rule.dayOfMonth)
                    put("hourOfDay", rule.hourOfDay)
                    put("minute", rule.minute)
                    put("isEnabled", rule.isEnabled)
                    put("startYearMonth", rule.startYearMonth)
                    if (rule.lastExecutedYearMonth != null) put("lastExecutedYearMonth", rule.lastExecutedYearMonth)
                    put("note", rule.note)
                    put("createdAt", rule.createdAt)
                }
                recurringArr.put(obj)
            }
            root.put("recurringTransactions", recurringArr)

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

            val recurringArr = root.optJSONArray("recurringTransactions")
            if (recurringArr != null) {
                for (i in 0 until recurringArr.length()) {
                    val obj = recurringArr.getJSONObject(i)
                    val rule = RecurringTransaction(
                        name = obj.getString("name"),
                        type = TransactionType.valueOf(obj.getString("type")),
                        amountCents = obj.getLong("amountCents"),
                        categoryId = obj.getLong("categoryId"),
                        sourceAccountId = obj.getLong("sourceAccountId"),
                        targetAccountId = if (obj.has("targetAccountId") && !obj.isNull("targetAccountId")) {
                            obj.getLong("targetAccountId")
                        } else null,
                        dayOfMonth = obj.getInt("dayOfMonth").coerceIn(1, 31),
                        hourOfDay = obj.optInt("hourOfDay", 9).coerceIn(0, 23),
                        minute = obj.optInt("minute", 0).coerceIn(0, 59),
                        isEnabled = obj.optBoolean("isEnabled", true),
                        startYearMonth = obj.getString("startYearMonth"),
                        lastExecutedYearMonth = if (obj.has("lastExecutedYearMonth") && !obj.isNull("lastExecutedYearMonth")) {
                            obj.getString("lastExecutedYearMonth")
                        } else null,
                        note = obj.optString("note", ""),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                    )
                    db.insert(
                        TABLE_RECURRING,
                        null,
                        recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = true)
                    )
                }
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

    companion object {
        const val DB_NAME = "lumina_ledger.db"
        const val DB_VERSION = 5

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

        // Debts
        const val TABLE_DEBTS = "debts"
        const val COL_DEBT_ID = "id"
        const val COL_DEBT_NAME = "name"
        const val COL_DEBT_TYPE = "type"
        const val COL_DEBT_TOTAL_PRINCIPAL = "total_principal_cents"
        const val COL_DEBT_REMAINING_PRINCIPAL = "remaining_principal_cents"
        const val COL_DEBT_INTEREST_RATE = "interest_rate_percent"
        const val COL_DEBT_MONTHLY_PAYMENT = "monthly_payment_cents"
        const val COL_DEBT_DUE_DAY = "due_day_of_month"
        const val COL_DEBT_TOTAL_PERIODS = "total_periods"
        const val COL_DEBT_REMAINING_PERIODS = "remaining_periods"
        const val COL_DEBT_LINKED_ACC_ID = "linked_account_id"
        const val COL_DEBT_NOTE = "note"
        const val COL_DEBT_CREATED_AT = "created_at"

        // Debt Repayments
        const val TABLE_DEBT_REPAYMENTS = "debt_repayments"
        const val COL_REPAY_ID = "id"
        const val COL_REPAY_DEBT_ID = "debt_id"
        const val COL_REPAY_AMOUNT = "amount_cents"
        const val COL_REPAY_PRINCIPAL = "principal_cents"
        const val COL_REPAY_INTEREST = "interest_cents"
        const val COL_REPAY_DATE = "payment_date"
        const val COL_REPAY_SRC_ACC_ID = "source_account_id"
        const val COL_REPAY_NOTE = "note"
        const val COL_REPAY_CREATED_AT = "created_at"

        // Recurring Transactions
        const val TABLE_RECURRING = "recurring_transactions"
        const val COL_REC_ID = "id"
        const val COL_REC_NAME = "name"
        const val COL_REC_TYPE = "type"
        const val COL_REC_AMOUNT = "amount_cents"
        const val COL_REC_CAT_ID = "category_id"
        const val COL_REC_SRC_ACC_ID = "source_account_id"
        const val COL_REC_TGT_ACC_ID = "target_account_id"
        const val COL_REC_DAY = "day_of_month"
        const val COL_REC_HOUR = "hour_of_day"
        const val COL_REC_MINUTE = "minute"
        const val COL_REC_ENABLED = "is_enabled"
        const val COL_REC_START_YM = "start_year_month"
        const val COL_REC_LAST_EXEC_YM = "last_executed_year_month"
        const val COL_REC_NOTE = "note"
        const val COL_REC_CREATED_AT = "created_at"
    }
}
