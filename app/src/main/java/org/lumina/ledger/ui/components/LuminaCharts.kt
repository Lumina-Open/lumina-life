package org.lumina.ledger.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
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
import java.util.Locale
import kotlin.math.atan2

// ==========================================
// 1. 交互式发光环形占比图 (Donut Chart)
// ==========================================
@Composable
fun LuminaDonutChart(
    breakdowns: List<CategoryBreakdown>,
    totalExpenseCents: Long,
    currencySymbol: String = "¥",
    isMasked: Boolean = false,
    centerTitle: String = "总支出",
    onCategoryDrillDown: ((CategoryBreakdown) -> Unit)? = null,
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

    var selectedIndex by remember(breakdowns) { mutableIntStateOf(-1) }
    val animationProgress = remember { Animatable(0f) }

    LaunchedEffect(breakdowns) {
        selectedIndex = -1
        animationProgress.snapTo(0f)
        animationProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(240.dp)
                .padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(200.dp)
                    .pointerInput(breakdowns) {
                        detectTapGestures { offset ->
                            val center = Offset(size.width / 2f, size.height / 2f)
                            val dx = offset.x - center.x
                            val dy = offset.y - center.y
                            var angle = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
                            if (angle < 0) angle += 360f
                            val adjustedAngle = (angle + 90f) % 360f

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
                val strokeWidth = 30.dp.toPx()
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

                    // 如果被选中，绘制底层柔和外发光晕
                    if (isSelected) {
                        drawArc(
                            color = catColor.copy(alpha = 0.25f),
                            startAngle = startAngle - 2f,
                            sweepAngle = sweepAngle + 4f,
                            useCenter = false,
                            topLeft = topLeft - Offset(4f, 4f),
                            size = Size(chartSize + 8f, chartSize + 8f),
                            style = Stroke(width = selectedStrokeWidth + 8f, cap = StrokeCap.Round)
                        )
                    }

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

            // 中心动态指示文本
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
                        text = String.format(Locale.US, "%.1f%%", item.percentage * 100f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text(
                        text = centerTitle,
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

        // 分类明细排序列
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            for (i in breakdowns.indices) {
                val item = breakdowns[i]
                val isSelected = i == selectedIndex
                val canDrillDown = item.subBreakdowns.isNotEmpty() && onCategoryDrillDown != null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isSelected) MaterialTheme.colorScheme.surfaceVariant
                            else Color.Transparent
                        )
                        .clickable {
                            if (canDrillDown) {
                                onCategoryDrillDown!!(item)
                            } else {
                                selectedIndex = if (selectedIndex == i) -1 else i
                            }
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
                        text = String.format(Locale.US, "%.1f%%", item.percentage * 100f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 10.dp)
                    )
                    AmountText(
                        amountCents = item.totalCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    if (canDrillDown) {
                        Spacer(modifier = Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.ChevronRight,
                            contentDescription = "查看子分类",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

// ==========================================
// 2. 平滑贝塞尔曲线面积趋势图 (Bézier Trend)
// ==========================================
data class TrendDataPoint(
    val label: String,
    val valueCents: Long
)

@Composable
fun LuminaBezierTrendChart(
    points: List<TrendDataPoint>,
    currencySymbol: String = "¥",
    isMasked: Boolean = false,
    lineColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier
) {
    if (points.size < 2) {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(180.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "至少需要两组数据以绘制趋势曲线",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    var touchX by remember { mutableFloatStateOf(-1f) }
    val maxVal = points.maxOfOrNull { it.valueCents } ?: 1L
    val effectiveMax = if (maxVal > 0) maxVal else 10000L

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(170.dp)
                .pointerInput(points) {
                    detectDragGestures(
                        onDragStart = { offset -> touchX = offset.x },
                        onDragEnd = { touchX = -1f },
                        onDragCancel = { touchX = -1f },
                        onDrag = { change, _ ->
                            touchX = change.position.x
                        }
                    )
                }
                .pointerInput(points) {
                    detectTapGestures(
                        onTap = { offset -> touchX = offset.x }
                    )
                }
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val width = size.width
                val height = size.height
                val paddingBottom = 24.dp.toPx()
                val chartHeight = height - paddingBottom
                val stepX = width / (points.size - 1)

                val coordinates = points.mapIndexed { index, pt ->
                    val x = index * stepX
                    val yRatio = (pt.valueCents.toFloat() / effectiveMax.toFloat()).coerceIn(0f, 1f)
                    val y = chartHeight - (yRatio * (chartHeight - 30.dp.toPx())) - 10.dp.toPx()
                    Offset(x, y)
                }

                // 绘制网格辅助虚线
                val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                drawLine(
                    color = Color.Gray.copy(alpha = 0.2f),
                    start = Offset(0f, chartHeight),
                    end = Offset(width, chartHeight),
                    strokeWidth = 1.dp.toPx()
                )
                drawLine(
                    color = Color.Gray.copy(alpha = 0.15f),
                    start = Offset(0f, chartHeight / 2f),
                    end = Offset(width, chartHeight / 2f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = dashEffect
                )

                // 构建光滑的三次贝塞尔曲线路径
                val strokePath = Path().apply {
                    moveTo(coordinates.first().x, coordinates.first().y)
                    for (i in 0 until coordinates.size - 1) {
                        val current = coordinates[i]
                        val next = coordinates[i + 1]
                        val control1 = Offset(current.x + (next.x - current.x) / 2f, current.y)
                        val control2 = Offset(current.x + (next.x - current.x) / 2f, next.y)
                        cubicTo(control1.x, control1.y, control2.x, control2.y, next.x, next.y)
                    }
                }

                // 渐变填充闭合区域
                val fillPath = Path().apply {
                    addPath(strokePath)
                    lineTo(width, chartHeight)
                    lineTo(0f, chartHeight)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            lineColor.copy(alpha = 0.35f),
                            lineColor.copy(alpha = 0.05f),
                            Color.Transparent
                        ),
                        startY = 0f,
                        endY = chartHeight
                    )
                )

                // 绘制平滑曲线主体
                drawPath(
                    path = strokePath,
                    color = lineColor,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )

                // 触控游标与信息浮层
                if (touchX in 0f..width) {
                    val activeIndex = ((touchX / stepX) + 0.5f).toInt().coerceIn(0, points.size - 1)
                    val activePoint = coordinates[activeIndex]

                    // 垂直游标线
                    drawLine(
                        color = lineColor.copy(alpha = 0.7f),
                        start = Offset(activePoint.x, 0f),
                        end = Offset(activePoint.x, chartHeight),
                        strokeWidth = 1.5.dp.toPx(),
                        pathEffect = dashEffect
                    )

                    // 选中小圆点
                    drawCircle(
                        color = Color.White,
                        radius = 6.dp.toPx(),
                        center = activePoint
                    )
                    drawCircle(
                        color = lineColor,
                        radius = 4.dp.toPx(),
                        center = activePoint
                    )
                }
            }
        }

        // X轴底部标签
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            for (p in points) {
                Text(
                    text = p.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

// ==========================================
// 3. 收支双柱对比图 (Dual Bar Chart)
// ==========================================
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

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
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
            Text("收入", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.width(16.dp))
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(LuminaExpense)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("支出", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val barWidth = 12.dp.toPx()
                val groupSpacing = size.width / items.size
                val baseLineY = size.height - 18.dp.toPx()

                drawLine(
                    color = Color.Gray.copy(alpha = 0.2f),
                    start = Offset(0f, baseLineY),
                    end = Offset(size.width, baseLineY),
                    strokeWidth = 1.dp.toPx()
                )

                for (i in items.indices) {
                    val item = items[i]
                    val groupCenterX = i * groupSpacing + groupSpacing / 2f

                    val incomeHeight = (item.incomeCents.toFloat() / effectiveMax) * (baseLineY - 20f)
                    val incomeLeft = groupCenterX - barWidth - 2.dp.toPx()
                    drawRoundRect(
                        color = LuminaIncome,
                        topLeft = Offset(incomeLeft, baseLineY - incomeHeight),
                        size = Size(barWidth, incomeHeight.coerceAtLeast(3f)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                    )

                    val expenseHeight = (item.expenseCents.toFloat() / effectiveMax) * (baseLineY - 20f)
                    val expenseLeft = groupCenterX + 2.dp.toPx()
                    drawRoundRect(
                        color = LuminaExpense,
                        topLeft = Offset(expenseLeft, baseLineY - expenseHeight),
                        size = Size(barWidth, expenseHeight.coerceAtLeast(3f)),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(6f, 6f)
                    )
                }
            }
        }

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

// ==========================================
// 4. 财务健康看板与储蓄率仪表 (Health Scorecard)
// ==========================================
@Composable
fun LuminaHealthScorecard(
    totalIncomeCents: Long,
    totalExpenseCents: Long,
    netBalanceCents: Long,
    currencySymbol: String = "¥",
    isMasked: Boolean = false,
    modifier: Modifier = Modifier
) {
    val savingsRate = if (totalIncomeCents > 0) {
        ((netBalanceCents.toFloat() / totalIncomeCents) * 100).coerceIn(-100f, 100f)
    } else 0f

    val rateColor = when {
        savingsRate >= 30f -> LuminaIncome
        savingsRate >= 10f -> MaterialTheme.colorScheme.primary
        savingsRate >= 0f -> Color(0xFFF59E0B)
        else -> LuminaExpense
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 环形储蓄率仪表
            Box(
                modifier = Modifier.size(76.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(76.dp)) {
                    val stroke = 8.dp.toPx()
                    val arcSize = size.minDimension - stroke
                    val topLeft = Offset(stroke / 2f, stroke / 2f)

                    // 底圈
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )

                    // 进度圈
                    val sweep = (savingsRate / 100f).coerceIn(0f, 1f) * 360f
                    drawArc(
                        color = rateColor,
                        startAngle = -90f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = Size(arcSize, arcSize),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = String.format(Locale.US, "%.0f%%", savingsRate.coerceAtLeast(0f)),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = rateColor
                    )
                    Text(
                        text = "储蓄率",
                        fontSize = 9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "当月净结余",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                AmountText(
                    amountCents = netBalanceCents,
                    currencySymbol = currencySymbol,
                    isMasked = isMasked,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = if (netBalanceCents >= 0) LuminaIncome else LuminaExpense
                )

                Spacer(modifier = Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "收: $currencySymbol${String.format(Locale.US, "%.2f", totalIncomeCents / 100.0)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LuminaIncome
                    )
                    Text(
                        text = "支: $currencySymbol${String.format(Locale.US, "%.2f", totalExpenseCents / 100.0)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = LuminaExpense
                    )
                }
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
