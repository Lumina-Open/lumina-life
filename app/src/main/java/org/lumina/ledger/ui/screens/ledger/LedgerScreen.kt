package org.lumina.ledger.ui.screens.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.DailyGroup
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun LedgerScreen(
    dailyGroups: List<DailyGroup>,
    categories: List<CategoryItem>,
    accounts: List<AccountItem>,
    currencySymbol: String,
    isMasked: Boolean,
    onToggleMask: () -> Unit,
    onDeleteTransaction: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilterType by remember { mutableStateOf<TransactionType?>(null) }
    var txToDelete by remember { mutableStateOf<TransactionRecord?>(null) }

    val categoriesMap = remember(categories) { categories.associateBy { it.id } }
    val accountsMap = remember(accounts) { accounts.associateBy { it.id } }

    // Calculate overall month stats
    val totalExpense = dailyGroups.sumOf { it.totalExpenseCents }
    val totalIncome = dailyGroups.sumOf { it.totalIncomeCents }
    val netBalance = totalIncome - totalExpense

    // Filter transactions
    val filteredDailyGroups = remember(dailyGroups, searchQuery, selectedFilterType) {
        if (searchQuery.isBlank() && selectedFilterType == null) {
            dailyGroups
        } else {
            dailyGroups.mapNotNull { group ->
                val matchingTx = group.transactions.filter { tx ->
                    val typeMatch = selectedFilterType == null || tx.type == selectedFilterType
                    val catName = categoriesMap[tx.categoryId]?.name ?: ""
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
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Overview Banner
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val sdfMonth = SimpleDateFormat("yyyy年MM月", Locale.getDefault())
                    Text(
                        text = sdfMonth.format(Date()),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(onClick = onToggleMask) {
                        Icon(
                            imageVector = if (isMasked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle Balance Privacy",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "本月结余",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AmountText(
                    amountCents = netBalance,
                    currencySymbol = currencySymbol,
                    isMasked = isMasked,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp),
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = "总收入",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AmountText(
                            amountCents = totalIncome,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LuminaIncome
                        )
                    }
                    Column {
                        Text(
                            text = "总支出",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        AmountText(
                            amountCents = totalExpense,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = LuminaExpense
                        )
                    }
                }
            }
        }

        // Search & Filter
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("搜索备注或分类…", fontSize = 13.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(12.dp)
            )

            // Filter Chips
            val filters = listOf(
                null to "全部",
                TransactionType.EXPENSE to "支出",
                TransactionType.INCOME to "收入",
                TransactionType.TRANSFER to "转账"
            )
            for ((type, label) in filters) {
                val isSelected = selectedFilterType == type
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable { selectedFilterType = type }
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }

        // Transaction Feed List
        if (filteredDailyGroups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "暂无账目明细",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "点击底部“+”按钮，记下你的第一笔账单",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(filteredDailyGroups, key = { it.dateString }) { group ->
                    DailyGroupItem(
                        group = group,
                        categoriesMap = categoriesMap,
                        accountsMap = accountsMap,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        onItemClick = { txToDelete = it }
                    )
                }
            }
        }
    }

    // Delete Confirmation Dialog
    if (txToDelete != null) {
        val tx = txToDelete!!
        val catName = categoriesMap[tx.categoryId]?.name ?: "账单记录"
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
        shape = RoundedCornerShape(12.dp),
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

            Spacer(modifier = Modifier.height(8.dp))

            // Transaction Rows
            group.transactions.forEachIndexed { index, tx ->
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
                        Text(
                            text = if (tx.type == TransactionType.TRANSFER) "⇄" else (cat?.name?.take(1) ?: "账"),
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = when (tx.type) {
                                TransactionType.EXPENSE -> catColor
                                TransactionType.INCOME -> LuminaIncome
                                TransactionType.TRANSFER -> LuminaTransfer
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (tx.type == TransactionType.TRANSFER) {
                                "转账: ${srcAcc?.name ?: ""} → ${tgtAcc?.name ?: ""}"
                            } else {
                                cat?.name ?: "未分类"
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
