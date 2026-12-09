package org.lumina.ledger.ui.screens.entry

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetState
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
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
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.RecurringFrequency
import org.lumina.ledger.model.RecurringTransaction
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.NumericKeypad
import org.lumina.ledger.ui.components.evaluateExpression
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseAmountCents
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickEntryBottomSheet(
    sheetState: SheetState,
    categories: List<CategoryItem>,
    accounts: List<AccountItem>,
    currencySymbol: String,
    editingTransaction: TransactionRecord? = null,
    onDismiss: () -> Unit,
    onSaveTransaction: (TransactionRecord) -> Unit,
    onUpdateTransaction: ((TransactionRecord) -> Unit)? = null,
    onDeleteTransaction: ((Long) -> Unit)? = null,
    onOpenRecurring: ((RecurringTransaction?) -> Unit)? = null,
    onOpenCategoryManager: ((TransactionType) -> Unit)? = null
) {
    val context = LocalContext.current
    val isEditing = editingTransaction != null

    var currentType by remember {
        mutableStateOf(editingTransaction?.type ?: TransactionType.EXPENSE)
    }

    var inputExpression by remember {
        mutableStateOf(
            if (editingTransaction != null) {
                val amt = editingTransaction.amountCents / 100.0
                if (amt == amt.toLong().toDouble()) amt.toLong().toString() else String.format(Locale.US, "%.2f", amt)
            } else "0"
        )
    }

    var note by remember { mutableStateOf(editingTransaction?.note ?: "") }
    var tags by remember { mutableStateOf(editingTransaction?.tags ?: "") }
    var selectedTimestamp by remember { mutableLongStateOf(editingTransaction?.timestamp ?: System.currentTimeMillis()) }

    val filteredCategories = remember(categories, currentType) {
        categories.filter { it.type == currentType }
    }
    val primaryCategories = remember(filteredCategories) {
        filteredCategories.filter { it.parentId == null }
    }
    val subcategoriesByParent = remember(filteredCategories) {
        filteredCategories.filter { it.parentId != null }.groupBy { it.parentId!! }
    }

    var selectedPrimaryCategoryId by remember(currentType, primaryCategories) {
        val initialPrimaryId = if (editingTransaction != null && editingTransaction.type == currentType) {
            val existingCat = filteredCategories.find { it.id == editingTransaction.categoryId }
            existingCat?.parentId ?: existingCat?.id ?: primaryCategories.firstOrNull()?.id ?: 0L
        } else {
            primaryCategories.firstOrNull()?.id ?: 0L
        }
        mutableLongStateOf(initialPrimaryId)
    }

    var selectedCategoryId by remember(currentType, filteredCategories) {
        val initialId = if (editingTransaction != null && editingTransaction.type == currentType) {
            editingTransaction.categoryId
        } else {
            primaryCategories.firstOrNull()?.id ?: 0L
        }
        mutableLongStateOf(initialId)
    }

    val currentSubcategories = remember(subcategoriesByParent, selectedPrimaryCategoryId) {
        subcategoriesByParent[selectedPrimaryCategoryId].orEmpty()
    }

    var selectedSourceAccountId by remember(accounts) {
        val initialId = editingTransaction?.sourceAccountId ?: accounts.firstOrNull()?.id ?: 0L
        mutableLongStateOf(initialId)
    }

    var selectedTargetAccountId by remember(accounts) {
        val initialId = editingTransaction?.targetAccountId
            ?: accounts.getOrNull(1)?.id
            ?: accounts.firstOrNull()?.id
            ?: 0L
        mutableLongStateOf(initialId)
    }

    var showDatePickerDialog by remember { mutableStateOf(false) }
    var showAccountPickerDialog by remember { mutableStateOf(false) }

    // Live arithmetic preview
    val hasOperator = inputExpression.contains('+') || (inputExpression.indexOf('-') > 0)
    val liveCalculated = remember(inputExpression) {
        if (hasOperator) evaluateExpression(inputExpression) else ""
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
                .padding(bottom = 8.dp)
        ) {
            // Header: Type Switcher (Native Android M3 SegmentedButtonRow) & Close
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val types = listOf(
                    TransactionType.EXPENSE to "支出",
                    TransactionType.INCOME to "收入",
                    TransactionType.TRANSFER to "转账"
                )
                SingleChoiceSegmentedButtonRow(
                    modifier = Modifier.weight(1f)
                ) {
                    types.forEachIndexed { index, (type, label) ->
                        val isSelected = currentType == type
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = types.size),
                            onClick = { currentType = type },
                            selected = isSelected,
                            colors = SegmentedButtonDefaults.colors(
                                activeContainerColor = when (type) {
                                    TransactionType.EXPENSE -> MaterialTheme.colorScheme.errorContainer
                                    TransactionType.INCOME -> MaterialTheme.colorScheme.primaryContainer
                                    TransactionType.TRANSFER -> MaterialTheme.colorScheme.secondaryContainer
                                },
                                activeContentColor = when (type) {
                                    TransactionType.EXPENSE -> MaterialTheme.colorScheme.onErrorContainer
                                    TransactionType.INCOME -> MaterialTheme.colorScheme.onPrimaryContainer
                                    TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSecondaryContainer
                                }
                            ),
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

                Spacer(modifier = Modifier.width(8.dp))

                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Amount Display & Live Arithmetic Result
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = currencySymbol,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = when (currentType) {
                            TransactionType.EXPENSE -> LuminaExpense
                            TransactionType.INCOME -> LuminaIncome
                            TransactionType.TRANSFER -> LuminaTransfer
                        },
                        modifier = Modifier.padding(bottom = 6.dp, end = 4.dp)
                    )
                    Text(
                        text = inputExpression,
                        fontSize = 38.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1
                    )
                }

                if (hasOperator && liveCalculated.isNotBlank()) {
                    Text(
                        text = "= $currencySymbol$liveCalculated",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
            }

            // Category Grid (Primary + Subcategory Strip for Expense and Income)
            if (currentType != TransactionType.TRANSFER) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(primaryCategories, key = { it.id }) { cat ->
                        val isSelected = cat.id == selectedPrimaryCategoryId
                        val catColor = parseColor(cat.colorHex)

                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedPrimaryCategoryId = cat.id
                                    selectedCategoryId = cat.id
                                }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isSelected) catColor.copy(alpha = 0.22f)
                                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 0.dp,
                                        color = if (isSelected) catColor else Color.Transparent,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = getCategoryIcon(cat.iconName),
                                    contentDescription = cat.name,
                                    tint = if (isSelected) catColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = cat.name,
                                fontSize = 11.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) catColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    if (onOpenCategoryManager != null) {
                        item(key = "manage_categories_btn") {
                            Column(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenCategoryManager(currentType) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Tune,
                                        contentDescription = "管理分类",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "管理",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Secondary Subcategory Strip (iCost-style)
                AnimatedVisibility(visible = currentSubcategories.isNotEmpty() || onOpenCategoryManager != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        currentSubcategories.forEach { sub ->
                            val isSubSelected = sub.id == selectedCategoryId
                            val subColor = parseColor(sub.colorHex)
                            FilterChip(
                                selected = isSubSelected,
                                onClick = {
                                    selectedCategoryId = if (isSubSelected) selectedPrimaryCategoryId else sub.id
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = getCategoryIcon(sub.iconName),
                                        contentDescription = null,
                                        tint = if (isSubSelected) subColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = { Text(sub.name, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = subColor.copy(alpha = 0.18f),
                                    selectedLabelColor = subColor
                                ),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }

                        if (onOpenCategoryManager != null) {
                            AssistChip(
                                onClick = { onOpenCategoryManager(currentType) },
                                label = { Text("+ 自定义", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary) },
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }
                }
            } else {
                // Transfer Account Selectors (From -> To)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("转出账户 (From)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        accounts.forEach { acc ->
                            val isSel = acc.id == selectedSourceAccountId
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedSourceAccountId = acc.id },
                                label = { Text(acc.name, fontSize = 12.sp) }
                            )
                        }
                    }

                    Text("转入账户 (To)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        accounts.forEach { acc ->
                            val isSel = acc.id == selectedTargetAccountId
                            FilterChip(
                                selected = isSel,
                                onClick = { selectedTargetAccountId = acc.id },
                                label = { Text(acc.name, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            // Auxiliary Action Strip: Date AssistChip, Account AssistChip, Quick Tags & Note
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Date Chip
                val dateLabel = remember(selectedTimestamp) {
                    val calNow = Calendar.getInstance()
                    val calRecord = Calendar.getInstance().apply { timeInMillis = selectedTimestamp }
                    if (calNow.get(Calendar.YEAR) == calRecord.get(Calendar.YEAR) &&
                        calNow.get(Calendar.DAY_OF_YEAR) == calRecord.get(Calendar.DAY_OF_YEAR)
                    ) {
                        "今天"
                    } else {
                        calNow.add(Calendar.DAY_OF_YEAR, -1)
                        if (calNow.get(Calendar.YEAR) == calRecord.get(Calendar.YEAR) &&
                            calNow.get(Calendar.DAY_OF_YEAR) == calRecord.get(Calendar.DAY_OF_YEAR)
                        ) {
                            "昨天"
                        } else {
                            SimpleDateFormat("MM-dd", Locale.getDefault()).format(Date(selectedTimestamp))
                        }
                    }
                }
                AssistChip(
                    onClick = { showDatePickerDialog = true },
                    label = { Text(dateLabel, fontSize = 12.sp) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CalendarToday,
                            contentDescription = "Date",
                            modifier = Modifier.size(14.dp)
                        )
                    },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                    ),
                    shape = RoundedCornerShape(10.dp)
                )

                // Recurring Entry Chip (next to Today chip)
                if (!isEditing && onOpenRecurring != null) {
                    AssistChip(
                        onClick = {
                            val cents = parseAmountCents(inputExpression)
                            val draft = if (cents > 0L || note.isNotBlank()) {
                                val selectedDate = Instant.ofEpochMilli(selectedTimestamp)
                                    .atZone(ZoneId.systemDefault())
                                    .toLocalDate()
                                RecurringTransaction(
                                    id = 0L,
                                    name = note.trim(),
                                    type = currentType,
                                    amountCents = cents,
                                    categoryId = if (currentType == TransactionType.TRANSFER) 0L else selectedCategoryId,
                                    sourceAccountId = selectedSourceAccountId,
                                    targetAccountId = if (currentType == TransactionType.TRANSFER) selectedTargetAccountId else null,
                                    frequency = RecurringFrequency.MONTHLY,
                                    monthOfYear = selectedDate.monthValue,
                                    dayOfMonth = selectedDate.dayOfMonth,
                                    startDate = selectedDate.toString(),
                                    tags = tags.trim().ifBlank { "周期账" },
                                    note = note.trim()
                                )
                            } else {
                                null
                            }
                            onOpenRecurring(draft)
                        },
                        label = { Text("周期账", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.EventRepeat,
                                contentDescription = "周期账",
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Account Chip (in EXPENSE and INCOME)
                if (currentType != TransactionType.TRANSFER) {
                    val srcAcc = accounts.find { it.id == selectedSourceAccountId }
                    AssistChip(
                        onClick = { showAccountPickerDialog = true },
                        label = { Text(srcAcc?.name ?: "选择账户", fontSize = 12.sp) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.AccountBalanceWallet,
                                contentDescription = "Account",
                                modifier = Modifier.size(14.dp)
                            )
                        },
                        colors = AssistChipDefaults.assistChipColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        ),
                        shape = RoundedCornerShape(10.dp)
                    )
                }

                // Quick Tag Chips
                val quickTags = listOf("餐饮", "日常", "聚会", "交通", "购物", "人情")
                quickTags.forEach { tagItem ->
                    val isTagActive = tags.contains(tagItem) || note.contains(tagItem)
                    FilterChip(
                        selected = isTagActive,
                        onClick = {
                            if (isTagActive) {
                                tags = tags.replace(tagItem, "").replace(",,", ",").trim(',')
                            } else {
                                tags = if (tags.isBlank()) tagItem else "$tags,$tagItem"
                            }
                        },
                        label = { Text("#$tagItem", fontSize = 11.sp) },
                        shape = RoundedCornerShape(8.dp)
                    )
                }
            }

            // Note Text Field
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                placeholder = { Text("添加备注说明…", fontSize = 13.sp) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp)
                    .height(48.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    unfocusedBorderColor = Color.Transparent,
                    focusedBorderColor = MaterialTheme.colorScheme.primary
                ),
                shape = RoundedCornerShape(10.dp)
            )

            // Numeric Keypad with Save & Continue
            fun buildRecord(): TransactionRecord? {
                val cents = parseAmountCents(inputExpression)
                if (cents <= 0) {
                    Toast.makeText(context, "请输入有效金额", Toast.LENGTH_SHORT).show()
                    return null
                }
                if (currentType == TransactionType.TRANSFER && selectedSourceAccountId == selectedTargetAccountId) {
                    Toast.makeText(context, "转出与转入账户不能相同", Toast.LENGTH_SHORT).show()
                    return null
                }
                return TransactionRecord(
                    id = editingTransaction?.id ?: 0L,
                    type = currentType,
                    amountCents = cents,
                    categoryId = if (currentType == TransactionType.TRANSFER) 0L else selectedCategoryId,
                    sourceAccountId = selectedSourceAccountId,
                    targetAccountId = if (currentType == TransactionType.TRANSFER) selectedTargetAccountId else null,
                    timestamp = selectedTimestamp,
                    note = note.trim(),
                    tags = tags.trim()
                )
            }

            NumericKeypad(
                inputExpression = inputExpression,
                onExpressionChanged = { inputExpression = it },
                isEditing = isEditing,
                onSaveClicked = {
                    val record = buildRecord() ?: return@NumericKeypad
                    if (isEditing && onUpdateTransaction != null) {
                        onUpdateTransaction(record)
                    } else {
                        onSaveTransaction(record)
                    }
                    onDismiss()
                },
                onSaveAnotherClicked = if (!isEditing) {
                    {
                        val record = buildRecord()
                        if (record != null) {
                            onSaveTransaction(record)
                            Toast.makeText(context, "已记一笔", Toast.LENGTH_SHORT).show()
                            inputExpression = "0"
                            note = ""
                        }
                    }
                } else null,
                onDeleteClicked = if (editingTransaction != null && onDeleteTransaction != null) {
                    {
                        onDeleteTransaction(editingTransaction.id)
                        onDismiss()
                    }
                } else null
            )
        }
    }

    // Material 3 Date Picker Dialog
    if (showDatePickerDialog) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = selectedTimestamp
        )
        DatePickerDialog(
            onDismissRequest = { showDatePickerDialog = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let {
                        // Preserve the hour/minute of current time
                        val calOrig = Calendar.getInstance().apply { timeInMillis = System.currentTimeMillis() }
                        val calNew = Calendar.getInstance().apply {
                            timeInMillis = it
                            set(Calendar.HOUR_OF_DAY, calOrig.get(Calendar.HOUR_OF_DAY))
                            set(Calendar.MINUTE, calOrig.get(Calendar.MINUTE))
                        }
                        selectedTimestamp = calNew.timeInMillis
                    }
                    showDatePickerDialog = false
                }) {
                    Text("确定")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePickerDialog = false }) {
                    Text("取消")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    // Account Picker Dialog
    if (showAccountPickerDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showAccountPickerDialog = false },
            title = { Text("选择支付账户") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { acc ->
                        val isSel = acc.id == selectedSourceAccountId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSel) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable {
                                    selectedSourceAccountId = acc.id
                                    showAccountPickerDialog = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(parseColor(acc.colorHex))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = acc.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal
                                ),
                                color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }
}
