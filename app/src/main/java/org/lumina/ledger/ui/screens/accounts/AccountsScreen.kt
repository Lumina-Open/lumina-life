package org.lumina.ledger.ui.screens.accounts

import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.screens.debt.DebtScreen
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val ACCOUNT_COLOR_PALETTE = listOf(
    "#10B981", "#059669", "#0284C7", "#3B82F6", "#6366F1",
    "#8B5CF6", "#E11D48", "#F97316", "#F59E0B", "#64748B"
)

internal fun <T> moveListItem(list: List<T>, fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex) return list
    if (fromIndex !in list.indices || toIndex !in list.indices) return list
    val mutable = list.toMutableList()
    val item = mutable.removeAt(fromIndex)
    mutable.add(toIndex, item)
    return mutable
}

internal fun formatAccountBalanceForInput(cents: Long): String {
    if (cents == 0L) return "0"
    val absCents = kotlin.math.abs(cents)
    val sign = if (cents < 0L) "-" else ""
    return if (absCents % 100L == 0L) {
        "$sign${absCents / 100L}"
    } else {
        "$sign${String.format(Locale.US, "%.2f", absCents / 100.0)}"
    }
}

internal fun parseSignedBalanceCents(input: String): Long? {
    val trimmed = input.trim()
    if (trimmed.isEmpty()) return null
    val value = trimmed.toDoubleOrNull() ?: return null
    if (!value.isFinite()) return null
    return (value * 100.0).roundToLong()
}

internal fun defaultIconForAccountType(type: AccountType): String {
    return when (type) {
        AccountType.CASH -> "payments"
        AccountType.E_WALLET -> "account_balance_wallet"
        AccountType.BANK_CARD -> "credit_card"
        AccountType.CREDIT_CARD -> "payment"
        AccountType.INVESTMENT -> "trending_up"
    }
}

internal fun defaultColorForAccountType(type: AccountType): String {
    return when (type) {
        AccountType.CASH -> "#10B981"
        AccountType.BANK_CARD -> "#0284C7"
        AccountType.CREDIT_CARD -> "#F59E0B"
        AccountType.E_WALLET -> "#059669"
        AccountType.INVESTMENT -> "#8B5CF6"
    }
}

internal fun canDeleteAccount(accountCount: Int): Boolean = accountCount > 1

internal fun countRelatedTransactions(
    transactions: List<TransactionRecord>,
    accountId: Long
): Int = transactions.count { it.sourceAccountId == accountId || it.targetAccountId == accountId }

