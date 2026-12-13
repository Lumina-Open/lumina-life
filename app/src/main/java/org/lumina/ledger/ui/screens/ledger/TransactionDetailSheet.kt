package org.lumina.ledger.ui.screens.ledger

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionDetailSheet(
    sheetState: SheetState,
    transaction: TransactionRecord,
    category: CategoryItem?,
    categoryDisplayName: String = category?.name ?: "未分类",
    sourceAccount: AccountItem?,
    targetAccount: AccountItem?,
    currencySymbol: String,
    isMasked: Boolean,
    onDismiss: () -> Unit,
    onEdit: (TransactionRecord) -> Unit,
    onDelete: (TransactionRecord) -> Unit
) {
    val catColor = category?.let { parseColor(it.colorHex) } ?: MaterialTheme.colorScheme.primary
    val sdf = SimpleDateFormat("yyyy年MM月dd日 HH:mm EEEE", Locale.getDefault())
    val dateString = sdf.format(Date(transaction.timestamp))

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
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Category Icon Badge
            Box(
                modifier = Modifier
                    .size(60.dp)
                    .clip(CircleShape)
                    .background(
                        when (transaction.type) {
                            TransactionType.EXPENSE -> catColor.copy(alpha = 0.18f)
                            TransactionType.INCOME -> LuminaIncome.copy(alpha = 0.18f)
                            TransactionType.TRANSFER -> LuminaTransfer.copy(alpha = 0.18f)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (transaction.type == TransactionType.TRANSFER) {
                        getCategoryIcon("account_balance_wallet")
                    } else {
                        getCategoryIcon(category?.iconName ?: "")
                    },
                    contentDescription = null,
                    tint = when (transaction.type) {
                        TransactionType.EXPENSE -> catColor
                        TransactionType.INCOME -> LuminaIncome
                        TransactionType.TRANSFER -> LuminaTransfer
                    },
                    modifier = Modifier.size(32.dp)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Category Name & Type Tag
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = if (transaction.type == TransactionType.TRANSFER) "账户互转" else categoryDisplayName,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                SuggestionChip(
                    onClick = {},
                    label = {
                        Text(
                            text = when (transaction.type) {
                                TransactionType.EXPENSE -> "支出"
                                TransactionType.INCOME -> "收入"
                                TransactionType.TRANSFER -> "转账"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = when (transaction.type) {
                                TransactionType.EXPENSE -> LuminaExpense
                                TransactionType.INCOME -> LuminaIncome
                                TransactionType.TRANSFER -> LuminaTransfer
                            }
                        )
                    },
                    shape = RoundedCornerShape(8.dp)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Amount Display
            AmountText(
                amountCents = transaction.amountCents,
                currencySymbol = currencySymbol,
                isMasked = isMasked,
                style = MaterialTheme.typography.displayMedium.copy(fontSize = 36.sp, fontWeight = FontWeight.Bold),
                showSign = true,
                type = transaction.type
            )

            Spacer(modifier = Modifier.height(20.dp))

            // Details Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    DetailRow(label = "记录时间", value = dateString)

                    if (transaction.type == TransactionType.TRANSFER) {
                        DetailRow(
                            label = "转出账户",
                            value = sourceAccount?.name ?: "未知账户"
                        )
                        DetailRow(
                            label = "转入账户",
                            value = targetAccount?.name ?: "未知账户"
                        )
                    } else {
                        DetailRow(
                            label = "支付账户",
                            value = sourceAccount?.name ?: "未指定"
                        )
                    }

                    if (transaction.note.isNotBlank()) {
                        DetailRow(label = "备注说明", value = transaction.note)
                    }

                    if (transaction.tags.isNotBlank()) {
                        DetailRow(label = "关联标签", value = transaction.tags)
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            // Action Buttons: Delete & Edit
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = { onDelete(transaction) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.onErrorContainer
                    )
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("删除", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = { onEdit(transaction) },
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("编辑账单", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
