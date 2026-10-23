package org.lumina.ledger.ui.screens.accounts

import android.widget.Toast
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.AccountType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.screens.debt.DebtScreen
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome

@Composable
fun AccountsScreen(
    repository: LedgerRepository,
    currencySymbol: String,
    isMasked: Boolean,
    onOpenMortgageCalculator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var selectedSegment by remember { mutableIntStateOf(0) } // 0: 资产账户, 1: 负债贷款

    val accounts by repository.accounts.collectAsState()
    val netAssetsSummary by repository.netAssetsSummary.collectAsState(initial = Triple(0L, 0L, 0L))
    val (netWorth, totalAssets, totalLiabilities) = netAssetsSummary

    var showAddDialog by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }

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

            // Accounts List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(accounts, key = { it.id }) { acc ->
                    AccountRowCard(
                        account = acc,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked
                    )
                }
            }
        }
    }

    // Add Account Dialog
    if (showAddDialog) {
        var accName by remember { mutableStateOf("") }
        var accType by remember { mutableStateOf(AccountType.BANK_CARD) }
        var initBalStr by remember { mutableStateOf("0") }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("新建账户") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = accName,
                        onValueChange = { accName = it },
                        label = { Text("账户名称 (如: 工商储蓄卡)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("账户类型", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val types = listOf(
                            AccountType.CASH to "现金",
                            AccountType.BANK_CARD to "储蓄卡",
                            AccountType.E_WALLET to "移动支付",
                            AccountType.CREDIT_CARD to "信用卡"
                        )
                        for ((t, label) in types) {
                            val isSel = accType == t
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSel) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { accType = t }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = initBalStr,
                        onValueChange = { initBalStr = it },
                        label = { Text("初始余额 ($currencySymbol)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (accName.isBlank()) {
                            Toast.makeText(context, "请输入账户名称", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        val balCents = parseAmountCents(initBalStr)
                        repository.addAccount(
                            name = accName.trim(),
                            type = accType,
                            initialBalanceCents = balCents,
                            colorHex = when (accType) {
                                AccountType.CASH -> "#10B981"
                                AccountType.BANK_CARD -> "#0284C7"
                                AccountType.CREDIT_CARD -> "#F59E0B"
                                AccountType.E_WALLET -> "#059669"
                                AccountType.INVESTMENT -> "#8B5CF6"
                            },
                            iconName = "account_balance_wallet"
                        )
                        showAddDialog = false
                    }
                ) {
                    Text("创建")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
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
                        modifier = Modifier.fillMaxWidth(),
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
                        modifier = Modifier.fillMaxWidth(),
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

@Composable
private fun AccountRowCard(
    account: AccountItem,
    currencySymbol: String,
    isMasked: Boolean
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(parseColor(account.colorHex))
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = when (account.type) {
                        AccountType.CASH -> "现金账户"
                        AccountType.BANK_CARD -> "借记储蓄卡"
                        AccountType.CREDIT_CARD -> "信用卡 / 信用借款"
                        AccountType.E_WALLET -> "第三方数字钱包"
                        AccountType.INVESTMENT -> "投资理财账户"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            AmountText(
                amountCents = account.balanceCents,
                currencySymbol = currencySymbol,
                isMasked = isMasked,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (account.balanceCents < 0) LuminaExpense else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