@Composable
fun AccountsScreen(
    repository: LedgerRepository,
    currencySymbol: String,
    isMasked: Boolean,
    onOpenMortgageCalculator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var selectedSegment by rememberSaveable { mutableIntStateOf(0) } // 0: 资产账户, 1: 负债贷款

    val accounts by repository.accounts.collectAsStateWithLifecycle()
    val transactions by repository.transactions.collectAsStateWithLifecycle()
    val netAssetsSummary by repository.netAssetsSummary.collectAsStateWithLifecycle()
    val (netWorth, totalAssets, totalLiabilities) = netAssetsSummary

    var showAddDialog by remember { mutableStateOf(false) }
    var editingAccount by remember { mutableStateOf<AccountItem?>(null) }
    var accountToDelete by remember { mutableStateOf<AccountItem?>(null) }
    var revealedAccountId by remember { mutableStateOf<Long?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }

    // Drag-and-drop state
    val listState = rememberLazyListState()
    var orderedAccounts by remember { mutableStateOf(accounts) }
    var draggingAccountId by remember { mutableStateOf<Long?>(null) }
    var pendingOrderIds by remember { mutableStateOf<List<Long>?>(null) }
    var draggingOffsetY by remember { mutableFloatStateOf(0f) }
    var dragOrderChanged by remember { mutableStateOf(false) }

    LaunchedEffect(accounts, draggingAccountId, pendingOrderIds) {
        if (draggingAccountId != null) return@LaunchedEffect
        val pending = pendingOrderIds
        if (pending != null) {
            if (accounts.map { it.id } == pending || accounts.size != pending.size) {
                orderedAccounts = accounts
                pendingOrderIds = null
            }
        } else {
            orderedAccounts = accounts
        }
    }

    fun onStartDrag(accountId: Long) {
        revealedAccountId = null
        pendingOrderIds = null
        draggingAccountId = accountId
        draggingOffsetY = 0f
        dragOrderChanged = false
        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    fun onDragDelta(deltaY: Float) {
        val activeId = draggingAccountId ?: return
        draggingOffsetY += deltaY

        val visibleItems = listState.layoutInfo.visibleItemsInfo
        val draggedInfo = visibleItems.firstOrNull { it.key == activeId } ?: return
        val currentIndex = orderedAccounts.indexOfFirst { it.id == activeId }
        if (currentIndex < 0) return

        val draggedCenterY = draggedInfo.offset + draggingOffsetY + draggedInfo.size / 2f

        val nextId = orderedAccounts.getOrNull(currentIndex + 1)?.id
        val prevId = orderedAccounts.getOrNull(currentIndex - 1)?.id

        val nextInfo = if (nextId != null) visibleItems.firstOrNull { it.key == nextId } else null
        val prevInfo = if (prevId != null) visibleItems.firstOrNull { it.key == prevId } else null

        val targetIndex: Int
        val targetInfoOffset: Int
        when {
            nextInfo != null && draggedCenterY > nextInfo.offset + nextInfo.size / 2f -> {
                targetIndex = currentIndex + 1
                targetInfoOffset = nextInfo.offset
            }
            prevInfo != null && draggedCenterY < prevInfo.offset + prevInfo.size / 2f -> {
                targetIndex = currentIndex - 1
                targetInfoOffset = prevInfo.offset
            }
            else -> return
        }

        val firstIdx = listState.firstVisibleItemIndex
        val firstOffset = listState.firstVisibleItemScrollOffset

        orderedAccounts = moveListItem(orderedAccounts, currentIndex, targetIndex)
        draggingOffsetY -= (targetInfoOffset - draggedInfo.offset)
        dragOrderChanged = true
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)

        if (currentIndex == firstIdx || targetIndex == firstIdx) {
            listState.requestScrollToItem(firstIdx, firstOffset)
        }
    }

    fun onFinishDrag() {
        if (draggingAccountId == null) return
        val shouldPersist = dragOrderChanged
        val finalIds = orderedAccounts.map { it.id }
        if (shouldPersist) {
            pendingOrderIds = finalIds
        }
        draggingAccountId = null
        draggingOffsetY = 0f
        dragOrderChanged = false
        if (shouldPersist) {
            repository.reorderAccounts(finalIds)
        }
    }

    val currentOnDragDelta by rememberUpdatedState(::onDragDelta)

    LaunchedEffect(draggingAccountId) {
        val activeId = draggingAccountId ?: return@LaunchedEffect
        while (draggingAccountId == activeId) {
            val layoutInfo = listState.layoutInfo
            val draggedInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.key == activeId }
            if (draggedInfo != null) {
                val viewportStart = layoutInfo.viewportStartOffset.toFloat()
                val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
                val viewportHeight = viewportEnd - viewportStart
                val edgeThreshold = (viewportHeight * 0.14f).coerceIn(48f, 140f)
                val visualTop = draggedInfo.offset + draggingOffsetY
                val visualBottom = visualTop + draggedInfo.size

                val scrollRequest = when {
                    visualTop < viewportStart + edgeThreshold && listState.canScrollBackward -> -12f
                    visualBottom > viewportEnd - edgeThreshold && listState.canScrollForward -> 12f
                    else -> 0f
                }

                if (scrollRequest != 0f) {
                    val consumed = listState.scrollBy(scrollRequest)
                    if (consumed != 0f) {
                        currentOnDragDelta(consumed)
                    }
                }
            }
            delay(16L)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp)
    ) {
        // Top Segmented Switch: 资产 vs 负债
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val tabs = listOf("资产账户 (Assets)", "负债管理 (Liabilities)")
            tabs.forEachIndexed { index, label ->
                val isSel = selectedSegment == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { selectedSegment = index }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        if (selectedSegment == 1) {
            // Render Debt Screen
            DebtScreen(
                repository = repository,
                currencySymbol = currencySymbol,
                isMasked = isMasked,
                onOpenMortgageCalculator = onOpenMortgageCalculator
            )
        } else {
            // Render Assets Screen
            // Net Assets Header Card
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                )
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "净资产 (Net Worth = 资产 - 负债)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amountCents = netWorth,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp),
                        color = if (netWorth >= 0) MaterialTheme.colorScheme.onSurface else LuminaExpense
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "总资产",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AmountText(
                                amountCents = totalAssets,
                                currencySymbol = currencySymbol,
                                isMasked = isMasked,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LuminaIncome
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "总负债 (含房贷等)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AmountText(
                                amountCents = totalLiabilities,
                                currencySymbol = currencySymbol,
                                isMasked = isMasked,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LuminaExpense
                            )
                        }
                    }
                }
            }

            // Action Buttons: Add Account & Transfer Funds
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showTransferDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("账户互转", fontSize = 14.sp)
                }
                OutlinedButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("新建账户", fontSize = 14.sp)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Section Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "账户列表",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "拖左侧图标排序 · 左滑显示删除 · 点击编辑",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Accounts List (handle-only drag reordering & swipe-left-to-reveal delete)
            val allowDelete = canDeleteAccount(orderedAccounts.size)
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(orderedAccounts, key = { it.id }) { acc ->
                    val isDragging = draggingAccountId == acc.id
                    SwipeToRevealDeleteRow(
                        isRevealed = revealedAccountId == acc.id,
                        canReveal = allowDelete && draggingAccountId == null,
                        onExpanded = { revealedAccountId = acc.id },
                        onCollapsed = {
                            if (revealedAccountId == acc.id) {
                                revealedAccountId = null
                            }
                        },
                        onDeleteClick = {
                            revealedAccountId = null
                            accountToDelete = acc
                        },
                        modifier = Modifier
                            .then(if (isDragging) Modifier else Modifier.animateItem())
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                translationY = if (isDragging) draggingOffsetY else 0f
                                scaleX = if (isDragging) 1.02f else 1f
                                scaleY = if (isDragging) 1.02f else 1f
                                shadowElevation = if (isDragging) 16f else 0f
                            }
                    ) {
                        AccountRowCard(
                            account = acc,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked,
                            isDragging = isDragging,
                            onEditClick = {
                                if (revealedAccountId != null) {
                                    revealedAccountId = null
                                } else {
                                    editingAccount = acc
                                }
                            },
                            onDragStart = { onStartDrag(acc.id) },
                            onDragDelta = { deltaY -> onDragDelta(deltaY) },
                            onDragEnd = { onFinishDrag() }
                        )
                    }
                }
            }
        }
    }

    // Add / Edit Account Dialog
    if (showAddDialog || editingAccount != null) {
        val target = editingAccount
        AccountEditorDialog(
            account = target,
            currencySymbol = currencySymbol,
            canDelete = canDeleteAccount(orderedAccounts.size),
            onRequestDelete = {
                if (target != null) {
                    editingAccount = null
                    accountToDelete = target
                }
            },
            onDismiss = {
                showAddDialog = false
                editingAccount = null
            },
            onSave = { name, type, balanceCents, colorHex, iconName, isExcluded ->
                if (target == null) {
                    repository.addAccount(
                        name = name,
                        type = type,
                        initialBalanceCents = balanceCents,
                        colorHex = colorHex,
                        iconName = iconName,
                        isExcluded = isExcluded
                    )
                } else {
                    repository.updateAccount(
                        id = target.id,
                        name = name,
                        type = type,
                        balanceCents = balanceCents,
                        colorHex = colorHex,
                        iconName = iconName,
                        isExcluded = isExcluded
                    )
                }
                showAddDialog = false
                editingAccount = null
            }
        )
    }

    // Delete Account Confirmation Dialog
    val pendingDelete = accountToDelete
    if (pendingDelete != null) {
        val relatedTxCount = countRelatedTransactions(transactions, pendingDelete.id)
        AlertDialog(
            onDismissRequest = { accountToDelete = null },
            title = { Text("删除账户") },
            text = {
                Text(
                    if (relatedTxCount > 0) {
                        "确定要删除账户「${pendingDelete.name}」吗？\n\n该账户关联 $relatedTxCount 笔历史账单，删除账户后历史账单将保留，关联的周期账会自动切换至其他账户。"
                    } else {
                        "确定要删除账户「${pendingDelete.name}」吗？删除后无法恢复。"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = pendingDelete
                        accountToDelete = null
                        scope.launch {
                            val deleted = repository.deleteAccount(target.id)
                            if (deleted) {
                                Toast.makeText(context, "已删除账户「${target.name}」", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "至少需要保留一个账户", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { accountToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    // Transfer Dialog
    if (showTransferDialog && accounts.isNotEmpty()) {
        var srcId by remember { mutableLongStateOf(accounts.first().id) }
        var tgtId by remember { mutableLongStateOf(accounts.getOrNull(1)?.id ?: accounts.first().id) }
        var amountStr by remember { mutableStateOf("") }
        var transferNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("账户互转") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("转出账户 (From)", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        accounts.forEach { acc ->
                            val isSel = acc.id == srcId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSel) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { srcId = acc.id }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = acc.name,
                                    fontSize = 11.sp,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Text("转入账户 (To)", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        accounts.forEach { acc ->
                            val isSel = acc.id == tgtId
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSel) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { tgtId = acc.id }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = acc.name,
                                    fontSize = 11.sp,
                                    color = if (isSel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("转账金额 ($currencySymbol)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = transferNote,
                        onValueChange = { transferNote = it },
                        label = { Text("转账备注 (可选)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cents = parseAmountCents(amountStr)
                        if (cents <= 0) {
                            Toast.makeText(context, "请输入有效金额", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        if (srcId == tgtId) {
                            Toast.makeText(context, "转出账户与转入账户不能相同", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        repository.transfer(
                            sourceAccountId = srcId,
                            targetAccountId = tgtId,
                            amountCents = cents,
                            note = transferNote.trim()
                        )
                        showTransferDialog = false
                    }
                ) {
                    Text("转账")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccountEditorDialog(
    account: AccountItem?,
    currencySymbol: String,
    canDelete: Boolean,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        type: AccountType,
        balanceCents: Long,
        colorHex: String,
        iconName: String,
        isExcluded: Boolean
    ) -> Unit
) {
    val context = LocalContext.current
    val isEditing = account != null

    var accName by remember(account) { mutableStateOf(account?.name ?: "") }
    var accType by remember(account) { mutableStateOf(account?.type ?: AccountType.BANK_CARD) }
    var balanceStr by remember(account) {
        mutableStateOf(if (account != null) formatAccountBalanceForInput(account.balanceCents) else "0")
    }
    var selectedColor by remember(account) {
        mutableStateOf(account?.colorHex ?: defaultColorForAccountType(AccountType.BANK_CARD))
    }
    var colorManuallyPicked by remember(account) { mutableStateOf(isEditing) }
    var isExcluded by remember(account) { mutableStateOf(account?.isExcludedFromTotal ?: false) }

    val accountTypes = remember {
        listOf(
            AccountType.CASH to "现金",
            AccountType.BANK_CARD to "储蓄卡",
            AccountType.E_WALLET to "移动支付",
            AccountType.CREDIT_CARD to "信用卡",
            AccountType.INVESTMENT to "投资理财"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "编辑账户" else "新建账户") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = accName,
                    onValueChange = { accName = it },
                    label = { Text("账户名称 (如: 工商储蓄卡)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "账户类型",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        accountTypes.forEach { (type, label) ->
                            FilterChip(
                                selected = accType == type,
                                onClick = {
                                    accType = type
                                    if (!colorManuallyPicked) {
                                        selectedColor = defaultColorForAccountType(type)
                                    }
                                },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedTextField(
                        value = balanceStr,
                        onValueChange = { balanceStr = it },
                        label = {
                            Text(if (isEditing) "当前余额 ($currencySymbol)" else "初始余额 ($currencySymbol)")
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "支持负数（如信用卡欠款填 -500）",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "账户颜色",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ACCOUNT_COLOR_PALETTE.forEach { hex ->
                            val c = parseColor(hex)
                            val isSel = hex.equals(selectedColor, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .background(c)
                                    .border(
                                        width = if (isSel) 2.5.dp else 0.dp,
                                        color = if (isSel) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        selectedColor = hex
                                        colorManuallyPicked = true
                                    }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .clickable { isExcluded = !isExcluded }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "不计入总资产",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "不参与总资产与净资产统计",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = isExcluded,
                        onCheckedChange = { isExcluded = it }
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (isEditing && canDelete) {
                    TextButton(onClick = onRequestDelete) {
                        Text("删除", color = LuminaExpense)
                    }
                }
                TextButton(
                    onClick = {
                        val trimmedName = accName.trim()
                        if (trimmedName.isEmpty()) {
                            Toast.makeText(context, "请输入账户名称", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        val balanceCents = parseSignedBalanceCents(balanceStr)
                        if (balanceCents == null) {
                            Toast.makeText(context, "请输入有效余额数字", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        onSave(
                            trimmedName,
                            accType,
                            balanceCents,
                            selectedColor,
                            defaultIconForAccountType(accType),
                            isExcluded
                        )
                    }
                ) {
                    Text(if (isEditing) "保存" else "创建", fontWeight = FontWeight.Bold)
                }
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
private fun SwipeToRevealDeleteRow(
    isRevealed: Boolean,
    canReveal: Boolean,
    onExpanded: () -> Unit,
    onCollapsed: () -> Unit,
    onDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val actionWidthDp = 84.dp
    val actionWidthPx = with(LocalDensity.current) { actionWidthDp.toPx() }
    val offsetX = remember { Animatable(0f) }
    val coroutineScope = rememberCoroutineScope()
    val currentOnExpanded by rememberUpdatedState(onExpanded)
    val currentOnCollapsed by rememberUpdatedState(onCollapsed)
    val currentOnDeleteClick by rememberUpdatedState(onDeleteClick)

    LaunchedEffect(isRevealed, canReveal) {
        val target = if (isRevealed && canReveal) -actionWidthPx else 0f
        if (offsetX.value != target) {
            offsetX.animateTo(
                targetValue = target,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
            )
        }
    }

    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
    ) {
        if (offsetX.value < -1f) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(LuminaExpense),
                contentAlignment = Alignment.CenterEnd
            ) {
                Box(
                    modifier = Modifier
                        .width(actionWidthDp)
                        .fillMaxHeight()
                        .clickable {
                            currentOnCollapsed()
                            currentOnDeleteClick()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "删除账户",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "删除",
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold)
                        )
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .pointerInput(canReveal, actionWidthPx) {
                    if (!canReveal) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val shouldReveal = offsetX.value <= -actionWidthPx * 0.45f
                            coroutineScope.launch {
                                if (shouldReveal) {
                                    currentOnExpanded()
                                    offsetX.animateTo(
                                        targetValue = -actionWidthPx,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                } else {
                                    currentOnCollapsed()
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            val shouldReveal = offsetX.value <= -actionWidthPx * 0.45f
                            coroutineScope.launch {
                                if (shouldReveal) {
                                    currentOnExpanded()
                                    offsetX.animateTo(
                                        targetValue = -actionWidthPx,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                } else {
                                    currentOnCollapsed()
                                    offsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                    )
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            val newOffset = (offsetX.value + dragAmount).coerceIn(-actionWidthPx, 0f)
                            if (newOffset != offsetX.value) {
                                change.consume()
                                coroutineScope.launch {
                                    offsetX.snapTo(newOffset)
                                }
                            }
                        }
                    )
                }
        ) {
            content()
        }
    }
}

@Composable
private fun AccountRowCard(
    account: AccountItem,
    currencySymbol: String,
    isMasked: Boolean,
    isDragging: Boolean,
    onEditClick: () -> Unit,
    onDragStart: () -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragDelta by rememberUpdatedState(onDragDelta)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)

    val cardShape = RoundedCornerShape(12.dp)
    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (isDragging) 1.5.dp else 0.dp,
                color = if (isDragging) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.Transparent,
                shape = cardShape
            )
            .clip(cardShape)
            .clickable(enabled = !isDragging) { onEditClick() },
        shape = cardShape,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Drag Handle (only way to reorder accounts)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .pointerInput(account.id) {
                        detectVerticalDragGestures(
                            onDragStart = { currentOnDragStart() },
                            onDragEnd = { currentOnDragEnd() },
                            onDragCancel = { currentOnDragEnd() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                currentOnDragDelta(dragAmount)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.DragHandle,
                    contentDescription = "拖拽排序",
                    tint = if (isDragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(2.dp))

            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(parseColor(account.colorHex))
            )

            Spacer(modifier = Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                val typeLabel = when (account.type) {
                    AccountType.CASH -> "现金账户"
                    AccountType.BANK_CARD -> "借记储蓄卡"
                    AccountType.CREDIT_CARD -> "信用卡 / 信用借款"
                    AccountType.E_WALLET -> "第三方数字钱包"
                    AccountType.INVESTMENT -> "投资理财账户"
                }
                Text(
                    text = if (account.isExcludedFromTotal) "$typeLabel · 不计入总资产" else typeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            AmountText(
                amountCents = account.balanceCents,
                currencySymbol = currencySymbol,
                isMasked = isMasked,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (account.balanceCents < 0) LuminaExpense else MaterialTheme.colorScheme.onSurface
            )

            IconButton(
                onClick = onEditClick,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "编辑账户",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
