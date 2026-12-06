package org.lumina.ledger.ui.screens.recurring

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.lumina.ledger.core.recurring.RecurringScheduleCalculator
import org.lumina.ledger.core.recurring.RecurringTransactionScheduler
import org.lumina.ledger.data.db.LedgerDatabase
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val NEXT_TRIGGER_FORMATTER: DateTimeFormatter =
    DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecurringTransactionsScreen(
    repository: LedgerRepository,
    database: LedgerDatabase,
    currencySymbol: String,
    isMasked: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val rules by repository.recurringTransactions.collectAsState()
    val categories by repository.categories.collectAsState()
    val accounts by repository.accounts.collectAsState()

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    var showEditorSheet by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<RecurringTransaction?>(null) }
    var ruleToDelete by remember { mutableStateOf<RecurringTransaction?>(null) }

    val enabledRules = remember(rules) { rules.filter { it.isEnabled } }
    val monthlyFixedExpenseCents = remember(enabledRules) {
        enabledRules.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
    }
    val monthlyFixedIncomeCents = remember(enabledRules) {
        enabledRules.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "每月固定账单",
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
                    showEditorSheet = true
                },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = CircleShape
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "新增固定账单"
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
            // Overview Card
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
                                text = "每月自动录入概览",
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
                            text = "到达每月设定日期与时间后将自动生成账单并更新账户余额；若设备关机错过，打开应用时会自动补齐。",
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
                                text = "暂无每月固定账单",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "适合房租水电、工资入账、会员订阅、固定定投等每月重复账目。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    editingRule = null
                                    showEditorSheet = true
                                },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("添加第一条固定账单")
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
                            showEditorSheet = true
                        },
                        onRunNow = {
                            repository.executeRecurringNow(rule)
                            Toast.makeText(context, "已立即录入「${rule.name}」", Toast.LENGTH_SHORT).show()
                        },
                        onDelete = {
                            ruleToDelete = rule
                        }
                    )
                }
            }
        }
    }

    if (showEditorSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        RecurringTransactionEditorSheet(
            sheetState = sheetState,
            categories = categories,
            accounts = accounts,
            currencySymbol = currencySymbol,
            editingRule = editingRule,
            onDismiss = {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showEditorSheet = false
                    editingRule = null
                }
            },
            onSave = { savedRule, isUpdate ->
                if (isUpdate) {
                    repository.updateRecurringTransaction(savedRule)
                    Toast.makeText(context, "已更新固定账单", Toast.LENGTH_SHORT).show()
                } else {
                    repository.addRecurringTransaction(savedRule)
                    Toast.makeText(context, "已创建固定账单", Toast.LENGTH_SHORT).show()
                }
                RecurringTransactionScheduler.triggerAsync(context, database)
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showEditorSheet = false
                    editingRule = null
                }
            }
        )
    }

    if (ruleToDelete != null) {
        val target = ruleToDelete!!
        AlertDialog(
            onDismissRequest = { ruleToDelete = null },
            title = { Text("删除固定账单") },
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

    val nextTriggerText = remember(rule) {
        if (!rule.isEnabled) {
            "已暂停自动录入"
        } else {
            val nextDt = RecurringScheduleCalculator.calculateNextTriggerDateTime(rule, LocalDateTime.now())
            if (nextDt != null) {
                "下次: ${nextDt.format(NEXT_TRIGGER_FORMATTER)}"
            } else {
                "已暂停"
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
            verticalArrangement = Arrangement.spacedBy(10.dp)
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
                        text = String.format(
                            Locale.getDefault(),
                            "每月 %d 日 %02d:%02d · %s",
                            rule.dayOfMonth,
                            rule.hourOfDay,
                            rule.minute,
                            accountLabel
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                    text = nextTriggerText,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (rule.isEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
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
private fun RecurringTransactionEditorSheet(
    sheetState: androidx.compose.material3.SheetState,
    categories: List<CategoryItem>,
    accounts: List<AccountItem>,
    currencySymbol: String,
    editingRule: RecurringTransaction?,
    onDismiss: () -> Unit,
    onSave: (RecurringTransaction, Boolean) -> Unit
) {
    val context = LocalContext.current
    val isEditing = editingRule != null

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
    var noteInput by remember { mutableStateOf(editingRule?.note ?: "") }

    val filteredCategories = remember(categories, currentType) {
        categories.filter { it.type == currentType }
    }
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

    var selectedDay by remember {
        mutableIntStateOf(editingRule?.dayOfMonth ?: LocalDateTime.now().dayOfMonth.coerceIn(1, 31))
    }
    var selectedHour by remember { mutableIntStateOf(editingRule?.hourOfDay ?: 9) }
    var selectedMinute by remember { mutableIntStateOf(editingRule?.minute ?: 0) }
    var includeCurrentMonthIfPassed by remember { mutableStateOf(false) }

    var showDayPickerDialog by remember { mutableStateOf(false) }
    var showTimePickerDialog by remember { mutableStateOf(false) }

    val now = remember { LocalDateTime.now() }
    val isPassedThisMonth = remember(selectedDay, selectedHour, selectedMinute) {
        RecurringScheduleCalculator.isCurrentMonthAlreadyPassed(
            dayOfMonth = selectedDay,
            hourOfDay = selectedHour,
            minute = selectedMinute,
            now = now
        )
    }

    val previewNextDateTime = remember(
        selectedDay,
        selectedHour,
        selectedMinute,
        includeCurrentMonthIfPassed,
        isEditing,
        editingRule
    ) {
        val previewRule = if (editingRule != null) {
            editingRule.copy(
                dayOfMonth = selectedDay,
                hourOfDay = selectedHour,
                minute = selectedMinute,
                isEnabled = true
            )
        } else {
            val startYm = RecurringScheduleCalculator.calculateInitialStartYearMonth(
                dayOfMonth = selectedDay,
                hourOfDay = selectedHour,
                minute = selectedMinute,
                now = now,
                includeCurrentMonthIfPassed = includeCurrentMonthIfPassed
            )
            RecurringTransaction(
                name = "",
                type = currentType,
                amountCents = 0L,
                categoryId = selectedCategoryId,
                sourceAccountId = selectedSourceAccountId,
                dayOfMonth = selectedDay,
                hourOfDay = selectedHour,
                minute = selectedMinute,
                isEnabled = true,
                startYearMonth = startYm.toString()
            )
        }
        RecurringScheduleCalculator.calculateNextTriggerDateTime(previewRule, now)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = { BottomSheetDefaults.DragHandle() }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isEditing) "编辑固定账单" else "新增每月固定账单",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "关闭",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Transaction Type Switcher
            val types = listOf(
                TransactionType.EXPENSE to "支出",
                TransactionType.INCOME to "收入",
                TransactionType.TRANSFER to "转账"
            )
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

            // Rule Name
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("固定账单名称") },
                placeholder = { Text("例如: 房租、工资、宽带费") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Amount
            OutlinedTextField(
                value = amountInput,
                onValueChange = { amountInput = it },
                label = { Text("金额 ($currencySymbol)") },
                placeholder = { Text("例如 2500.00") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Category Selection (for Expense / Income)
            if (currentType != TransactionType.TRANSFER) {
                Text(
                    text = "选择分类",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filteredCategories.forEach { cat ->
                        val selected = cat.id == selectedCategoryId
                        val catColor = parseColor(cat.colorHex)
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategoryId = cat.id },
                            leadingIcon = {
                                Icon(
                                    imageVector = getCategoryIcon(cat.iconName),
                                    contentDescription = null,
                                    tint = if (selected) catColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(cat.name, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Account Selection
            Text(
                text = if (currentType == TransactionType.TRANSFER) "转出账户" else "关联账户",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                accounts.forEach { acc ->
                    FilterChip(
                        selected = acc.id == selectedSourceAccountId,
                        onClick = { selectedSourceAccountId = acc.id },
                        label = { Text(acc.name, fontSize = 12.sp) }
                    )
                }
            }

            if (currentType == TransactionType.TRANSFER) {
                Text(
                    text = "转入账户",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = acc.id == selectedTargetAccountId,
                            onClick = { selectedTargetAccountId = acc.id },
                            label = { Text(acc.name, fontSize = 12.sp) }
                        )
                    }
                }
            }

            // Schedule Picker: Day of Month + Time of Day
            Text(
                text = "每月固定录入时间",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { showDayPickerDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CalendarToday,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("每月 $selectedDay 日")
                }

                OutlinedButton(
                    onClick = { showTimePickerDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AccessTime,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(String.format(Locale.getDefault(), "%02d:%02d", selectedHour, selectedMinute))
                }
            }

            if (selectedDay >= 29) {
                Text(
                    text = "提示：若当月不足 $selectedDay 天（如 2 月或小月），将自动顺延至当月最后一天录入。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (previewNextDateTime != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = if (!isEditing && isPassedThisMonth && includeCurrentMonthIfPassed) {
                            "保存后将立即补录本月账单，下次自动录入: ${previewNextDateTime.format(NEXT_TRIGGER_FORMATTER)}"
                        } else {
                            "下次自动录入: ${previewNextDateTime.format(NEXT_TRIGGER_FORMATTER)}"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (!isEditing && isPassedThisMonth) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "本月已过，立即补录本月账单",
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "关闭则从下月起开始自动录入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = includeCurrentMonthIfPassed,
                        onCheckedChange = { includeCurrentMonthIfPassed = it }
                    )
                }
            }

            // Optional Note
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("备注 (可选)") },
                placeholder = { Text("留空则默认使用固定账单名称") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    val amountCents = parseAmountCents(amountInput)
                    if (amountCents <= 0L) {
                        Toast.makeText(context, "请输入有效的金额", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (selectedSourceAccountId == 0L) {
                        Toast.makeText(context, "请选择关联账户", Toast.LENGTH_SHORT).show()
                        return@Button
                    }
                    if (currentType == TransactionType.TRANSFER && selectedSourceAccountId == selectedTargetAccountId) {
                        Toast.makeText(context, "转出与转入账户不能相同", Toast.LENGTH_SHORT).show()
                        return@Button
                    }

                    val fallbackName = if (currentType == TransactionType.TRANSFER) {
                        "每月固定转账"
                    } else {
                        filteredCategories.find { it.id == selectedCategoryId }?.name ?: "固定账单"
                    }
                    val finalName = nameInput.trim().ifBlank { fallbackName }
                    val categoryIdToSave = if (currentType == TransactionType.TRANSFER) 0L else selectedCategoryId
                    val targetAccountToSave = if (currentType == TransactionType.TRANSFER) selectedTargetAccountId else null

                    val currentNow = LocalDateTime.now()
                    val ruleToSave = if (editingRule != null) {
                        editingRule.copy(
                            name = finalName,
                            type = currentType,
                            amountCents = amountCents,
                            categoryId = categoryIdToSave,
                            sourceAccountId = selectedSourceAccountId,
                            targetAccountId = targetAccountToSave,
                            dayOfMonth = selectedDay,
                            hourOfDay = selectedHour,
                            minute = selectedMinute,
                            note = noteInput.trim()
                        )
                    } else {
                        val startYm = RecurringScheduleCalculator.calculateInitialStartYearMonth(
                            dayOfMonth = selectedDay,
                            hourOfDay = selectedHour,
                            minute = selectedMinute,
                            now = currentNow,
                            includeCurrentMonthIfPassed = includeCurrentMonthIfPassed
                        )
                        RecurringTransaction(
                            name = finalName,
                            type = currentType,
                            amountCents = amountCents,
                            categoryId = categoryIdToSave,
                            sourceAccountId = selectedSourceAccountId,
                            targetAccountId = targetAccountToSave,
                            dayOfMonth = selectedDay,
                            hourOfDay = selectedHour,
                            minute = selectedMinute,
                            isEnabled = true,
                            startYearMonth = startYm.toString(),
                            lastExecutedYearMonth = null,
                            note = noteInput.trim()
                        )
                    }

                    onSave(ruleToSave, isEditing)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (isEditing) "保存修改" else "保存固定账单",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }

    if (showDayPickerDialog) {
        DayOfMonthPickerDialog(
            selectedDay = selectedDay,
            onSelectDay = { day ->
                selectedDay = day
                showDayPickerDialog = false
            },
            onDismiss = { showDayPickerDialog = false }
        )
    }

    if (showTimePickerDialog) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedHour,
            initialMinute = selectedMinute,
            is24Hour = true
        )
        AlertDialog(
            onDismissRequest = { showTimePickerDialog = false },
            title = { Text("选择固定录入时间") },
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
                        showTimePickerDialog = false
                    }
                ) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimePickerDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun DayOfMonthPickerDialog(
    selectedDay: Int,
    onSelectDay: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("选择每月日期 (1–31日)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "29–31 日在小月会自动顺延至当月最后一天",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                                        .height(38.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            if (isSelected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        )
                                        .border(
                                            width = if (isSelected) 0.dp else 1.dp,
                                            color = if (isSelected) Color.Transparent else MaterialTheme.colorScheme.outlineVariant,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onSelectDay(day) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = day.toString(),
                                        fontSize = 13.sp,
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
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}
