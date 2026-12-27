package org.lumina.ledger.ui.screens.ledger

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import org.lumina.ledger.data.preferences.AppPreferences
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.DailyGroup
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.model.formatCategoryDisplayName
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.LuminaCompactTextField
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LedgerScreen(
    repository: LedgerRepository,
    preferences: AppPreferences,
    currencySymbol: String,
    isMasked: Boolean,
    onToggleMask: () -> Unit,
    onEditTransaction: (TransactionRecord) -> Unit,
    onQuickAdd: () -> Unit,
    onOpenRecurringTransactions: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val dailyGroups by repository.dailyGroups.collectAsStateWithLifecycle()
    val allTransactions by repository.transactions.collectAsStateWithLifecycle()
    val categories by repository.categories.collectAsStateWithLifecycle()
    val accounts by repository.accounts.collectAsStateWithLifecycle()
    val monthlyBudgetCents by preferences.monthlyBudgetCentsFlow.collectAsStateWithLifecycle()
    val onSetMonthlyBudget: (Long) -> Unit = { preferences.setMonthlyBudgetCents(it) }
    val onDeleteTransaction: (Long) -> Unit = { repository.deleteTransaction(it) }

    var selectedViewMode by rememberSaveable { mutableIntStateOf(0) } // 0: 流水明细, 1: 收支日历
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterType by remember { mutableStateOf<TransactionType?>(null) }

    val zoneId = remember { ZoneId.systemDefault() }
    var currentYearMonth by rememberSaveable {
        mutableStateOf(YearMonth.now(zoneId).toString())
    }
    var monthSlideDirection by remember { mutableIntStateOf(1) }

    var selectedTxForDetail by remember { mutableStateOf<TransactionRecord?>(null) }
    var txToDelete by remember { mutableStateOf<TransactionRecord?>(null) }
    var showBudgetDialog by remember { mutableStateOf(false) }

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    val detailSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    val maxTimelineDragPx = with(LocalDensity.current) { 88.dp.toPx() }

    fun shiftMonth(delta: Int) {
        monthSlideDirection = if (delta >= 0) 1 else -1
        val currentYm = try {
            YearMonth.parse(currentYearMonth)
        } catch (_: Exception) {
            YearMonth.now(zoneId)
        }
        currentYearMonth = currentYm.plusMonths(delta.toLong()).toString()
    }

    // Filter transactions by selected month
    val monthTransactions = remember(allTransactions, currentYearMonth, zoneId) {
        val targetYm = try {
            YearMonth.parse(currentYearMonth)
        } catch (_: Exception) {
            YearMonth.now(zoneId)
        }
        allTransactions.filter {
            YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zoneId)) == targetYm
        }
    }

    // Month totals
    val monthExpenseCents = remember(monthTransactions) {
        monthTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
    }
    val monthIncomeCents = remember(monthTransactions) {
        monthTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
    }
    val monthNetBalanceCents = monthIncomeCents - monthExpenseCents

    // Budget utilization
    val budgetUsagePct = if (monthlyBudgetCents > 0) {
        monthExpenseCents.toFloat() / monthlyBudgetCents.toFloat()
    } else 0f
    val remainingBudgetCents = monthlyBudgetCents - monthExpenseCents
    val isOverBudget = monthlyBudgetCents > 0 && monthExpenseCents > monthlyBudgetCents

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Overview Banner Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ),
            shape = RoundedCornerShape(20.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                // Header: Month Navigator & Privacy Mask Icon
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = { shiftMonth(-1) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Prev", modifier = Modifier.size(18.dp))
                        }
                        AnimatedContent(
                            targetState = currentYearMonth,
                            transitionSpec = {
                                val dir = monthSlideDirection
                                (slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { dir * it / 2 } + fadeIn(tween(180))) togetherWith
                                    (slideOutHorizontally(tween(180, easing = FastOutSlowInEasing)) { -dir * it / 2 } + fadeOut(tween(140)))
                            },
                            label = "MonthHeaderTransition"
                        ) { targetMonth ->
                            Text(
                                text = targetMonth,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        IconButton(onClick = { shiftMonth(1) }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next", modifier = Modifier.size(18.dp))
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onOpenRecurringTransactions) {
                            Icon(
                                imageVector = Icons.Default.EventRepeat,
                                contentDescription = "周期账",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onToggleMask) {
                            Icon(
                                imageVector = if (isMasked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle Balance Privacy",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Monthly Expense (Headline) & Summary
                Text(
                    text = "本月总支出",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AmountText(
                    amountCents = monthExpenseCents,
                    currencySymbol = currencySymbol,
                    isMasked = isMasked,
                    style = MaterialTheme.typography.displayMedium.copy(fontSize = 32.sp, fontWeight = FontWeight.Bold),
                    color = LuminaExpense
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Income & Balance Columns
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "本月总收入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AmountText(
                            amountCents = monthIncomeCents,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = LuminaIncome
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "本月结余",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AmountText(
                            amountCents = monthNetBalanceCents,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = if (monthNetBalanceCents >= 0) MaterialTheme.colorScheme.onSurface else LuminaExpense
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Monthly Budget Progress Bar Card (Tap to configure)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f))
                        .clickable { showBudgetDialog = true }
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (monthlyBudgetCents > 0) "月度预算进度" else "点击设置月度预算",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (monthlyBudgetCents > 0) {
                                Text(
                                    text = if (isOverBudget) {
                                        "已超支 $currencySymbol${String.format(Locale.US, "%.2f", -remainingBudgetCents / 100.0)}"
                                    } else {
                                        "剩余 $currencySymbol${String.format(Locale.US, "%.2f", remainingBudgetCents / 100.0)} (${String.format(Locale.US, "%.0f%%", budgetUsagePct * 100f)})"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isOverBudget) LuminaExpense else if (budgetUsagePct >= 0.8f) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (monthlyBudgetCents > 0) {
                            LinearProgressIndicator(
                                progress = { budgetUsagePct.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp),
                                color = if (isOverBudget) LuminaExpense else if (budgetUsagePct >= 0.8f) Color(0xFFF59E0B) else MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                strokeCap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }

        // View Mode Switcher (Native Android M3 SegmentedButtonRow)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val viewModes = listOf("流水明细" to Icons.AutoMirrored.Filled.FormatListBulleted, "收支日历" to Icons.Default.CalendarMonth)
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier.fillMaxWidth()
            ) {
                viewModes.forEachIndexed { index, (label, icon) ->
                    val isSelected = selectedViewMode == index
                    SegmentedButton(
                        shape = SegmentedButtonDefaults.itemShape(index = index, count = viewModes.size),
                        onClick = { selectedViewMode = index },
                        selected = isSelected,
                        icon = {
                            Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = {
                            Text(
                                text = label,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    )
                }
            }
        }

        if (selectedViewMode == 0) {
            // Timeline Stream View: Search & Filters
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LuminaCompactTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = "搜索备注或分类…",
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = RoundedCornerShape(12.dp)
                )

                val filters = listOf(
                    null to "全部",
                    TransactionType.EXPENSE to "支出",
                    TransactionType.INCOME to "收入",
                    TransactionType.TRANSFER to "转账"
                )
                for ((type, label) in filters) {
                    val isSelected = selectedFilterType == type
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilterType = type },
                        label = { Text(label, fontSize = 11.sp) },
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }

            // Stream Feed with smooth horizontal month-swipe transition
            AnimatedContent(
                targetState = currentYearMonth,
                transitionSpec = {
                    val dir = monthSlideDirection
                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -dir * it / 3 } + fadeOut(tween(180)))
                },
                modifier = Modifier.weight(1f),
                label = "TimelineMonthTransition"
            ) { animatedMonth ->
                val timelineDragOffset = remember(animatedMonth) { Animatable(0f) }
                var timelineDragX by remember { mutableFloatStateOf(0f) }
                val monthGroups = remember(dailyGroups, animatedMonth, searchQuery, selectedFilterType) {
                    dailyGroups.filter { it.dateString.startsWith(animatedMonth) }.mapNotNull { group ->
                        val matchingTx = group.transactions.filter { tx ->
                            val typeMatch = selectedFilterType == null || tx.type == selectedFilterType
                            val cat = categoriesMap[tx.categoryId]
                            val catName = formatCategoryDisplayName(cat, categoriesMap, "")
                            val queryMatch = searchQuery.isBlank() ||
                                    tx.note.contains(searchQuery, ignoreCase = true) ||
                                    catName.contains(searchQuery, ignoreCase = true)
                            typeMatch && queryMatch
                        }
                        if (matchingTx.isNotEmpty()) {
                            group.copy(
                                totalExpenseCents = matchingTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents },
                                totalIncomeCents = matchingTx.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents },
                                transactions = matchingTx
                            )
                        } else null
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = timelineDragOffset.value
                            alpha = 1f - (abs(timelineDragOffset.value) / (maxTimelineDragPx * 3f)).coerceIn(0f, 0.25f)
                        }
                        .pointerInput(animatedMonth) {
                            detectHorizontalDragGestures(
                                onDragStart = { timelineDragX = 0f },
                                onDragCancel = {
                                    timelineDragX = 0f
                                    scope.launch {
                                        timelineDragOffset.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                        )
                                    }
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    timelineDragX += dragAmount
                                    val damped = (timelineDragX * 0.45f).coerceIn(-maxTimelineDragPx, maxTimelineDragPx)
                                    scope.launch { timelineDragOffset.snapTo(damped) }
                                },
                                onDragEnd = {
                                    val delta = when {
                                        timelineDragX <= -swipeThresholdPx -> 1
                                        timelineDragX >= swipeThresholdPx -> -1
                                        else -> 0
                                    }
                                    timelineDragX = 0f
                                    if (delta != 0) {
                                        shiftMonth(delta)
                                    } else {
                                        scope.launch {
                                            timelineDragOffset.animateTo(
                                                targetValue = 0f,
                                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                            )
                                        }
                                    }
                                }
                            )
                        }
                ) {
                    if (monthGroups.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "本月暂无账目明细",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                TextButton(onClick = onQuickAdd) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("记下第一笔账")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(monthGroups, key = { it.dateString }) { group ->
                                DailyGroupItem(
                                    group = group,
                                    categoriesMap = categoriesMap,
                                    accountsMap = accountsMap,
                                    currencySymbol = currencySymbol,
                                    isMasked = isMasked,
                                    onItemClick = { tx -> selectedTxForDetail = tx }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Calendar View with smooth directional slide + fade transition
            AnimatedContent(
                targetState = currentYearMonth,
                transitionSpec = {
                    val dir = monthSlideDirection
                    (slideInHorizontally(tween(260, easing = FastOutSlowInEasing)) { dir * it / 3 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { -dir * it / 3 } + fadeOut(tween(180)))
                },
                modifier = Modifier.weight(1f),
                label = "CalendarMonthTransition"
            ) { animatedMonth ->
                val animatedMonthTransactions = remember(allTransactions, animatedMonth, zoneId) {
                    val targetYm = try {
                        YearMonth.parse(animatedMonth)
                    } catch (_: Exception) {
                        YearMonth.now(zoneId)
                    }
                    allTransactions.filter {
                        YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zoneId)) == targetYm
                    }
                }
                LedgerCalendarView(
                    currentYearMonth = animatedMonth,
                    transactions = animatedMonthTransactions,
                    categoriesMap = categoriesMap,
                    accountsMap = accountsMap,
                    currencySymbol = currencySymbol,
                    isMasked = isMasked,
                    onTransactionClick = { tx -> selectedTxForDetail = tx },
                    onQuickAdd = onQuickAdd,
                    onShiftMonth = { delta -> shiftMonth(delta) }
                )
            }
        }
    }

    // Transaction Detail Sheet
    if (selectedTxForDetail != null) {
        val tx = selectedTxForDetail!!
        val cat = categoriesMap[tx.categoryId]
        val catDisplayName = formatCategoryDisplayName(cat, categoriesMap)
        TransactionDetailSheet(
            sheetState = detailSheetState,
            transaction = tx,
            category = cat,
            categoryDisplayName = catDisplayName,
            sourceAccount = accountsMap[tx.sourceAccountId],
            targetAccount = tx.targetAccountId?.let { accountsMap[it] },
            currencySymbol = currencySymbol,
            isMasked = isMasked,
            onDismiss = { selectedTxForDetail = null },
            onEdit = {
                selectedTxForDetail = null
                onEditTransaction(tx)
            },
            onDelete = {
                selectedTxForDetail = null
                txToDelete = tx
            }
        )
    }

    // Delete Confirmation Dialog
    if (txToDelete != null) {
        val tx = txToDelete!!
        val catName = formatCategoryDisplayName(categoriesMap[tx.categoryId], categoriesMap, "账单记录")
        AlertDialog(
            onDismissRequest = { txToDelete = null },
            title = { Text("删除该笔记录") },
            text = { Text("确定要删除「$catName」吗？关联账户余额将自动回退恢复。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteTransaction(tx.id)
                        txToDelete = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { txToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    // Monthly Budget Dialog
    if (showBudgetDialog) {
        var budgetInputStr by remember {
            mutableStateOf(
                if (monthlyBudgetCents > 0) (monthlyBudgetCents / 100.0).toString() else ""
            )
        }

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("设置月度支出预算") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "设置每月期望的消费上限，超出或接近时将自动给出视觉警戒。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = budgetInputStr,
                        onValueChange = { budgetInputStr = it },
                        label = { Text("每月预算金额 ($currencySymbol)") },
                        placeholder = { Text("例如 5000") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cents = parseAmountCents(budgetInputStr)
                        onSetMonthlyBudget(cents)
                        showBudgetDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun DailyGroupItem(
    group: DailyGroup,
    categoriesMap: Map<Long, CategoryItem>,
    accountsMap: Map<Long, AccountItem>,
    currencySymbol: String,
    isMasked: Boolean,
    onItemClick: (TransactionRecord) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Group Header (Date & Daily Net)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${group.dateString} ${group.dayOfWeek}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (group.totalIncomeCents > 0) {
                        Text(
                            text = "收 +$currencySymbol${String.format(Locale.US, "%.2f", group.totalIncomeCents / 100.0)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LuminaIncome
                        )
                    }
                    if (group.totalExpenseCents > 0) {
                        Text(
                            text = "支 -$currencySymbol${String.format(Locale.US, "%.2f", group.totalExpenseCents / 100.0)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LuminaExpense
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Transaction Rows
            group.transactions.forEach { tx ->
                val cat = categoriesMap[tx.categoryId]
                val catColor = cat?.let { parseColor(it.colorHex) } ?: MaterialTheme.colorScheme.primary
                val srcAcc = accountsMap[tx.sourceAccountId]
                val tgtAcc = tx.targetAccountId?.let { accountsMap[it] }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onItemClick(tx) }
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Category icon circle
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                when (tx.type) {
                                    TransactionType.EXPENSE -> catColor.copy(alpha = 0.15f)
                                    TransactionType.INCOME -> LuminaIncome.copy(alpha = 0.15f)
                                    TransactionType.TRANSFER -> LuminaTransfer.copy(alpha = 0.15f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (tx.type == TransactionType.TRANSFER) {
                                getCategoryIcon("account_balance_wallet")
                            } else {
                                getCategoryIcon(cat?.iconName ?: "")
                            },
                            contentDescription = null,
                            tint = when (tx.type) {
                                TransactionType.EXPENSE -> catColor
                                TransactionType.INCOME -> LuminaIncome
                                TransactionType.TRANSFER -> LuminaTransfer
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (tx.type == TransactionType.TRANSFER) {
                                "转账: ${srcAcc?.name ?: ""} → ${tgtAcc?.name ?: ""}"
                            } else {
                                formatCategoryDisplayName(cat, categoriesMap)
                            },
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        val subText = buildString {
                            if (tx.note.isNotBlank()) append(tx.note)
                            if (srcAcc != null && tx.type != TransactionType.TRANSFER) {
                                if (isNotBlank()) append(" · ")
                                append(srcAcc.name)
                            }
                        }
                        if (subText.isNotBlank()) {
                            Text(
                                text = subText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    AmountText(
                        amountCents = tx.amountCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        showSign = true,
                        type = tx.type
                    )
                }
            }
        }
    }
}
