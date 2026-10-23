package org.lumina.ledger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.model.CategoryBreakdown
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import kotlin.math.atan2

@Composable
fun LuminaDonutChart(
    breakdowns: List<CategoryBreakdown>,
    totalExpenseCents: Long,
    currencySymbol: String = "¥",
    isMasked: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (breakdowns.isEmpty() || totalExpenseCents == 0L) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(200.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "暂无支出数据",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var selectedIndex by remember { mutableIntStateOf(-1) }
    val animationProgress = remember { Animatable(0f) }

    LaunchedEffect(breakdowns) {
        animationProgress.snapTo(0f)
        animationProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 800, easing = FastOutSlowInEasing)
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(220.dp)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(190.dp)
                    .pointerInput(breakdowns) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (angle < 0) angle += 360f
                            // Adjust start angle: starts from top (-90 degrees)
                            var adjustedAngle = (angle + 90f) % 360f

                            var currentStart = 0f
                            var tappedIdx = -1
                            for (i in breakdowns.indices) {
                                val sweep = breakdowns[i].percentage * 360f
                                if (adjustedAngle >= currentStart && adjustedAngle <= currentStart + sweep) {
                                    tappedIdx = i
                                    break
                                }
                                currentStart += sweep
                            }
                            selectedIndex = if (selectedIndex == tappedIdx) -1 else tappedIdx
                        }
                    }
            ) {
                val strokeWidth = 32.dp.toPx()
                val selectedStrokeWidth = 38.dp.toPx()
                val chartSize = size.minDimension - selectedStrokeWidth
                val topLeft = Offset(
                    (size.width - chartSize) / 2f,
                    (size.height - chartSize) / 2f
                )

                var startAngle = -90f
                for (i in breakdowns.indices) {
                    val item = breakdowns[i]
                    val sweepAngle = item.percentage * 360f * animationProgress.value
                    val isSelected = i == selectedIndex
                    val catColor = parseColor(item.category.colorHex)

                    drawArc(
                        color = catColor,
                        startAngle = startAngle,
                        sweepAngle = sweepAngle,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(chartSize, chartSize),
                        style = Stroke(
                            width = if (isSelected) selectedStrokeWidth else strokeWidth,
                            cap = StrokeCap.Round
                        )
                    )
                    startAngle += sweepAngle
                }
            }

            // Center Label
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (selectedIndex in breakdowns.indices) {
                    val item = breakdowns[selectedIndex]
                    Text(
                        text = item.category.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amountCents = item.totalCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f%%", item.percentage * 100f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = "总支出",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amountCents = totalExpenseCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }

        // Category Legend
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (i in breakdowns.indices) {
                val item = breakdowns[i]
                val isSelected = i == selectedIndex
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.surfaceVariant
                            else Color.Transparent
                        )
                        .clickable {
                            selectedIndex = if (selectedIndex == i) -1 else i
                        }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(parseColor(item.category.colorHex))
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = item.category.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = String.format(java.util.Locale.US, "%.1f%%", item.percentage * 100f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    AmountText(
                        amountCents = item.totalCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                }
            }
        }
    }
}

data class BarChartItem(
    val label: String,
    val incomeCents: Long,
    val expenseCents: Long
)

@Composable
fun LuminaBarChart(
    items: List<BarChartItem>,
    currencySymbol: String = "¥",
    isMasked: Boolean = false,
    modifier: Modifier = Modifier
) {
    if (items.isEmpty()) return

    val maxAmount = items.maxOfOrNull { maxOf(it.incomeCents, it.expenseCents) } ?: 0L
    val effectiveMax = if (maxAmount > 0) maxAmount else 10000L

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        // Legend
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(LuminaIncome)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "收入",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(LuminaExpense)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "支出",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Bars Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(160.dp)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val barWidth = 14.dp.toPx()
                val groupSpacing = size.width / items.size
                val baseLineY = size.height - 20.dp.toPx()

                // Draw baseline
                drawLine(
                    color = Color.Gray.copy(alpha = 0.2f),
                    start = Offset(0f, baseLineY),
                    end = Offset(size.width, baseLineY),
                    strokeWidth = 1.dp.toPx()
                )

                for (i in items.indices) {
                    val item = items[i]
                    val groupCenterX = i * groupSpacing + groupSpacing / 2f

                    // Income bar (green)
                    val incomeHeight = (item.incomeCents.toFloat() / effectiveMax) * (baseLineY - 20f)
                    val incomeLeft = groupCenterX - barWidth - 2.dp.toPx()
                    drawRoundRect(
                        color = LuminaIncome,
                        topLeft = Offset(incomeLeft, baseLineY - incomeHeight),
                        size = Size(barWidth, incomeHeight.coerceAtLeast(4f)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                    )

                    // Expense bar (red)
                    val expenseHeight = (item.expenseCents.toFloat() / effectiveMax) * (baseLineY - 20f)
                    val expenseLeft = groupCenterX + 2.dp.toPx()
                    drawRoundRect(
                        color = LuminaExpense,
                        topLeft = Offset(expenseLeft, baseLineY - expenseHeight),
                        size = Size(barWidth, expenseHeight.coerceAtLeast(4f)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                    )
                }
            }
        }

        // Labels under bars
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            for (item in items) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

fun parseColor(hex: String): Color {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color(0xFF0284C7)
    }
}
