package org.lumina.ledger.ui.screens.debt

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.DebtItem
import org.lumina.ledger.model.DebtType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import java.util.Locale

@Composable
fun DebtScreen(
    repository: LedgerRepository,
    currencySymbol: String,
    isMasked: Boolean,
    onOpenMortgageCalculator: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val debts by repository.debts.collectAsStateWithLifecycle()
    val accounts by repository.accounts.collectAsStateWithLifecycle()
    val debtOverview by repository.debtOverview.collectAsStateWithLifecycle()
    val (totalRemainingDebt, monthlyDueTotal, debtToAssetRatio) = debtOverview

    var showAddDebtDialog by remember { mutableStateOf(false) }
    var selectedDebtForRepay by remember { mutableStateOf<DebtItem?>(null) }
    var debtToDelete by remember { mutableStateOf<DebtItem?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Debt Overview Header Card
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
                    text = "待还负债总额 (Remaining Liabilities)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AmountText(
                    amountCents = totalRemainingDebt,
                    currencySymbol = currencySymbol,
                    isMasked = isMasked,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 28.sp),
                    color = LuminaExpense
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("本月应还月供", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AmountText(
                            amountCents = monthlyDueTotal,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text("资产负债率", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val ratioColor = when {
                            debtToAssetRatio > 70f -> LuminaExpense
                            debtToAssetRatio > 40f -> Color(0xFFF59E0B)
                            else -> LuminaIncome
                        }
                        Text(
                            text = String.format(Locale.US, "%.1f%%", debtToAssetRatio),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ratioColor
                        )
                    }
                }
            }
        }

        // Action Buttons Row: Add Debt & Mortgage Calculator Shortcut
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onOpenMortgageCalculator,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("房贷计算器", fontSize = 14.sp)
            }
            OutlinedButton(
                onClick = { showAddDebtDialog = true },
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("新建负债", fontSize = 14.sp)
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Debt Items List
        if (debts.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("暂无任何负债项目", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "无债一身轻！也可使用上方的房贷计算器测算并存入",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(debts, key = { it.id }) { debt ->
                    DebtCardItem(
                        debt = debt,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        onRepayClick = { selectedDebtForRepay = debt },
                        onDeleteClick = { debtToDelete = debt }
                    )
                }
            }
        }
    }

    // Repayment Dialog
    if (selectedDebtForRepay != null) {
        val debt = selectedDebtForRepay!!
        var repayAmountStr by remember { mutableStateOf((debt.monthlyPaymentCents / 100).toString()) }
        var deductFromAccount by remember { mutableStateOf(false) } // 用户自主选择是否联动扣除资产账户
        var selectedSourceAccId by remember { mutableLongStateOf(accounts.firstOrNull()?.id ?: 0L) }
        var repayNote by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { selectedDebtForRepay = null },
            title = { Text("记录还款: ${debt.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "剩余待还: $currencySymbol${String.format(Locale.US, "%.2f", debt.remainingPrincipalCents / 100.0)} · 每月还款日: ${debt.dueDayOfMonth}号",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = repayAmountStr,
                        onValueChange = { repayAmountStr = it },
                        label = { Text("本次还款本金 ($currencySymbol)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 联动扣减资产账户资金选项 (提供完全自主权)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { deductFromAccount = !deductFromAccount }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = deductFromAccount,
                            onCheckedChange = { deductFromAccount = it }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("联动从资产账户扣减资金", fontSize = 13.sp)
                    }

                    if (deductFromAccount && accounts.isNotEmpty()) {
                        Text("选择扣款账户", style = MaterialTheme.typography.labelSmall)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            accounts.forEach { acc ->
                                val isSel = acc.id == selectedSourceAccId
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(
                                            if (isSel) MaterialTheme.colorScheme.primaryContainer
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .clickable { selectedSourceAccId = acc.id }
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
                    }

                    OutlinedTextField(
                        value = repayNote,
                        onValueChange = { repayNote = it },
                        label = { Text("还款说明 (可选)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val amountCents = parseAmountCents(repayAmountStr)
                        if (amountCents <= 0) {
                            Toast.makeText(context, "请输入有效金额", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        repository.recordDebtRepayment(
                            debtId = debt.id,
                            amountCents = amountCents,
                            principalCents = amountCents,
                            interestCents = 0L,
                            sourceAccountId = if (deductFromAccount) selectedSourceAccId else null,
                            deductFromAccount = deductFromAccount,
                            note = repayNote.trim()
                        )
                        Toast.makeText(context, "已成功记录还款！", Toast.LENGTH_SHORT).show()
                        selectedDebtForRepay = null
                    }
                ) {
                    Text("确认还款")
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedDebtForRepay = null }) {
                    Text("取消")
                }
            }
        )
    }

    // Add Debt Dialog
    if (showAddDebtDialog) {
        var debtName by remember { mutableStateOf("") }
        var debtType by remember { mutableStateOf(DebtType.CAR_LOAN) }
        var totalAmountWanStr by remember { mutableStateOf("10") }
        var rateStr by remember { mutableStateOf("4.2") }
        var monthlyPayStr by remember { mutableStateOf("3000") }
        var dueDayStr by remember { mutableStateOf("10") }
        var periodsStr by remember { mutableStateOf("36") }

        AlertDialog(
            onDismissRequest = { showAddDebtDialog = false },
            title = { Text("新建负债项目") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = debtName,
                        onValueChange = { debtName = it },
                        label = { Text("负债名称 (如: 车贷/装修贷)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Type selection
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val types = listOf(
                            DebtType.MORTGAGE to "房贷",
                            DebtType.CAR_LOAN to "车贷",
                            DebtType.CREDIT_CARD to "信用卡",
                            DebtType.CONSUMER_LOAN to "消费贷"
                        )
                        types.forEach { (t, label) ->
                            val isSel = debtType == t
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                                    .clickable { debtType = t }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = totalAmountWanStr,
                            onValueChange = { totalAmountWanStr = it },
                            label = { Text("金额 (万元)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = rateStr,
                            onValueChange = { rateStr = it },
                            label = { Text("年利率 (%)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = monthlyPayStr,
                            onValueChange = { monthlyPayStr = it },
                            label = { Text("每月应还 ($currencySymbol)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDayStr,
                            onValueChange = { dueDayStr = it },
                            label = { Text("还款日 (号)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = periodsStr,
                        onValueChange = { periodsStr = it },
                        label = { Text("总期数 (月)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (debtName.isBlank()) {
                            Toast.makeText(context, "请输入负债名称", Toast.LENGTH_SHORT).show()
                            return@TextButton
                        }
                        val wan = totalAmountWanStr.toDoubleOrNull() ?: 0.0
                        val principalCents = Math.round(wan * 10000.0 * 100.0)
                        val rate = rateStr.toDoubleOrNull() ?: 0.0
                        val monthlyPayCents = parseAmountCents(monthlyPayStr)
                        val dueDay = dueDayStr.toIntOrNull() ?: 10
                        val periods = periodsStr.toIntOrNull() ?: 36

                        repository.addDebt(
                            DebtItem(
                                name = debtName.trim(),
                                type = debtType,
                                totalPrincipalCents = principalCents,
                                remainingPrincipalCents = principalCents,
                                interestRatePercent = rate,
                                monthlyPaymentCents = monthlyPayCents,
                                dueDayOfMonth = dueDay,
                                totalPeriods = periods,
                                remainingPeriods = periods
                            )
                        )
                        showAddDebtDialog = false
                    }
                ) {
                    Text("创建")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDebtDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // Delete Confirmation
    if (debtToDelete != null) {
        val d = debtToDelete!!
        AlertDialog(
            onDismissRequest = { debtToDelete = null },
            title = { Text("删除该负债项目") },
            text = { Text("确定要删除「${d.name}」吗？关联的还款记录也将一并移除。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        repository.deleteDebt(d.id)
                        debtToDelete = null
                    }
                ) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { debtToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun DebtCardItem(
    debt: DebtItem,
    currencySymbol: String,
    isMasked: Boolean,
    onRepayClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val repaidCents = (debt.totalPrincipalCents - debt.remainingPrincipalCents).coerceAtLeast(0L)
    val progress = if (debt.totalPrincipalCents > 0) {
        (repaidCents.toFloat() / debt.totalPrincipalCents.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = debt.name,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = when (debt.type) {
                                DebtType.MORTGAGE -> "房贷"
                                DebtType.CAR_LOAN -> "车贷"
                                DebtType.CREDIT_CARD -> "信用卡分期"
                                DebtType.CONSUMER_LOAN -> "消费贷"
                                DebtType.PERSONAL_LOAN -> "个人借贷"
                                DebtType.OTHER -> "其他负债"
                            },
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = onDeleteClick, modifier = Modifier.size(24.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("剩余待还本金", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(
                        amountCents = debt.remainingPrincipalCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = LuminaExpense
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text("每月应还 (月供)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    AmountText(
                        amountCents = debt.monthlyPaymentCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Progress bar
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = LuminaIncome,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已还 ${String.format(Locale.US, "%.1f%%", progress * 100f)} · 剩余 ${debt.remainingPeriods}/${debt.totalPeriods} 期 · 每月 ${debt.dueDayOfMonth} 号还款",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = onRepayClick,
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 32.dp)
                ) {
                    Text("记还款", fontSize = 12.sp)
                }
            }
        }
    }
}
