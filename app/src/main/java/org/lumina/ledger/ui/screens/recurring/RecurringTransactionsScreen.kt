package org.lumina.ledger.ui.screens.recurring

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.core.recurring.RecurringScheduleCalculator
import org.lumina.ledger.core.recurring.RecurringTransactionScheduler
import org.lumina.ledger.data.db.LedgerDatabase
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.RecurringFrequency
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.model.formatCategoryDisplayName
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NEXT_TRIGGER_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

private val SLASH_DATE_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringTransactionsScreen(
    repository: LedgerRepository,
    database: LedgerDatabase,
    currencySymbol: String,
    isMasked: Boolean,
    onBack: () -> Unit,
    initialDraft: RecurringTransaction? = null,
    openEditorInitially: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val rules by repository.recurringTransactions.collectAsState()
    val categories by repository.categories.collectAsState()
    val accounts by repository.accounts.collectAsState()

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    var showEditorScreen by remember(openEditorInitially, initialDraft) {
        mutableStateOf(openEditorInitially)
    }
    var editingRule by remember(initialDraft) {
        mutableStateOf<RecurringTransaction?>(initialDraft)
    }
    var ruleToDelete by remember { mutableStateOf<RecurringTransaction?>(null) }

    if (showEditorScreen) {
        RecurringRuleEditorScreen(
            categories = categories,
            accounts = accounts,
            currencySymbol = currencySymbol,
            editingRule = editingRule,
            onCancel = {
                showEditorScreen = false
                editingRule = null
            },
            onSave = { savedRule, isUpdate ->
                if (isUpdate) {
                    repository.updateRecurringTransaction(savedRule)
                    Toast.makeText(context, "已更新周期账", Toast.LENGTH_SHORT).show()
                } else {
                    repository.addRecurringTransaction(savedRule)
                    Toast.makeText(context, "已新增周期账", Toast.LENGTH_SHORT).show()
                }
                RecurringTransactionScheduler.triggerAsync(context, database)
                showEditorScreen = false
                editingRule = null
            }
        )
        return
    }

    BackHandler(onBack = onBack)

    val enabledRules = remember(rules) { rules.filter { it.isEnabled } }
    val monthlyFixedExpenseCents = remember(enabledRules) {
        enabledRules
            .filter { it.type == TransactionType.EXPENSE && it.frequency == RecurringFrequency.MONTHLY }
            .sumOf { it.amountCents }
    }
    val monthlyFixedIncomeCents = remember(enabledRules) {
        enabledRules
            .filter { it.type == TransactionType.INCOME && it.frequency == RecurringFrequency.MONTHLY }
            .sumOf { it.amountCents }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "周期账",
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingRule = null
                    showEditorScreen = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新增周期账"
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "周期记账概览",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "已启用 ${enabledRules.size} / ${rules.size} 项",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "每月固定支出",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AmountText(
                                    amountCents = monthlyFixedExpenseCents,
                                    currencySymbol = currencySymbol,
                                    isMasked = isMasked,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LuminaExpense
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "每月固定收入",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AmountText(
                                    amountCents = monthlyFixedIncomeCents,
                                    currencySymbol = currencySymbol,
                                    isMasked = isMasked,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LuminaIncome
                                )
                            }
                        }

                        Text(
                            text = "支持按每天、每月、每年自动入账，并可配置起止日期（含永不终止）。",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (rules.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 36.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.EventRepeat,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = "暂无周期账",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "适合房租水电、工资入账、会员订阅、年度保险等按日/月/年重复的账目。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    editingRule = null
                                    showEditorScreen = true
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("新增周期账")
                            }
                        }
                    }
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    RecurringRuleCard(
                        rule = rule,
                        category = categoriesMap[rule.categoryId],
                        sourceAccount = accountsMap[rule.sourceAccountId],
                        targetAccount = rule.targetAccountId?.let { accountsMap[it] },
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        onToggleEnabled = { enabled ->
                            repository.setRecurringTransactionEnabled(rule.id, enabled)
                            RecurringTransactionScheduler.triggerAsync(context, database)
                        },
                        onEdit = {
                            editingRule = rule
                            showEditorScreen = true
                        },
                        onRunNow = {
                            repository.executeRecurringNow(rule)
                            Toast.makeText(context, "已立即入账「${rule.name}」", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = {
                            ruleToDelete = rule
                        }
                    )
                }
            }
        }
    }

    if (ruleToDelete != null) {
        val target = ruleToDelete!!
        AlertDialog(
            onDismissRequest = { ruleToDelete = null },
            title = { Text("删除周期账") },
            text = {
                Text("确定删除「${target.name}」吗？删除后将不再自动记账，已生成的历史账单不受影响。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.deleteRecurringTransaction(target.id)
                        RecurringTransactionScheduler.triggerAsync(context, database)
                        ruleToDelete = null
                    }
                ) {
                    Text("删除", color = LuminaExpense)
                }
            },
            dismissButton = {
                TextButton(onClick = { ruleToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun RecurringRuleCard(
    rule: RecurringTransaction,
    category: CategoryItem?,
    sourceAccount: AccountItem?,
    targetAccount: AccountItem?,
    currencySymbol: String,
    isMasked: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit
) {
    val accentColor = when (rule.type) {
        TransactionType.TRANSFER -> LuminaTransfer
        else -> category?.let { parseColor(it.colorHex) }
            ?: if (rule.type == TransactionType.EXPENSE) LuminaExpense else LuminaIncome
    }

    val accountLabel = when (rule.type) {
        TransactionType.TRANSFER -> "${sourceAccount?.name ?: "未知账户"} → ${targetAccount?.name ?: "未知账户"}"
        else -> sourceAccount?.name ?: "未知账户"
    }

    val scheduleSummary = remember(rule) {
        when (rule.frequency) {
            RecurringFrequency.DAILY -> String.format(
                Locale.getDefault(),
                "每天 %02d:%02d",
                rule.hourOfDay,
                rule.minute
            )
            RecurringFrequency.MONTHLY -> String.format(
                Locale.getDefault(),
                "每月 %d 日 %02d:%02d",
                rule.dayOfMonth,
                rule.hourOfDay,
                rule.minute
            )
            RecurringFrequency.YEARLY -> String.format(
                Locale.getDefault(),
                "每年 %d月%d日 %02d:%02d",
                rule.monthOfYear,
                rule.dayOfMonth,
                rule.hourOfDay,
                rule.minute
            )
        }
    }

    val dateRangeSummary = remember(rule.startDate, rule.endDate) {
        val startDisplay = rule.startDate.replace('-', '/')
        val endDisplay = rule.endDate?.takeIf { it.isNotBlank() }?.replace('-', '/') ?: "永不终止"
        "$startDisplay - $endDisplay"
    }

    val statusText = remember(rule) {
        val now = LocalDateTime.now()
        when {
            RecurringScheduleCalculator.isEnded(rule, now) -> "已结束"
            !rule.isEnabled -> "已暂停自动入账"
            else -> {
                val nextDt = RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, now)
                if (nextDt != null) "下次: ${nextDt.format(NEXT_TRIGGER_FORMATTER)}" else "已结束"
            }
        }
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (rule.isEnabled) 1f else 0.65f)
            .clickable(onClick = onEdit),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (rule.type == TransactionType.TRANSFER) {
                            Icons.Default.SwapHoriz
                        } else {
                            getCategoryIcon(category?.iconName ?: "")
                        },
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "$scheduleSummary · $accountLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                    Text(
                        text = dateRangeSummary,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(horizontalAlignment = Alignment.End) {
                    AmountText(
                        amountCents = rule.amountCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        showSign = true,
                        type = rule.type,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Switch(
                        checked = rule.isEnabled,
                        onCheckedChange = onToggleEnabled
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rule.isEnabled && statusText.startsWith("下次")) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    fontWeight = FontWeight.Medium
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onRunNow,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("立即记一笔", fontSize = 12.sp)
                    }

                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "删除",
                            tint = LuminaExpense,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun RecurringRuleEditorScreen(
    categories: List<CategoryItem>,
    accounts: List<AccountItem>,
    currencySymbol: String,
    editingRule: RecurringTransaction?,
    onCancel: () -> Unit,
    onSave: (RecurringTransaction, Boolean) -> Unit
) {
    BackHandler(onBack = onCancel)

    val context = LocalContext.current
    val isEditing = editingRule != null && editingRule.id > 0L
    val today = remember { LocalDate.now() }

    var currentType by remember {
        mutableStateOf(editingRule?.type ?: TransactionType.EXPENSE)
    }
    var nameInput by remember {
        mutableStateOf(editingRule?.name ?: "")
    }
    var amountInput by remember {
        mutableStateOf(
            if (editingRule != null) {
                val amt = editingRule.amountCents / 100.0
                if (amt == amt.toLong().toDouble()) amt.toLong().toString()
                else String.format(Locale.US, "%.2f", amt)
            } else ""
        )
    }
    var tagsInput by remember {
        mutableStateOf(editingRule?.tags ?: "周期账")
    }
    var noteInput by remember {
        mutableStateOf(editingRule?.note ?: "")
    }

    val filteredCategories = remember(categories, currentType) {
        categories.filter { it.type == currentType }
    }
    val primaryCategories = remember(filteredCategories) {
        filteredCategories.filter { it.parentId == null }
    }
    val subcategoriesByParent = remember(filteredCategories) {
        filteredCategories.filter { it.parentId != null }.groupBy { it.parentId!! }
    }
    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    var selectedCategoryId by remember(currentType, filteredCategories) {
        val initialId = if (editingRule != null && editingRule.type == currentType) {
            editingRule.categoryId
        } else {
            filteredCategories.firstOrNull()?.id ?: 0L
        }
        mutableLongStateOf(initialId)
    }

    var selectedSourceAccountId by remember(accounts) {
        mutableLongStateOf(editingRule?.sourceAccountId ?: accounts.firstOrNull()?.id ?: 0L)
    }
    var selectedTargetAccountId by remember(accounts) {
        mutableLongStateOf(
            editingRule?.targetAccountId
                ?: accounts.getOrNull(1)?.id
                ?: accounts.firstOrNull()?.id
                ?: 0L
        )
    }

    var startDate by remember {
        mutableStateOf(
            editingRule?.startDate?.let { RecurringScheduleCalculator.safeParseDate(it) } ?: today
        )
    }
    var endDate by remember {
        mutableStateOf(
            editingRule?.endDate?.let { RecurringScheduleCalculator.safeParseDate(it) }
        )
    }
    var frequency by remember {
        mutableStateOf(editingRule?.frequency ?: RecurringFrequency.MONTHLY)
    }
    var selectedMonth by remember {
        mutableIntStateOf(editingRule?.monthOfYear ?: today.monthValue)
    }
    var selectedDay by remember {
        mutableIntStateOf(editingRule?.dayOfMonth ?: today.dayOfMonth)
    }
    var selectedHour by remember {
        mutableIntStateOf(editingRule?.hourOfDay ?: 9)
    }
    var selectedMinute by remember {
        mutableIntStateOf(editingRule?.minute ?: 0)
    }
    var hasCustomizedEntryDate by remember { mutableStateOf(isEditing || editingRule != null) }

    var showCategoryPicker by remember { mutableStateOf(false) }
    var showSourceAccountPicker by remember { mutableStateOf(false) }
    var showTargetAccountPicker by remember { mutableStateOf(false) }
    var showTagDialog by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showFrequencyPicker by remember { mutableStateOf(false) }
    var showEntryDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showEndDateOptions by remember { mutableStateOf(false) }
    var showEndDatePicker by remember { mutableStateOf(false) }

    val selectedCategory = filteredCategories.find { it.id == selectedCategoryId }
    val selectedSourceAccount = accounts.find { it.id == selectedSourceAccountId }
    val selectedTargetAccount = accounts.find { it.id == selectedTargetAccountId }

    val endBeforeStart = endDate != null && endDate!!.isBefore(startDate)

    val previewNextDateTime = remember(
        startDate,
        endDate,
        frequency,
        selectedMonth,
        selectedDay,
        selectedHour,
        selectedMinute,
        editingRule
    ) {
        val previewRule = RecurringTransaction(
            id = editingRule?.id ?: 0L,
            name = "",
            type = currentType,
            amountCents = 0L,
            categoryId = selectedCategoryId,
            sourceAccountId = selectedSourceAccountId,
            frequency = frequency,
            monthOfYear = selectedMonth,
            dayOfMonth = selectedDay,
            hourOfDay = selectedHour,
            minute = selectedMinute,
            isEnabled = true,
            startDate = startDate.toString(),
            endDate = endDate?.toString(),
            lastExecutedDate = editingRule?.lastExecutedDate
        )
        RecurringScheduleCalculator.calculateNextTriggerDateTime(previewRule, LocalDateTime.now())
    }

    fun handleSave() {
        val amountCents = parseAmountCents(amountInput)
        if (amountCents <= 0L) {
            Toast.makeText(context, "请输入有效的金额", Toast.LENGTH_SHORT).show()
            return
        }
        if (selectedSourceAccountId == 0L) {
            Toast.makeText(context, "请选择账户", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentType == TransactionType.TRANSFER && selectedSourceAccountId == selectedTargetAccountId) {
            Toast.makeText(context, "转出与转入账户不能相同", Toast.LENGTH_SHORT).show()
            return
        }
        if (endBeforeStart) {
            Toast.makeText(context, "结束日期不能早于开始日期", Toast.LENGTH_SHORT).show()
            return
        }

        val fallbackName = if (currentType == TransactionType.TRANSFER) {
            "周期转账"
        } else {
            selectedCategory?.name ?: "周期账"
        }
        val finalName = nameInput.trim().ifBlank { fallbackName }
        val categoryIdToSave = if (currentType == TransactionType.TRANSFER) 0L else selectedCategoryId
        val targetAccountToSave = if (currentType == TransactionType.TRANSFER) selectedTargetAccountId else null

        val ruleToSave = if (editingRule != null && editingRule.id > 0L) {
            editingRule.copy(
                name = finalName,
                type = currentType,
                amountCents = amountCents,
                categoryId = categoryIdToSave,
                sourceAccountId = selectedSourceAccountId,
                targetAccountId = targetAccountToSave,
                frequency = frequency,
                monthOfYear = selectedMonth,
                dayOfMonth = selectedDay,
                hourOfDay = selectedHour,
                minute = selectedMinute,
                startDate = startDate.toString(),
                endDate = endDate?.toString(),
                tags = tagsInput.trim(),
                note = noteInput.trim()
            )
        } else {
            RecurringTransaction(
                name = finalName,
                type = currentType,
                amountCents = amountCents,
                categoryId = categoryIdToSave,
                sourceAccountId = selectedSourceAccountId,
                targetAccountId = targetAccountToSave,
                frequency = frequency,
                monthOfYear = selectedMonth,
                dayOfMonth = selectedDay,
                hourOfDay = selectedHour,
                minute = selectedMinute,
                isEnabled = true,
                startDate = startDate.toString(),
                endDate = endDate?.toString(),
                lastExecutedDate = null,
                tags = tagsInput.trim().ifBlank { "周期账" },
                note = noteInput.trim()
            )
        }

        onSave(ruleToSave, isEditing)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Action Bar (Cancel | Title | Save) matching feat.jpg
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onCancel) {
                Text(
                    text = "取消",
                    fontSize = 15.sp,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Text(
                text = if (isEditing) "编辑周期账" else "新增周期账",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            TextButton(onClick = { handleSave() }) {
                Text(
                    text = "保存",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Type & Category
            EditorGroupCard {
                val types = listOf(
                    TransactionType.EXPENSE to "支出",
                    TransactionType.INCOME to "收入",
                    TransactionType.TRANSFER to "转账"
                )
                Box(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        types.forEachIndexed { index, (type, label) ->
                            val selected = currentType == type
                            SegmentedButton(
                                shape = SegmentedButtonDefaults.itemShape(index = index, count = types.size),
                                onClick = { currentType = type },
                                selected = selected,
                                label = {
                                    Text(
                                        text = label,
                                        fontSize = 13.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            )
                        }
                    }
                }

                if (currentType != TransactionType.TRANSFER) {
                    EditorDivider()
                    EditorValueRow(
                        label = "类别",
                        value = formatCategoryDisplayName(selectedCategory, categoriesMap, "选择类别"),
                        onClick = { showCategoryPicker = true }
                    )
                }
            }

            // Card 2: Amount, Name, Account, Tags
            EditorGroupCard {
                EditorInputRow(
                    label = "金额 ($currencySymbol)",
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    placeholder = "0.00",
                    keyboardType = KeyboardType.Decimal
                )
                EditorDivider()
                EditorInputRow(
                    label = "名称",
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    placeholder = selectedCategory?.name ?: "默认使用类别名",
                    keyboardType = KeyboardType.Text
                )
                EditorDivider()
                if (currentType == TransactionType.TRANSFER) {
                    EditorValueRow(
                        label = "转出账户",
                        value = selectedSourceAccount?.name ?: "选择账户",
                        onClick = { showSourceAccountPicker = true }
                    )
                    EditorDivider()
                    EditorValueRow(
                        label = "转入账户",
                        value = selectedTargetAccount?.name ?: "选择账户",
                        onClick = { showTargetAccountPicker = true }
                    )
                } else {
                    EditorValueRow(
                        label = "账户",
                        value = selectedSourceAccount?.name ?: "选择账户",
                        onClick = { showSourceAccountPicker = true }
                    )
                }
                EditorDivider()
                EditorValueRow(
                    label = "标签",
                    value = tagsInput.ifBlank { "无标签" },
                    isPlaceholder = tagsInput.isBlank(),
                    onClick = { showTagDialog = true }
                )
            }

            // Card 3: Schedule Settings (Start Date, Repeat Frequency, Entry Date, Entry Time, End Date)
            EditorGroupCard {
                EditorValueRow(
                    label = "开始日期",
                    value = startDate.format(SLASH_DATE_FORMATTER),
                    onClick = { showStartDatePicker = true }
                )
                EditorDivider()
                EditorValueRow(
                    label = "重复周期",
                    value = when (frequency) {
                        RecurringFrequency.DAILY -> "每天"
                        RecurringFrequency.MONTHLY -> "每月"
                        RecurringFrequency.YEARLY -> "每年"
                    },
                    onClick = { showFrequencyPicker = true }
                )
                EditorDivider()
                when (frequency) {
                    RecurringFrequency.DAILY -> {
                        EditorValueRow(
                            label = "入账日期",
                            value = "每日",
                            showChevron = false,
                            onClick = null
                        )
                    }
                    RecurringFrequency.MONTHLY -> {
                        EditorValueRow(
                            label = "入账日期",
                            value = "每月${selectedDay}日",
                            onClick = { showEntryDatePicker = true }
                        )
                    }
                    RecurringFrequency.YEARLY -> {
                        EditorValueRow(
                            label = "入账日期",
                            value = "${selectedMonth}月${selectedDay}日",
                            onClick = { showEntryDatePicker = true }
                        )
                    }
                }
                EditorDivider()
                EditorValueRow(
                    label = "入账时间",
                    value = String.format(Locale.getDefault(), "%02d:%02d", selectedHour, selectedMinute),
                    onClick = { showTimePicker = true }
                )
                EditorDivider()
                EditorValueRow(
                    label = "结束日期",
                    value = endDate?.format(SLASH_DATE_FORMATTER) ?: "永不终止",
                    onClick = { showEndDateOptions = true }
                )
            }

            // Card 4: Note
            EditorGroupCard {
                EditorInputRow(
                    label = "备注",
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    placeholder = "请输入备注",
                    keyboardType = KeyboardType.Text
                )
            }

            // Live Next Trigger Preview / Validation Info
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                val previewText = when {
                    endBeforeStart -> "提示：结束日期不能早于开始日期"
                    previewNextDateTime != null -> "下次自动入账: ${previewNextDateTime.format(NEXT_TRIGGER_FORMATTER)}"
                    else -> "当前起止时间范围内无待入账日期"
                }
                Text(
                    text = previewText,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (endBeforeStart) LuminaExpense else MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            if (frequency != RecurringFrequency.DAILY && selectedDay >= 29) {
                Text(
                    text = "提示：若当月不足 $selectedDay 天（如 2 月或小月），将自动顺延至当月最后一天入账。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Category Picker Dialog (Two-level: Primary + Subcategories)
    if (showCategoryPicker) {
        AlertDialog(
            onDismissRequest = { showCategoryPicker = false },
            title = { Text("选择类别") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    primaryCategories.forEach { primary ->
                        val subs = subcategoriesByParent[primary.id].orEmpty()
                        val primarySelected = primary.id == selectedCategoryId
                        val primaryColor = parseColor(primary.colorHex)

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = primarySelected,
                                onClick = {
                                    selectedCategoryId = primary.id
                                    showCategoryPicker = false
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = getCategoryIcon(primary.iconName),
                                        contentDescription = null,
                                        tint = if (primarySelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = {
                                    Text(
                                        text = primary.name,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            )

                            if (subs.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    subs.forEach { sub ->
                                        val subSelected = sub.id == selectedCategoryId
                                        val subColor = parseColor(sub.colorHex)
                                        FilterChip(
                                            selected = subSelected,
                                            onClick = {
                                                selectedCategoryId = sub.id
                                                showCategoryPicker = false
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = getCategoryIcon(sub.iconName),
                                                    contentDescription = null,
                                                    tint = if (subSelected) subColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            label = { Text(sub.name, fontSize = 12.sp) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCategoryPicker = false }) {
                    Text("关闭")
                }
            }
        )
    }

    // Source / Target Account Picker Dialogs
    if (showSourceAccountPicker) {
        AccountPickerDialog(
            title = if (currentType == TransactionType.TRANSFER) "选择转出账户" else "选择账户",
            accounts = accounts,
            selectedId = selectedSourceAccountId,
            onSelect = {
                selectedSourceAccountId = it
                showSourceAccountPicker = false
            },
            onDismiss = { showSourceAccountPicker = false }
        )
    }

    if (showTargetAccountPicker) {
        AccountPickerDialog(
            title = "选择转入账户",
            accounts = accounts,
            selectedId = selectedTargetAccountId,
            onSelect = {
                selectedTargetAccountId = it
                showTargetAccountPicker = false
            },
            onDismiss = { showTargetAccountPicker = false }
        )
    }

    // Tag Edit Dialog
    if (showTagDialog) {
        var tempTag by remember { mutableStateOf(tagsInput) }
        AlertDialog(
            onDismissRequest = { showTagDialog = false },
            title = { Text("设置标签") },
            text = {
                OutlinedTextField(
                    value = tempTag,
                    onValueChange = { tempTag = it },
                    label = { Text("标签 (可用逗号分隔)") },
                    placeholder = { Text("例如: 周期账,房租") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        tagsInput = tempTag.trim()
                        showTagDialog = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTagDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // Start Date Picker
    if (showStartDatePicker) {
        val initialMillis = startDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showStartDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            startDate = picked
                            if (!hasCustomizedEntryDate) {
                                selectedMonth = picked.monthValue
                                selectedDay = picked.dayOfMonth
                            }
                        }
                        showStartDatePicker = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showStartDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Frequency Picker
    if (showFrequencyPicker) {
        val options = listOf(
            RecurringFrequency.DAILY to "每天",
            RecurringFrequency.MONTHLY to "每月",
            RecurringFrequency.YEARLY to "每年"
        )
        AlertDialog(
            onDismissRequest = { showFrequencyPicker = false },
            title = { Text("选择重复周期") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    options.forEach { (freq, label) ->
                        val selected = freq == frequency
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    frequency = freq
                                    showFrequencyPicker = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            if (selected) {
                                Text(
                                    text = "当前",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFrequencyPicker = false }) {
                    Text("关闭")
                }
            }
        )
    }

    // Entry Date Picker (Monthly Day or Yearly Month+Day)
    if (showEntryDatePicker) {
        if (frequency == RecurringFrequency.MONTHLY) {
            DayOfMonthPickerDialog(
                selectedDay = selectedDay,
                onSelectDay = { day ->
                    selectedDay = day
                    hasCustomizedEntryDate = true
                    showEntryDatePicker = false
                },
                onDismiss = { showEntryDatePicker = false }
            )
        } else if (frequency == RecurringFrequency.YEARLY) {
            MonthDayPickerDialog(
                initialMonth = selectedMonth,
                initialDay = selectedDay,
                onConfirm = { m, d ->
                    selectedMonth = m
                    selectedDay = d
                    hasCustomizedEntryDate = true
                    showEntryDatePicker = false
                },
                onDismiss = { showEntryDatePicker = false }
            )
        }
    }

    // Time Picker
    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedHour,
            initialMinute = selectedMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            title = { Text("选择入账时间") },
            text = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    TimePicker(state = timePickerState)
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        selectedHour = timePickerState.hour
                        selectedMinute = timePickerState.minute
                        showTimePicker = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePicker = false }) {
                    Text("取消")
                }
            }
        )
    }

    // End Date Options Dialog: 永不终止 vs 设置终止日期(年月日)
    if (showEndDateOptions) {
        AlertDialog(
            onDismissRequest = { showEndDateOptions = false },
            title = { Text("设置结束日期") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                endDate = null
                                showEndDateOptions = false
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "永不终止",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (endDate == null) FontWeight.Bold else FontWeight.Normal,
                                color = if (endDate == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "按周期持续自动记账，直至手动暂停或删除",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showEndDateOptions = false
                                showEndDatePicker = true
                            }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "设置终止日期 (年/月/日)",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (endDate != null) FontWeight.Bold else FontWeight.Normal,
                                color = if (endDate != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = endDate?.let { "当前: ${it.format(SLASH_DATE_FORMATTER)}" } ?: "指定具体的最后入账日期",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEndDateOptions = false }) {
                    Text("取消")
                }
            }
        )
    }

    // End Date Calendar Picker
    if (showEndDatePicker) {
        val seedDate = endDate ?: startDate.plusYears(1)
        val initialMillis = seedDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showEndDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            endDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showEndDatePicker = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEndDatePicker = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun EditorGroupCard(
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            content()
        }
    }
}

@Composable
private fun EditorDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
    )
}

@Composable
private fun EditorValueRow(
    label: String,
    value: String,
    isPlaceholder: Boolean = false,
    showChevron: Boolean = true,
    onClick: (() -> Unit)?
) {
    val rowModifier = if (onClick != null) {
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    } else {
        Modifier.fillMaxWidth()
    }
    Row(
        modifier = rowModifier.padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isPlaceholder) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (showChevron) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun EditorInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    keyboardType: KeyboardType
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.width(16.dp))
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.CenterEnd
        ) {
            if (value.isEmpty()) {
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    textAlign = TextAlign.End
                )
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AccountPickerDialog(
    title: String,
    accounts: List<AccountItem>,
    selectedId: Long,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                accounts.forEach { acc ->
                    val selected = acc.id == selectedId
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(acc.id) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = acc.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (selected) {
                            Text(
                                text = "已选",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}

@Composable
private fun DayOfMonthPickerDialog(
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择入账日期 (1–31日)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "29–31 日在小月会自动顺延至当月最后一天",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DayGrid(selectedDay = selectedDay, onSelectDay = onSelectDay)
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}

@Composable
private fun MonthDayPickerDialog(
    initialMonth: Int,
    initialDay: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    var month by remember { mutableIntStateOf(initialMonth.coerceIn(1, 12)) }
    var day by remember { mutableIntStateOf(initialDay.coerceIn(1, 31)) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择每年入账日期 (${month}月${day}日)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "月份",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                for (rowIdx in 0 until 3) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        for (colIdx in 0 until 4) {
                            val m = rowIdx * 4 + colIdx + 1
                            val isSelected = m == month
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    )
                                    .clickable { month = m }
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${m}月",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "日期",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                DayGrid(selectedDay = day, onSelectDay = { day = it })
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(month, day) }) {
                Text("确定")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun DayGrid(
    selectedDay: Int,
    onSelectDay: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (rowIdx in 0 until 5) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (colIdx in 0 until 7) {
                    val day = rowIdx * 7 + colIdx + 1
                    if (day <= 31) {
                        val isSelected = day == selectedDay
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                )
                                .border(
                                    width = if (isSelected) 0.dp else 1.dp,
                                    color = if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectDay(day) }
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = day.toString(),
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
