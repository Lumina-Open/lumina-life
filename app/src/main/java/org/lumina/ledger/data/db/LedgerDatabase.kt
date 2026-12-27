package org.lumina.ledger.data.db

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import org.lumina.ledger.model.RecurringFrequency
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.model.formatCategoryDisplayName
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 纯原生、高性能、零第三方依赖 SQLite 数据库
 * 支持 WAL (Write-Ahead Logging) 模式与高并发事务安全性
 */
class LedgerDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    @OptIn(ExperimentalCoroutinesApi::class)
    internal val dbDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val scope = CoroutineScope(SupervisorJob() + dbDispatcher)

    fun enqueueWrite(block: () -> Unit) {
        scope.launch { block() }
    }

    internal fun enqueueAsync(block: suspend () -> Unit) {
        scope.launch { block() }
    }

    suspend fun deleteAccountAsync(accountId: Long): Boolean = withContext(dbDispatcher) {
        deleteAccount(accountId)
    }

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
                $COL_ACC_EXCLUDED INTEGER NOT NULL DEFAULT 0,
                $COL_ACC_SORT INTEGER NOT NULL DEFAULT 0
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
                $COL_CAT_DEFAULT INTEGER NOT NULL DEFAULT 1,
                $COL_CAT_PARENT_ID INTEGER DEFAULT NULL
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
                $COL_REC_FREQUENCY TEXT NOT NULL DEFAULT 'MONTHLY',
                $COL_REC_MONTH INTEGER NOT NULL DEFAULT 1,
                $COL_REC_DAY INTEGER NOT NULL DEFAULT 1,
                $COL_REC_HOUR INTEGER NOT NULL DEFAULT 9,
                $COL_REC_MINUTE INTEGER NOT NULL DEFAULT 0,
                $COL_REC_ENABLED INTEGER NOT NULL DEFAULT 1,
                $COL_REC_START_DATE TEXT NOT NULL DEFAULT '',
                $COL_REC_END_DATE TEXT,
                $COL_REC_LAST_EXEC_DATE TEXT,
                $COL_REC_START_YM TEXT NOT NULL DEFAULT '',
                $COL_REC_LAST_EXEC_YM TEXT,
                $COL_REC_TAGS TEXT NOT NULL DEFAULT '周期账',
                $COL_REC_NOTE TEXT NOT NULL DEFAULT '',
                $COL_REC_CREATED_AT INTEGER NOT NULL
            );
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_rec_enabled ON $TABLE_RECURRING ($COL_REC_ENABLED);")
    }

    private fun migrateRecurringTableToV6(db: SQLiteDatabase) {
        createRecurringTable(db)
        val existingColumns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info($TABLE_RECURRING)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    existingColumns.add(cursor.getString(nameIdx))
                }
            }
        }

        if (COL_REC_FREQUENCY !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_RECURRING ADD COLUMN $COL_REC_FREQUENCY TEXT NOT NULL DEFAULT 'MONTHLY'")
        }
        if (COL_REC_MONTH !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_RECURRING ADD COLUMN $COL_REC_MONTH INTEGER NOT NULL DEFAULT 1")
        }
        if (COL_REC_START_DATE !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_RECURRING ADD COLUMN $COL_REC_START_DATE TEXT NOT NULL DEFAULT ''")
        }
        if (COL_REC_END_DATE !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_RECURRING ADD COLUMN $COL_REC_END_DATE TEXT")
        }
        if (COL_REC_LAST_EXEC_DATE !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_RECURRING ADD COLUMN $COL_REC_LAST_EXEC_DATE TEXT")
        }
        if (COL_REC_TAGS !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_RECURRING ADD COLUMN $COL_REC_TAGS TEXT NOT NULL DEFAULT '周期账'")
        }

        if (COL_REC_START_YM in existingColumns) {
            db.execSQL(
                "UPDATE $TABLE_RECURRING SET $COL_REC_START_DATE = $COL_REC_START_YM || '-01' " +
                    "WHERE ($COL_REC_START_DATE IS NULL OR $COL_REC_START_DATE = '') AND $COL_REC_START_YM != ''"
            )
        }
        if (COL_REC_LAST_EXEC_YM in existingColumns) {
            db.execSQL(
                "UPDATE $TABLE_RECURRING SET $COL_REC_LAST_EXEC_DATE = $COL_REC_LAST_EXEC_YM || '-' || " +
                    "CASE WHEN MIN($COL_REC_DAY, 28) < 10 THEN '0' || MIN($COL_REC_DAY, 28) ELSE '' || MIN($COL_REC_DAY, 28) END " +
                    "WHERE $COL_REC_LAST_EXEC_DATE IS NULL AND $COL_REC_LAST_EXEC_YM IS NOT NULL AND $COL_REC_LAST_EXEC_YM != ''"
            )
        }
    }

    private fun migrateCategoriesTableToV7(db: SQLiteDatabase) {
        val existingColumns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info($TABLE_CATEGORIES)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    existingColumns.add(cursor.getString(nameIdx))
                }
            }
        }
        if (COL_CAT_PARENT_ID !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_CATEGORIES ADD COLUMN $COL_CAT_PARENT_ID INTEGER DEFAULT NULL")
        }
        seedDefaultSubcategoriesIfMissing(db)
    }

    private fun migrateAccountsTableToV8(db: SQLiteDatabase) {
        val existingColumns = mutableSetOf<String>()
        db.rawQuery("PRAGMA table_info($TABLE_ACCOUNTS)", null).use { cursor ->
            val nameIdx = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIdx >= 0) {
                    existingColumns.add(cursor.getString(nameIdx))
                }
            }
        }
        if (COL_ACC_SORT !in existingColumns) {
            db.execSQL("ALTER TABLE $TABLE_ACCOUNTS ADD COLUMN $COL_ACC_SORT INTEGER NOT NULL DEFAULT 0")
            val accountIds = mutableListOf<Long>()
            db.rawQuery("SELECT $COL_ACC_ID FROM $TABLE_ACCOUNTS ORDER BY $COL_ACC_ID ASC", null).use { cursor ->
                while (cursor.moveToNext()) {
                    accountIds.add(cursor.getLong(0))
                }
            }
            accountIds.forEachIndexed { index, accountId ->
                val cv = ContentValues().apply { put(COL_ACC_SORT, index) }
                db.update(TABLE_ACCOUNTS, cv, "$COL_ACC_ID = ?", arrayOf(accountId.toString()))
            }
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 6) {
            migrateRecurringTableToV6(db)
        }
        if (oldVersion < 7) {
            migrateCategoriesTableToV7(db)
        }
        if (oldVersion < 8) {
            migrateAccountsTableToV8(db)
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
        initialAccounts.forEachIndexed { index, (name, type, color) ->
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
                put(COL_ACC_SORT, index)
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
            Triple("通讯网络", "phone_android", "#0EA5E9"),
            Triple("人情社交", "card_giftcard", "#F97316"),
            Triple("房贷/负债还款", "account_balance", "#E11D48"),
            Triple("医疗保健", "local_hospital", "#EF4444"),
            Triple("学习进修", "school", "#14B8A6"),
            Triple("其他支出", "more_horiz", "#64748B")
        )
        expenseCats.forEachIndexed { index, (name, icon, color) ->
            insertDefaultCategoryRow(db, name, TransactionType.EXPENSE, icon, color, index, null)
        }

        val incomeCats = listOf(
            Triple("工资薪酬", "account_balance_wallet", "#10B981"),
            Triple("奖金津贴", "card_giftcard", "#F59E0B"),
            Triple("理财收益", "trending_up", "#06B6D4"),
            Triple("兼职副业", "work", "#8B5CF6"),
            Triple("其他收入", "add_circle", "#64748B")
        )
        incomeCats.forEachIndexed { index, (name, icon, color) ->
            insertDefaultCategoryRow(db, name, TransactionType.INCOME, icon, color, index, null)
        }

        seedDefaultSubcategoriesIfMissing(db)
    }

    private fun seedDefaultSubcategoriesIfMissing(db: SQLiteDatabase) {
        var hasSubcategories = false
        db.rawQuery(
            "SELECT 1 FROM $TABLE_CATEGORIES WHERE $COL_CAT_PARENT_ID IS NOT NULL LIMIT 1",
            null
        ).use { c ->
            hasSubcategories = c.moveToFirst()
        }
        if (hasSubcategories) return

        // Ensure extra iCost primary categories exist on upgraded databases too
        ensurePrimaryCategory(db, "通讯网络", TransactionType.EXPENSE, "phone_android", "#0EA5E9", 10)
        ensurePrimaryCategory(db, "人情社交", TransactionType.EXPENSE, "card_giftcard", "#F97316", 11)

        val expenseSubs = mapOf(
            "餐饮美食" to listOf(
                "早餐" to "bakery_dining",
                "午餐" to "restaurant",
                "晚餐" to "restaurant",
                "夜宵" to "fastfood",
                "咖啡奶茶" to "local_cafe",
                "零食饮品" to "fastfood",
                "聚餐请客" to "restaurant"
            ),
            "日用买菜" to listOf(
                "日用品" to "shopping_cart",
                "生鲜果蔬" to "shopping_cart",
                "纸品洗护" to "shopping_cart",
                "家居百货" to "home"
            ),
            "购物消费" to listOf(
                "服饰鞋包" to "checkroom",
                "数码家电" to "devices",
                "美妆护肤" to "face",
                "宠物用品" to "pets",
                "网购消费" to "shopping_bag"
            ),
            "交通出行" to listOf(
                "公交地铁" to "subway",
                "打车出行" to "local_taxi",
                "加油充电" to "local_gas_station",
                "停车高速" to "directions_car",
                "高铁机票" to "flight"
            ),
            "休闲娱乐" to listOf(
                "电影演出" to "movie",
                "游戏充值" to "sports_esports",
                "会员订阅" to "devices",
                "运动健身" to "fitness_center",
                "旅游度假" to "flight"
            ),
            "住房物业" to listOf(
                "房租" to "home",
                "电费" to "bolt",
                "水费" to "water_drop",
                "物业燃气" to "home"
            ),
            "通讯网络" to listOf(
                "手机话费" to "phone_android",
                "宽带网络" to "wifi",
                "云服务" to "devices"
            ),
            "人情社交" to listOf(
                "红包礼金" to "card_giftcard",
                "礼物赠送" to "redeem",
                "孝敬长辈" to "card_giftcard"
            ),
            "房贷/负债还款" to listOf(
                "房贷月供" to "account_balance",
                "车贷月供" to "directions_car",
                "信用卡还款" to "payment",
                "分期还款" to "credit_card"
            ),
            "医疗保健" to listOf(
                "门诊买药" to "local_hospital",
                "体检保健" to "local_hospital",
                "商业保险" to "savings"
            ),
            "学习进修" to listOf(
                "书籍资料" to "school",
                "课程培训" to "school",
                "考试认证" to "school"
            ),
            "其他支出" to listOf(
                "育儿支出" to "child_care",
                "公益捐赠" to "redeem",
                "其他杂项" to "more_horiz"
            )
        )

        val incomeSubs = mapOf(
            "工资薪酬" to listOf(
                "基本工资" to "account_balance_wallet",
                "绩效奖金" to "account_balance_wallet",
                "加班补贴" to "payments",
                "年终奖" to "card_giftcard"
            ),
            "奖金津贴" to listOf(
                "报销返款" to "payments",
                "节日补贴" to "card_giftcard",
                "红包收入" to "redeem"
            ),
            "理财收益" to listOf(
                "基金股票" to "trending_up",
                "银行利息" to "savings",
                "分红收益" to "trending_up"
            ),
            "兼职副业" to listOf(
                "副业收入" to "work",
                "闲置转让" to "shopping_bag"
            ),
            "其他收入" to listOf(
                "退款退税" to "add_circle",
                "意外所得" to "add_circle"
            )
        )

        insertSubcategoriesForType(db, TransactionType.EXPENSE, expenseSubs)
        insertSubcategoriesForType(db, TransactionType.INCOME, incomeSubs)
    }

    private fun ensurePrimaryCategory(
        db: SQLiteDatabase,
        name: String,
        type: TransactionType,
        icon: String,
        color: String,
        sortOrder: Int
    ) {
        var exists = false
        db.rawQuery(
            "SELECT $COL_CAT_ID FROM $TABLE_CATEGORIES WHERE $COL_CAT_NAME = ? AND $COL_CAT_TYPE = ? AND $COL_CAT_PARENT_ID IS NULL LIMIT 1",
            arrayOf(name, type.name)
        ).use { c ->
            exists = c.moveToFirst()
        }
        if (!exists) {
            insertDefaultCategoryRow(db, name, type, icon, color, sortOrder, null)
        }
    }

    private fun insertSubcategoriesForType(
        db: SQLiteDatabase,
        type: TransactionType,
        mapping: Map<String, List<Pair<String, String>>>
    ) {
        for ((parentName, subs) in mapping) {
            var parentId: Long? = null
            var parentColor = "#64748B"
            db.rawQuery(
                "SELECT $COL_CAT_ID, $COL_CAT_COLOR FROM $TABLE_CATEGORIES WHERE $COL_CAT_NAME = ? AND $COL_CAT_TYPE = ? AND $COL_CAT_PARENT_ID IS NULL LIMIT 1",
                arrayOf(parentName, type.name)
            ).use { c ->
                if (c.moveToFirst()) {
                    parentId = c.getLong(0)
                    parentColor = c.getString(1)
                }
            }
            val resolvedParentId = parentId ?: continue
            subs.forEachIndexed { idx, (subName, subIcon) ->
                insertDefaultCategoryRow(db, subName, type, subIcon, parentColor, idx, resolvedParentId)
            }
        }
    }

    private fun insertDefaultCategoryRow(
        db: SQLiteDatabase,
        name: String,
        type: TransactionType,
        icon: String,
        color: String,
        sortOrder: Int,
        parentId: Long?
    ) {
        val cv = ContentValues().apply {
            put(COL_CAT_NAME, name)
            put(COL_CAT_TYPE, type.name)
            put(COL_CAT_ICON, icon)
            put(COL_CAT_COLOR, color)
            put(COL_CAT_SORT, sortOrder)
            put(COL_CAT_DEFAULT, 1)
            if (parentId != null) {
                put(COL_CAT_PARENT_ID, parentId)
            } else {
                putNull(COL_CAT_PARENT_ID)
            }
        }
        db.insert(TABLE_CATEGORIES, null, cv)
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

    private fun refreshAccounts() {
        scope.launch {
            _accountsFlow.value = queryAccounts()
        }
    }

    private fun refreshCategories() {
        scope.launch {
            _categoriesFlow.value = queryCategories()
        }
    }

    private fun refreshTransactionsAndAccounts() {
        scope.launch {
            val accounts = queryAccounts()
            val transactions = queryTransactions()
            _accountsFlow.value = accounts
            _transactionsFlow.value = transactions
        }
    }

    private fun refreshDebtsAndLedger() {
        scope.launch {
            val accounts = queryAccounts()
            val transactions = queryTransactions()
            val debts = queryDebts()
            val repayments = queryRepayments()
            _accountsFlow.value = accounts
            _transactionsFlow.value = transactions
            _debtsFlow.value = debts
            _repaymentsFlow.value = repayments
        }
    }

    private fun refreshRecurring() {
        scope.launch {
            _recurringTransactionsFlow.value = queryRecurringTransactions()
        }
    }

    private fun refreshRecurringAndLedger() {
        scope.launch {
            val accounts = queryAccounts()
            val transactions = queryTransactions()
            val recurring = queryRecurringTransactions()
            _accountsFlow.value = accounts
            _transactionsFlow.value = transactions
            _recurringTransactionsFlow.value = recurring
        }
    }

    private fun queryAccounts(): List<AccountItem> {
        val list = mutableListOf<AccountItem>()
        val db = readableDatabase
        db.rawQuery("SELECT * FROM $TABLE_ACCOUNTS ORDER BY $COL_ACC_SORT ASC, $COL_ACC_ID ASC", null).use { cursor ->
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
        var committed = false
        val id: Long
        db.beginTransaction()
        try {
            id = insertTransactionInOpenTx(db, record)
            db.setTransactionSuccessful()
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshTransactionsAndAccounts()
        }
        return id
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
        var committed = false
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
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshTransactionsAndAccounts()
        }
    }

    fun updateTransaction(record: TransactionRecord) {
        val db = writableDatabase
        var committed = false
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
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshTransactionsAndAccounts()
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
        refreshDebtsAndLedger()
        return id
    }

    fun deleteDebt(debtId: Long) {
        val db = writableDatabase
        var committed = false
        db.beginTransaction()
        try {
            db.delete(TABLE_DEBT_REPAYMENTS, "$COL_REPAY_DEBT_ID = ?", arrayOf(debtId.toString()))
            db.delete(TABLE_DEBTS, "$COL_DEBT_ID = ?", arrayOf(debtId.toString()))
            db.setTransactionSuccessful()
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshDebtsAndLedger()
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
        var committed = false
        val id: Long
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
            id = db.insert(TABLE_DEBT_REPAYMENTS, null, repayCv)

            db.setTransactionSuccessful()
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshDebtsAndLedger()
        }
        return id
    }

    // --- Accounts & Categories CRUD ---

    fun insertAccount(
        name: String,
        type: AccountType,
        initialBalanceCents: Long,
        colorHex: String,
        iconName: String,
        isExcluded: Boolean = false
    ): Long {
        val db = writableDatabase
        var nextSortOrder = 0
        db.rawQuery("SELECT COALESCE(MAX($COL_ACC_SORT), -1) + 1 FROM $TABLE_ACCOUNTS", null).use { cursor ->
            if (cursor.moveToFirst()) {
                nextSortOrder = cursor.getInt(0)
            }
        }
        val cv = ContentValues().apply {
            put(COL_ACC_NAME, name)
            put(COL_ACC_TYPE, type.name)
            put(COL_ACC_BALANCE, initialBalanceCents)
            put(COL_ACC_COLOR, colorHex)
            put(COL_ACC_ICON, iconName)
            put(COL_ACC_EXCLUDED, if (isExcluded) 1 else 0)
            put(COL_ACC_SORT, nextSortOrder)
        }
        val id = db.insert(TABLE_ACCOUNTS, null, cv)
        refreshAccounts()
        return id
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
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_ACC_NAME, name)
            put(COL_ACC_TYPE, type.name)
            put(COL_ACC_BALANCE, balanceCents)
            put(COL_ACC_COLOR, colorHex)
            put(COL_ACC_ICON, iconName)
            put(COL_ACC_EXCLUDED, if (isExcluded) 1 else 0)
        }
        db.update(TABLE_ACCOUNTS, cv, "$COL_ACC_ID = ?", arrayOf(id.toString()))
        refreshAccounts()
    }

    fun updateAccountSortOrders(orderedAccountIds: List<Long>) {
        if (orderedAccountIds.isEmpty()) return
        val db = writableDatabase
        var committed = false
        db.beginTransaction()
        try {
            orderedAccountIds.forEachIndexed { index, accountId ->
                val cv = ContentValues().apply { put(COL_ACC_SORT, index) }
                db.update(TABLE_ACCOUNTS, cv, "$COL_ACC_ID = ?", arrayOf(accountId.toString()))
            }
            db.setTransactionSuccessful()
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshAccounts()
        }
    }

    /**
     * Deletes an account safely while preserving historical transactions and keeping
     * at least one account in the database.
     */
    fun deleteAccount(accountId: Long): Boolean {
        val db = writableDatabase
        var committed = false
        var deleted = false
        db.beginTransaction()
        try {
            var totalCount = 0
            db.rawQuery("SELECT COUNT(*) FROM $TABLE_ACCOUNTS", null).use { cursor ->
                if (cursor.moveToFirst()) {
                    totalCount = cursor.getInt(0)
                }
            }
            if (totalCount <= 1) return false

            var fallbackId: Long? = null
            db.rawQuery(
                "SELECT $COL_ACC_ID FROM $TABLE_ACCOUNTS WHERE $COL_ACC_ID != ? ORDER BY $COL_ACC_SORT ASC, $COL_ACC_ID ASC LIMIT 1",
                arrayOf(accountId.toString())
            ).use { cursor ->
                if (cursor.moveToFirst()) {
                    fallbackId = cursor.getLong(0)
                }
            }
            val resolvedFallbackId = fallbackId ?: return false

            // Clear linked account references on debts & repayment history without losing records
            db.execSQL(
                "UPDATE $TABLE_DEBTS SET $COL_DEBT_LINKED_ACC_ID = NULL WHERE $COL_DEBT_LINKED_ACC_ID = ?",
                arrayOf(accountId)
            )
            db.execSQL(
                "UPDATE $TABLE_DEBT_REPAYMENTS SET $COL_REPAY_SRC_ACC_ID = NULL WHERE $COL_REPAY_SRC_ACC_ID = ?",
                arrayOf(accountId)
            )

            // Reassign recurring rules referencing this account to fallback and disable invalid self-transfers
            db.execSQL(
                "UPDATE $TABLE_RECURRING SET $COL_REC_SRC_ACC_ID = ? WHERE $COL_REC_SRC_ACC_ID = ?",
                arrayOf(resolvedFallbackId, accountId)
            )
            db.execSQL(
                "UPDATE $TABLE_RECURRING SET $COL_REC_TGT_ACC_ID = ? WHERE $COL_REC_TGT_ACC_ID = ?",
                arrayOf(resolvedFallbackId, accountId)
            )
            db.execSQL(
                "UPDATE $TABLE_RECURRING SET $COL_REC_ENABLED = 0 WHERE $COL_REC_TYPE = ? AND $COL_REC_SRC_ACC_ID = $COL_REC_TGT_ACC_ID",
                arrayOf(TransactionType.TRANSFER.name)
            )

            val rows = db.delete(TABLE_ACCOUNTS, "$COL_ACC_ID = ?", arrayOf(accountId.toString()))
            if (rows > 0) {
                val remainingIds = mutableListOf<Long>()
                db.rawQuery(
                    "SELECT $COL_ACC_ID FROM $TABLE_ACCOUNTS ORDER BY $COL_ACC_SORT ASC, $COL_ACC_ID ASC",
                    null
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        remainingIds.add(cursor.getLong(0))
                    }
                }
                remainingIds.forEachIndexed { index, remainingId ->
                    val cv = ContentValues().apply { put(COL_ACC_SORT, index) }
                    db.update(TABLE_ACCOUNTS, cv, "$COL_ACC_ID = ?", arrayOf(remainingId.toString()))
                }
            }

            db.setTransactionSuccessful()
            committed = true
            deleted = rows > 0
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshAll()
        }
        return deleted
    }

    fun insertCategory(
        name: String,
        type: TransactionType,
        iconName: String,
        colorHex: String,
        parentId: Long? = null
    ): Long {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_CAT_NAME, name)
            put(COL_CAT_TYPE, type.name)
            put(COL_CAT_ICON, iconName)
            put(COL_CAT_COLOR, colorHex)
            put(COL_CAT_SORT, 100)
            put(COL_CAT_DEFAULT, 0)
            if (parentId != null) {
                put(COL_CAT_PARENT_ID, parentId)
            } else {
                putNull(COL_CAT_PARENT_ID)
            }
        }
        val id = db.insert(TABLE_CATEGORIES, null, cv)
        refreshCategories()
        return id
    }

    fun updateCategory(category: CategoryItem) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_CAT_NAME, category.name)
            put(COL_CAT_TYPE, category.type.name)
            put(COL_CAT_ICON, category.iconName)
            put(COL_CAT_COLOR, category.colorHex)
            put(COL_CAT_SORT, category.sortOrder)
            if (category.parentId != null) {
                put(COL_CAT_PARENT_ID, category.parentId)
            } else {
                putNull(COL_CAT_PARENT_ID)
            }
        }
        db.update(TABLE_CATEGORIES, cv, "$COL_CAT_ID = ?", arrayOf(category.id.toString()))
        refreshCategories()
    }

    /**
     * Deletes a category (and its subcategories if primary), safely reassigning any
     * existing transactions or recurring rules to its parent or a fallback category.
     */
    fun deleteCategory(categoryId: Long) {
        val db = writableDatabase
        var committed = false
        db.beginTransaction()
        try {
            var target: CategoryItem? = null
            db.rawQuery(
                "SELECT * FROM $TABLE_CATEGORIES WHERE $COL_CAT_ID = ? LIMIT 1",
                arrayOf(categoryId.toString())
            ).use { c ->
                if (c.moveToFirst()) {
                    target = cursorToCategory(c)
                }
            }
            val item = target ?: return

            val childIds = mutableListOf<Long>()
            db.rawQuery(
                "SELECT $COL_CAT_ID FROM $TABLE_CATEGORIES WHERE $COL_CAT_PARENT_ID = ?",
                arrayOf(categoryId.toString())
            ).use { c ->
                while (c.moveToNext()) {
                    childIds.add(c.getLong(0))
                }
            }
            val idsToRemove = listOf(categoryId) + childIds

            var fallbackId = item.parentId
            if (fallbackId == null) {
                db.rawQuery(
                    "SELECT $COL_CAT_ID FROM $TABLE_CATEGORIES WHERE $COL_CAT_TYPE = ? AND $COL_CAT_PARENT_ID IS NULL AND $COL_CAT_ID != ? ORDER BY $COL_CAT_SORT DESC, $COL_CAT_ID DESC LIMIT 1",
                    arrayOf(item.type.name, categoryId.toString())
                ).use { c ->
                    if (c.moveToFirst()) {
                        fallbackId = c.getLong(0)
                    }
                }
            }

            if (fallbackId != null) {
                for (removeId in idsToRemove) {
                    db.execSQL(
                        "UPDATE $TABLE_TRANSACTIONS SET $COL_TX_CAT_ID = ? WHERE $COL_TX_CAT_ID = ?",
                        arrayOf(fallbackId!!, removeId)
                    )
                    db.execSQL(
                        "UPDATE $TABLE_RECURRING SET $COL_REC_CAT_ID = ? WHERE $COL_REC_CAT_ID = ?",
                        arrayOf(fallbackId!!, removeId)
                    )
                }
            }

            for (removeId in idsToRemove) {
                db.delete(TABLE_CATEGORIES, "$COL_CAT_ID = ?", arrayOf(removeId.toString()))
            }

            db.setTransactionSuccessful()
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshAll()
        }
    }

    // --- Recurring Transactions CRUD & Idempotent Execution ---

    fun insertRecurringTransaction(rule: RecurringTransaction): Long {
        val db = writableDatabase
        val cv = recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = true)
        val id = db.insert(TABLE_RECURRING, null, cv)
        refreshRecurring()
        return id
    }

    fun updateRecurringTransaction(rule: RecurringTransaction) {
        val db = writableDatabase
        val cv = recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = false)
        db.update(TABLE_RECURRING, cv, "$COL_REC_ID = ?", arrayOf(rule.id.toString()))
        refreshRecurring()
    }

    fun setRecurringTransactionEnabled(id: Long, enabled: Boolean) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put(COL_REC_ENABLED, if (enabled) 1 else 0)
        }
        db.update(TABLE_RECURRING, cv, "$COL_REC_ID = ?", arrayOf(id.toString()))
        refreshRecurring()
    }

    fun deleteRecurringTransaction(id: Long) {
        val db = writableDatabase
        db.delete(TABLE_RECURRING, "$COL_REC_ID = ?", arrayOf(id.toString()))
        refreshRecurring()
    }

    /**
     * Atomically and idempotently records a recurring occurrence for [occurrenceDate] ("YYYY-MM-DD").
     * Returns the inserted transaction ID, or null if the rule is missing, disabled,
     * past its end date, or already executed on or after [occurrenceDate].
     */
    fun executeRecurringForDate(
        ruleId: Long,
        occurrenceDate: String,
        scheduledTimestamp: Long
    ): Long? {
        val db = writableDatabase
        var committed = false
        var txId: Long? = null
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
            if (targetRule.endDate != null && targetRule.endDate.isNotBlank() && occurrenceDate > targetRule.endDate) {
                return null
            }
            if (targetRule.lastExecutedDate != null && targetRule.lastExecutedDate >= occurrenceDate) {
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
                tags = targetRule.tags.ifBlank { "周期账" },
                createdAt = System.currentTimeMillis()
            )
            txId = insertTransactionInOpenTx(db, txRecord)

            val updateCv = ContentValues().apply {
                put(COL_REC_LAST_EXEC_DATE, occurrenceDate)
                put(COL_REC_LAST_EXEC_YM, occurrenceDate.take(7))
            }
            db.update(TABLE_RECURRING, updateCv, "$COL_REC_ID = ?", arrayOf(ruleId.toString()))

            db.setTransactionSuccessful()
            committed = true
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshRecurringAndLedger()
        }
        return txId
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
            put(COL_REC_FREQUENCY, rule.frequency.name)
            put(COL_REC_MONTH, rule.monthOfYear.coerceIn(1, 12))
            put(COL_REC_DAY, rule.dayOfMonth.coerceIn(1, 31))
            put(COL_REC_HOUR, rule.hourOfDay.coerceIn(0, 23))
            put(COL_REC_MINUTE, rule.minute.coerceIn(0, 59))
            put(COL_REC_ENABLED, if (rule.isEnabled) 1 else 0)
            put(COL_REC_START_DATE, rule.startDate)
            if (rule.endDate != null && rule.endDate.isNotBlank()) {
                put(COL_REC_END_DATE, rule.endDate)
            } else {
                putNull(COL_REC_END_DATE)
            }
            put(COL_REC_START_YM, rule.startDate.take(7))
            if (includeLastExecuted) {
                if (rule.lastExecutedDate != null && rule.lastExecutedDate.isNotBlank()) {
                    put(COL_REC_LAST_EXEC_DATE, rule.lastExecutedDate)
                    put(COL_REC_LAST_EXEC_YM, rule.lastExecutedDate.take(7))
                } else {
                    putNull(COL_REC_LAST_EXEC_DATE)
                    putNull(COL_REC_LAST_EXEC_YM)
                }
            }
            put(COL_REC_TAGS, rule.tags)
            put(COL_REC_NOTE, rule.note)
            if (includeCreatedAt) {
                put(COL_REC_CREATED_AT, rule.createdAt)
            }
        }
    }

    // --- Cursors ---

    private fun cursorToAccount(cursor: Cursor): AccountItem {
        val sortIdx = cursor.getColumnIndex(COL_ACC_SORT)
        val sortOrder = if (sortIdx >= 0 && !cursor.isNull(sortIdx)) {
            cursor.getInt(sortIdx)
        } else 0
        return AccountItem(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ACC_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_NAME)),
            type = AccountType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_TYPE))),
            balanceCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_ACC_BALANCE)),
            colorHex = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_COLOR)),
            iconName = cursor.getString(cursor.getColumnIndexOrThrow(COL_ACC_ICON)),
            isExcludedFromTotal = cursor.getInt(cursor.getColumnIndexOrThrow(COL_ACC_EXCLUDED)) == 1,
            sortOrder = sortOrder
        )
    }

    private fun cursorToCategory(cursor: Cursor): CategoryItem {
        val parentIdx = cursor.getColumnIndex(COL_CAT_PARENT_ID)
        val parentId = if (parentIdx >= 0 && !cursor.isNull(parentIdx)) {
            cursor.getLong(parentIdx)
        } else null

        return CategoryItem(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_CAT_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_NAME)),
            type = TransactionType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_TYPE))),
            iconName = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_ICON)),
            colorHex = cursor.getString(cursor.getColumnIndexOrThrow(COL_CAT_COLOR)),
            sortOrder = cursor.getInt(cursor.getColumnIndexOrThrow(COL_CAT_SORT)),
            isDefault = cursor.getInt(cursor.getColumnIndexOrThrow(COL_CAT_DEFAULT)) == 1,
            parentId = parentId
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

        val freqStr = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_FREQUENCY))
        val frequency = try {
            RecurringFrequency.valueOf(freqStr)
        } catch (_: Exception) {
            RecurringFrequency.MONTHLY
        }

        val endIdx = cursor.getColumnIndexOrThrow(COL_REC_END_DATE)
        val endDate = if (cursor.isNull(endIdx)) null else cursor.getString(endIdx)?.takeIf { it.isNotBlank() }

        val lastExecIdx = cursor.getColumnIndexOrThrow(COL_REC_LAST_EXEC_DATE)
        val lastExecDate = if (cursor.isNull(lastExecIdx)) null else cursor.getString(lastExecIdx)?.takeIf { it.isNotBlank() }

        val rawStartDate = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_START_DATE))
        val startYmFallback = cursor.getColumnIndex(COL_REC_START_YM).let { idx ->
            if (idx >= 0 && !cursor.isNull(idx)) cursor.getString(idx) else ""
        }
        val resolvedStartDate = rawStartDate.takeIf { it.isNotBlank() }
            ?: if (startYmFallback.isNotBlank()) "$startYmFallback-01" else java.time.LocalDate.now().toString()

        return RecurringTransaction(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_ID)),
            name = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_NAME)),
            type = TransactionType.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_TYPE))),
            amountCents = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_AMOUNT)),
            categoryId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_CAT_ID)),
            sourceAccountId = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_SRC_ACC_ID)),
            targetAccountId = targetAccId,
            frequency = frequency,
            monthOfYear = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_MONTH)).coerceIn(1, 12),
            dayOfMonth = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_DAY)).coerceIn(1, 31),
            hourOfDay = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_HOUR)).coerceIn(0, 23),
            minute = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_MINUTE)).coerceIn(0, 59),
            isEnabled = cursor.getInt(cursor.getColumnIndexOrThrow(COL_REC_ENABLED)) == 1,
            startDate = resolvedStartDate,
            endDate = endDate,
            lastExecutedDate = lastExecDate,
            tags = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_TAGS)),
            note = cursor.getString(cursor.getColumnIndexOrThrow(COL_REC_NOTE)),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COL_REC_CREATED_AT))
        )
    }

    // --- Export / Import ---

    suspend fun exportToCsv(destinationFile: File): Result<Int> = withContext(dbDispatcher) {
        try {
            destinationFile.outputStream().use { exportToCsv(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportToCsv(outputStream: OutputStream): Result<Int> = withContext(dbDispatcher) {
        try {
            val transactions = queryTransactions()
            val accountsMap = queryAccounts().associateBy { it.id }
            val categoriesMap = queryCategories().associateBy { it.id }
            val zoneId = ZoneId.systemDefault()
            val dateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.US)

            outputStream.bufferedWriter().use { writer ->
                writer.write("ID,Type,Amount(Cents),Amount(Formatted),Category,SourceAccount,TargetAccount,Timestamp,DateTime,Note,Tags\n")
                for (tx in transactions) {
                    val catName = formatCategoryDisplayName(categoriesMap[tx.categoryId], categoriesMap, "Uncategorized")
                    val srcAcc = accountsMap[tx.sourceAccountId]?.name ?: "Unknown"
                    val tgtAcc = tx.targetAccountId?.let { accountsMap[it]?.name } ?: ""
                    val formattedAmt = String.format(Locale.US, "%.2f", tx.amountCents / 100.0)
                    val dateStr = Instant.ofEpochMilli(tx.timestamp).atZone(zoneId).format(dateTimeFormatter)
                    val escapedNote = tx.note.replace("\"", "\"\"")
                    writer.write("${tx.id},${tx.type.name},${tx.amountCents},$formattedAmt,\"$catName\",\"$srcAcc\",\"$tgtAcc\",${tx.timestamp},\"$dateStr\",\"$escapedNote\",\"${tx.tags}\"\n")
                }
            }
            Result.success(transactions.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportToJson(destinationFile: File): Result<Int> = withContext(dbDispatcher) {
        try {
            destinationFile.outputStream().use { exportToJson(it) }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportToJson(outputStream: OutputStream): Result<Int> = withContext(dbDispatcher) {
        try {
            val root = JSONObject()
            root.put("schemaVersion", DB_VERSION)
            root.put("exportedAt", System.currentTimeMillis())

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
                    put("sortOrder", acc.sortOrder)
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
                    if (cat.parentId != null) put("parentId", cat.parentId)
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

            // Export Debt Repayments
            val repaymentsArr = JSONArray()
            for (r in queryRepayments()) {
                val obj = JSONObject().apply {
                    put("id", r.id)
                    put("debtId", r.debtId)
                    put("amountCents", r.amountCents)
                    put("principalCents", r.principalCents)
                    put("interestCents", r.interestCents)
                    put("paymentDate", r.paymentDate)
                    if (r.sourceAccountId != null) put("sourceAccountId", r.sourceAccountId)
                    put("note", r.note)
                    put("createdAt", r.createdAt)
                }
                repaymentsArr.put(obj)
            }
            root.put("debtRepayments", repaymentsArr)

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
                    put("frequency", rule.frequency.name)
                    put("monthOfYear", rule.monthOfYear)
                    put("dayOfMonth", rule.dayOfMonth)
                    put("hourOfDay", rule.hourOfDay)
                    put("minute", rule.minute)
                    put("isEnabled", rule.isEnabled)
                    put("startDate", rule.startDate)
                    if (rule.endDate != null) put("endDate", rule.endDate)
                    if (rule.lastExecutedDate != null) put("lastExecutedDate", rule.lastExecutedDate)
                    put("tags", rule.tags)
                    put("note", rule.note)
                    put("createdAt", rule.createdAt)
                }
                recurringArr.put(obj)
            }
            root.put("recurringTransactions", recurringArr)

            outputStream.bufferedWriter().use { writer ->
                writer.write(root.toString(2))
            }
            Result.success(txList.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun importFromJson(jsonString: String): Result<Int> = withContext(dbDispatcher) {
        // Parse & validate outside the SQLite transaction so malformed JSON never mutates data
        val parsedAccounts = mutableListOf<AccountItem>()
        val parsedCategories = mutableListOf<CategoryItem>()
        val parsedDebts = mutableListOf<DebtItem>()
        val parsedRepayments = mutableListOf<DebtRepaymentRecord>()
        val parsedTransactions = mutableListOf<TransactionRecord>()
        val parsedRecurring = mutableListOf<RecurringTransaction>()

        try {
            val root = JSONObject(jsonString)
            val knownKeys = listOf(
                "accounts",
                "categories",
                "transactions",
                "debts",
                "debtRepayments",
                "recurringTransactions"
            )
            if (knownKeys.none { root.has(it) }) {
                return@withContext Result.failure(IllegalArgumentException("无效的备份 JSON 格式"))
            }

            root.optJSONArray("accounts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    parsedAccounts.add(
                        AccountItem(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            type = AccountType.valueOf(obj.getString("type")),
                            balanceCents = obj.optLong("balanceCents", 0L),
                            colorHex = obj.optString("colorHex", "#0284C7"),
                            iconName = obj.optString("iconName", "account_balance_wallet"),
                            isExcludedFromTotal = obj.optBoolean("isExcluded", false),
                            sortOrder = obj.optInt("sortOrder", i)
                        )
                    )
                }
            }

            root.optJSONArray("categories")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val parentId = if (obj.has("parentId") && !obj.isNull("parentId")) {
                        obj.getLong("parentId")
                    } else null
                    parsedCategories.add(
                        CategoryItem(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            type = TransactionType.valueOf(obj.getString("type")),
                            iconName = obj.optString("iconName", "more_horiz"),
                            colorHex = obj.optString("colorHex", "#64748B"),
                            sortOrder = obj.optInt("sortOrder", i),
                            isDefault = obj.optBoolean("isDefault", false),
                            parentId = parentId
                        )
                    )
                }
            }

            root.optJSONArray("debts")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val linkedAccId = if (obj.has("linkedAccountId") && !obj.isNull("linkedAccountId")) {
                        obj.getLong("linkedAccountId")
                    } else null
                    parsedDebts.add(
                        DebtItem(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            type = DebtType.valueOf(obj.getString("type")),
                            totalPrincipalCents = obj.getLong("totalPrincipalCents"),
                            remainingPrincipalCents = obj.getLong("remainingPrincipalCents"),
                            interestRatePercent = obj.optDouble("interestRatePercent", 0.0),
                            monthlyPaymentCents = obj.optLong("monthlyPaymentCents", 0L),
                            dueDayOfMonth = obj.optInt("dueDayOfMonth", 1).coerceIn(1, 31),
                            totalPeriods = obj.optInt("totalPeriods", 0),
                            remainingPeriods = obj.optInt("remainingPeriods", 0),
                            linkedAccountId = linkedAccId,
                            note = obj.optString("note", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            root.optJSONArray("debtRepayments")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val srcAccId = if (obj.has("sourceAccountId") && !obj.isNull("sourceAccountId")) {
                        obj.getLong("sourceAccountId")
                    } else null
                    parsedRepayments.add(
                        DebtRepaymentRecord(
                            id = obj.optLong("id", 0L),
                            debtId = obj.getLong("debtId"),
                            amountCents = obj.getLong("amountCents"),
                            principalCents = obj.getLong("principalCents"),
                            interestCents = obj.getLong("interestCents"),
                            paymentDate = obj.getLong("paymentDate"),
                            sourceAccountId = srcAccId,
                            note = obj.optString("note", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            root.optJSONArray("transactions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tgtAccId = if (obj.has("targetAccountId") && !obj.isNull("targetAccountId")) {
                        obj.getLong("targetAccountId")
                    } else null
                    parsedTransactions.add(
                        TransactionRecord(
                            id = obj.optLong("id", 0L),
                            type = TransactionType.valueOf(obj.getString("type")),
                            amountCents = obj.getLong("amountCents"),
                            categoryId = obj.getLong("categoryId"),
                            sourceAccountId = obj.getLong("sourceAccountId"),
                            targetAccountId = tgtAccId,
                            timestamp = obj.getLong("timestamp"),
                            note = obj.optString("note", ""),
                            tags = obj.optString("tags", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }

            root.optJSONArray("recurringTransactions")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val dayOfMonth = obj.optInt("dayOfMonth", 1).coerceIn(1, 31)
                    val startDate = if (obj.has("startDate") && !obj.isNull("startDate")) {
                        obj.getString("startDate")
                    } else {
                        val ym = obj.optString("startYearMonth", "")
                        if (ym.isNotBlank()) "$ym-01" else LocalDate.now().toString()
                    }
                    val endDate = if (obj.has("endDate") && !obj.isNull("endDate")) {
                        obj.getString("endDate").takeIf { it.isNotBlank() }
                    } else null
                    val lastExecutedDate = if (obj.has("lastExecutedDate") && !obj.isNull("lastExecutedDate")) {
                        obj.getString("lastExecutedDate").takeIf { it.isNotBlank() }
                    } else {
                        val ym = if (obj.has("lastExecutedYearMonth") && !obj.isNull("lastExecutedYearMonth")) {
                            obj.getString("lastExecutedYearMonth")
                        } else ""
                        if (ym.isNotBlank()) String.format(Locale.US, "%s-%02d", ym, dayOfMonth.coerceAtMost(28)) else null
                    }
                    val freq = try {
                        RecurringFrequency.valueOf(obj.optString("frequency", RecurringFrequency.MONTHLY.name))
                    } catch (_: Exception) {
                        RecurringFrequency.MONTHLY
                    }
                    parsedRecurring.add(
                        RecurringTransaction(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            type = TransactionType.valueOf(obj.getString("type")),
                            amountCents = obj.getLong("amountCents"),
                            categoryId = obj.getLong("categoryId"),
                            sourceAccountId = obj.getLong("sourceAccountId"),
                            targetAccountId = if (obj.has("targetAccountId") && !obj.isNull("targetAccountId")) {
                                obj.getLong("targetAccountId")
                            } else null,
                            frequency = freq,
                            monthOfYear = obj.optInt("monthOfYear", 1).coerceIn(1, 12),
                            dayOfMonth = dayOfMonth,
                            hourOfDay = obj.optInt("hourOfDay", 9).coerceIn(0, 23),
                            minute = obj.optInt("minute", 0).coerceIn(0, 59),
                            isEnabled = obj.optBoolean("isEnabled", true),
                            startDate = startDate,
                            endDate = endDate,
                            lastExecutedDate = lastExecutedDate,
                            tags = obj.optString("tags", "周期账"),
                            note = obj.optString("note", ""),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                        )
                    )
                }
            }
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        val db = writableDatabase
        var committed = false
        db.beginTransaction()
        val result = try {
            val isFullRestore = parsedAccounts.isNotEmpty()
            if (isFullRestore) {
                db.delete(TABLE_DEBT_REPAYMENTS, null, null)
                db.delete(TABLE_DEBTS, null, null)
                db.delete(TABLE_RECURRING, null, null)
                db.delete(TABLE_TRANSACTIONS, null, null)
                db.delete(TABLE_CATEGORIES, null, null)
                db.delete(TABLE_ACCOUNTS, null, null)

                for (acc in parsedAccounts) {
                    val cv = ContentValues().apply {
                        if (acc.id > 0L) put(COL_ACC_ID, acc.id)
                        put(COL_ACC_NAME, acc.name)
                        put(COL_ACC_TYPE, acc.type.name)
                        put(COL_ACC_BALANCE, acc.balanceCents)
                        put(COL_ACC_COLOR, acc.colorHex)
                        put(COL_ACC_ICON, acc.iconName)
                        put(COL_ACC_EXCLUDED, if (acc.isExcludedFromTotal) 1 else 0)
                        put(COL_ACC_SORT, acc.sortOrder)
                    }
                    db.insert(TABLE_ACCOUNTS, null, cv)
                }

                if (parsedCategories.isNotEmpty()) {
                    for (cat in parsedCategories) {
                        val cv = ContentValues().apply {
                            if (cat.id > 0L) put(COL_CAT_ID, cat.id)
                            put(COL_CAT_NAME, cat.name)
                            put(COL_CAT_TYPE, cat.type.name)
                            put(COL_CAT_ICON, cat.iconName)
                            put(COL_CAT_COLOR, cat.colorHex)
                            put(COL_CAT_SORT, cat.sortOrder)
                            put(COL_CAT_DEFAULT, if (cat.isDefault) 1 else 0)
                            if (cat.parentId != null) put(COL_CAT_PARENT_ID, cat.parentId) else putNull(COL_CAT_PARENT_ID)
                        }
                        db.insert(TABLE_CATEGORIES, null, cv)
                    }
                } else {
                    seedDefaultCategories(db)
                }

                for (debt in parsedDebts) {
                    val cv = ContentValues().apply {
                        if (debt.id > 0L) put(COL_DEBT_ID, debt.id)
                        put(COL_DEBT_NAME, debt.name)
                        put(COL_DEBT_TYPE, debt.type.name)
                        put(COL_DEBT_TOTAL_PRINCIPAL, debt.totalPrincipalCents)
                        put(COL_DEBT_REMAINING_PRINCIPAL, debt.remainingPrincipalCents)
                        put(COL_DEBT_INTEREST_RATE, debt.interestRatePercent)
                        put(COL_DEBT_MONTHLY_PAYMENT, debt.monthlyPaymentCents)
                        put(COL_DEBT_DUE_DAY, debt.dueDayOfMonth)
                        put(COL_DEBT_TOTAL_PERIODS, debt.totalPeriods)
                        put(COL_DEBT_REMAINING_PERIODS, debt.remainingPeriods)
                        if (debt.linkedAccountId != null) put(COL_DEBT_LINKED_ACC_ID, debt.linkedAccountId) else putNull(COL_DEBT_LINKED_ACC_ID)
                        put(COL_DEBT_NOTE, debt.note)
                        put(COL_DEBT_CREATED_AT, debt.createdAt)
                    }
                    db.insert(TABLE_DEBTS, null, cv)
                }

                for (repay in parsedRepayments) {
                    val cv = ContentValues().apply {
                        if (repay.id > 0L) put(COL_REPAY_ID, repay.id)
                        put(COL_REPAY_DEBT_ID, repay.debtId)
                        put(COL_REPAY_AMOUNT, repay.amountCents)
                        put(COL_REPAY_PRINCIPAL, repay.principalCents)
                        put(COL_REPAY_INTEREST, repay.interestCents)
                        put(COL_REPAY_DATE, repay.paymentDate)
                        if (repay.sourceAccountId != null) put(COL_REPAY_SRC_ACC_ID, repay.sourceAccountId) else putNull(COL_REPAY_SRC_ACC_ID)
                        put(COL_REPAY_NOTE, repay.note)
                        put(COL_REPAY_CREATED_AT, repay.createdAt)
                    }
                    db.insert(TABLE_DEBT_REPAYMENTS, null, cv)
                }

                for (tx in parsedTransactions) {
                    val cv = ContentValues().apply {
                        if (tx.id > 0L) put(COL_TX_ID, tx.id)
                        put(COL_TX_TYPE, tx.type.name)
                        put(COL_TX_AMOUNT, tx.amountCents)
                        put(COL_TX_CAT_ID, tx.categoryId)
                        put(COL_TX_SRC_ACC_ID, tx.sourceAccountId)
                        if (tx.targetAccountId != null) put(COL_TX_TGT_ACC_ID, tx.targetAccountId) else putNull(COL_TX_TGT_ACC_ID)
                        put(COL_TX_TIMESTAMP, tx.timestamp)
                        put(COL_TX_NOTE, tx.note)
                        put(COL_TX_TAGS, tx.tags)
                        put(COL_TX_CREATED_AT, tx.createdAt)
                    }
                    db.insert(TABLE_TRANSACTIONS, null, cv)
                }

                for (rule in parsedRecurring) {
                    val cv = recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = true).apply {
                        if (rule.id > 0L) put(COL_REC_ID, rule.id)
                    }
                    db.insert(TABLE_RECURRING, null, cv)
                }
            } else {
                // Legacy/partial backup append mode: apply balance deltas for imported transactions
                for (tx in parsedTransactions) {
                    insertTransactionInOpenTx(db, tx)
                }
                for (rule in parsedRecurring) {
                    db.insert(
                        TABLE_RECURRING,
                        null,
                        recurringToContentValues(rule, includeLastExecuted = true, includeCreatedAt = true)
                    )
                }
            }

            db.setTransactionSuccessful()
            committed = true
            Result.success(parsedTransactions.size)
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            db.endTransaction()
        }
        if (committed) {
            refreshAll()
        }
        result
    }

    companion object {
        const val DB_NAME = "lumina_ledger.db"
        const val DB_VERSION = 8

        // Accounts
        const val TABLE_ACCOUNTS = "accounts"
        const val COL_ACC_ID = "id"
        const val COL_ACC_NAME = "name"
        const val COL_ACC_TYPE = "type"
        const val COL_ACC_BALANCE = "balance_cents"
        const val COL_ACC_COLOR = "color_hex"
        const val COL_ACC_ICON = "icon_name"
        const val COL_ACC_EXCLUDED = "is_excluded"
        const val COL_ACC_SORT = "sort_order"

        // Categories
        const val TABLE_CATEGORIES = "categories"
        const val COL_CAT_ID = "id"
        const val COL_CAT_NAME = "name"
        const val COL_CAT_TYPE = "type"
        const val COL_CAT_ICON = "icon_name"
        const val COL_CAT_COLOR = "color_hex"
        const val COL_CAT_SORT = "sort_order"
        const val COL_CAT_DEFAULT = "is_default"
        const val COL_CAT_PARENT_ID = "parent_id"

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
        const val COL_REC_FREQUENCY = "frequency"
        const val COL_REC_MONTH = "month_of_year"
        const val COL_REC_DAY = "day_of_month"
        const val COL_REC_HOUR = "hour_of_day"
        const val COL_REC_MINUTE = "minute"
        const val COL_REC_ENABLED = "is_enabled"
        const val COL_REC_START_DATE = "start_date"
        const val COL_REC_END_DATE = "end_date"
        const val COL_REC_LAST_EXEC_DATE = "last_executed_date"
        const val COL_REC_START_YM = "start_year_month"
        const val COL_REC_LAST_EXEC_YM = "last_executed_year_month"
        const val COL_REC_TAGS = "tags"
        const val COL_REC_NOTE = "note"
        const val COL_REC_CREATED_AT = "created_at"
    }
}
