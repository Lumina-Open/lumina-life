package org.lumina.ledger.ui.screens.ledger

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.abs
import org.lumina.ledger.model.AccountItem
import org.lumina.ledger.model.CategoryItem
import org.lumina.ledger.model.TransactionRecord
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.model.formatCategoryDisplayName
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.getCategoryIcon
import org.lumina.ledger.ui.components.parseColor
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun LedgerCalendarView(
    currentYearMonth: String, // "yyyy-MM"
    transactions: List<TransactionRecord>,
    categoriesMap: Map<Long, CategoryItem>,
    accountsMap: Map<Long, AccountItem>,
    currencySymbol: String,
    isMasked: Boolean,
    onTransactionClick: (TransactionRecord) -> Unit,
    onQuickAdd: () -> Unit,
    onShiftMonth: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val yearMonth = remember(currentYearMonth) {
        try {
            YearMonth.parse(currentYearMonth)
        } catch (_: Exception) {
            YearMonth.now(zoneId)
        }
    }

    val daysInMonth = remember(yearMonth) {
        yearMonth.lengthOfMonth()
    }

    // DayOfWeek.value: Monday = 1 .. Sunday = 7 -> Monday = 0 .. Sunday = 6
    val firstDayOfWeek = remember(yearMonth) {
        yearMonth.atDay(1).dayOfWeek.value - 1
    }

    val todayStr = remember(zoneId) { LocalDate.now(zoneId).format(DateTimeFormatter.ISO_LOCAL_DATE) }
    var selectedDateStr by remember(currentYearMonth) {
        val currentPrefix = YearMonth.now(zoneId).toString()
        if (currentYearMonth == currentPrefix) {
            mutableStateOf(todayStr)
        } else {
            mutableStateOf("$currentYearMonth-01")
        }
    }

    // Aggregate transactions by date string
    val txMap = remember(transactions, zoneId) {
        transactions.groupBy {
            Instant.ofEpochMilli(it.timestamp).atZone(zoneId).toLocalDate().format(DateTimeFormatter.ISO_LOCAL_DATE)
        }
    }

    val selectedDayTransactions = remember(selectedDateStr, txMap) {
        txMap[selectedDateStr] ?: emptyList()
    }

    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    val maxDragPx = with(LocalDensity.current) { 88.dp.toPx() }
    val currentOnShiftMonth by rememberUpdatedState(onShiftMonth)
    val coroutineScope = rememberCoroutineScope()
    val dragOffset = remember(currentYearMonth) { Animatable(0f) }
    var totalDragX by remember { mutableFloatStateOf(0f) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                translationX = dragOffset.value
                alpha = 1f - (abs(dragOffset.value) / (maxDragPx * 3f)).coerceIn(0f, 0.25f)
            }
            .pointerInput(currentYearMonth) {
                detectHorizontalDragGestures(
                    onDragStart = { totalDragX = 0f },
                    onDragCancel = {
                        totalDragX = 0f
                        coroutineScope.launch {
                            dragOffset.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                            )
                        }
                    },
                    onHorizontalDrag = { _, dragAmount ->
                        totalDragX += dragAmount
                        val damped = (totalDragX * 0.45f).coerceIn(-maxDragPx, maxDragPx)
                        coroutineScope.launch {
                            dragOffset.snapTo(damped)
                        }
                    },
                    onDragEnd = {
                        val delta = when {
                            totalDragX <= -swipeThresholdPx -> 1
                            totalDragX >= swipeThresholdPx -> -1
                            else -> 0
                        }
                        totalDragX = 0f
                        if (delta != 0) {
                            currentOnShiftMonth(delta)
                        } else {
                            coroutineScope.launch {
                                dragOffset.animateTo(
                                    targetValue = 0f,
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                )
                            }
                        }
                    }
                )
            },
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Calendar Grid Card
        item(key = "calendar_grid") {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    // Day of Week Header: 一 二 三 四 五 六 日
                    Row(modifier = Modifier.fillMaxWidth()) {
                        val weekDays = listOf("一", "二", "三", "四", "五", "六", "日")
                        weekDays.forEach { w ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(vertical = 4.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = w,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Days Grid: 7 columns, dynamic rows
                    val totalCells = firstDayOfWeek + daysInMonth
                    val totalRows = (totalCells + 6) / 7

                    for (rowIndex in 0 until totalRows) {
                        Row(modifier = Modifier.fillMaxWidth()) {
                            for (colIndex in 0 until 7) {
                                val cellIndex = rowIndex * 7 + colIndex
                                val dayNumber = cellIndex - firstDayOfWeek + 1

                                if (dayNumber in 1..daysInMonth) {
                                    val dayDateStr = String.format(Locale.US, "%s-%02d", currentYearMonth, dayNumber)
                                    val isSelected = dayDateStr == selectedDateStr
                                    val isToday = dayDateStr == todayStr
                                    val dayTxs = txMap[dayDateStr] ?: emptyList()
                                    val dayExpense = dayTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }

                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(0.95f)
                                            .padding(1.5.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                                else Color.Transparent
                                            )
                                            .border(
                                                width = if (isToday && !isSelected) 1.dp else 0.dp,
                                                color = if (isToday && !isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                                shape = RoundedCornerShape(8.dp)
                                            )
                                            .clickable { selectedDateStr = dayDateStr },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Column(
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = dayNumber.toString(),
                                                fontSize = 13.sp,
                                                lineHeight = 15.sp,
                                                fontWeight = if (isSelected || isToday) FontWeight.Bold else FontWeight.Normal,
                                                color = if (isSelected) MaterialTheme.colorScheme.onPrimaryContainer
                                                else MaterialTheme.colorScheme.onSurface
                                            )

                                            if (dayExpense > 0) {
                                                Text(
                                                    text = if (dayExpense >= 100000) {
                                                        "${dayExpense / 100000}k"
                                                    } else {
                                                        "${dayExpense / 100}"
                                                    },
                                                    fontSize = 9.sp,
                                                    lineHeight = 11.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = LuminaExpense,
                                                    maxLines = 1
                                                )
                                            } else if (dayTxs.any { it.type == TransactionType.INCOME }) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(4.dp)
                                                        .clip(CircleShape)
                                                        .background(LuminaIncome)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Selected Day Ledger Header
        item(key = "selected_day_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$selectedDateStr 账单",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                val dayTotalExpense = selectedDayTransactions.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
                val dayTotalIncome = selectedDayTransactions.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (dayTotalIncome > 0) {
                        Text(
                            text = "收 +$currencySymbol${String.format(Locale.US, "%.2f", dayTotalIncome / 100.0)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LuminaIncome
                        )
                    }
                    if (dayTotalExpense > 0) {
                        Text(
                            text = "支 -$currencySymbol${String.format(Locale.US, "%.2f", dayTotalExpense / 100.0)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LuminaExpense
                        )
                    }
                }
            }
        }

        // Selected Day Transactions Feed
        if (selectedDayTransactions.isEmpty()) {
            item(key = "empty_day") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "该日暂无账单记录",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = onQuickAdd) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("记一笔")
                        }
                    }
                }
            }
        } else {
            items(selectedDayTransactions, key = { it.id }) { tx ->
                val cat = categoriesMap[tx.categoryId]
                val catColor = cat?.let { parseColor(it.colorHex) } ?: MaterialTheme.colorScheme.primary
                val srcAcc = accountsMap[tx.sourceAccountId]
                val tgtAcc = tx.targetAccountId?.let { accountsMap[it] }

                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onTransactionClick(tx) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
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
}
