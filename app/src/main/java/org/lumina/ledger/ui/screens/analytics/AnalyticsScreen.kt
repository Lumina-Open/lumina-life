package org.lumina.ledger.ui.screens.analytics

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.BarChartItem
import org.lumina.ledger.ui.components.LuminaBarChart
import org.lumina.ledger.ui.components.LuminaBezierTrendChart
import org.lumina.ledger.ui.components.LuminaDonutChart
import org.lumina.ledger.ui.components.LuminaHealthScorecard
import org.lumina.ledger.ui.components.TrendDataPoint
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun AnalyticsScreen(
    repository: LedgerRepository,
    currencySymbol: String,
    isMasked: Boolean,
    modifier: Modifier = Modifier
) {
    val cal = remember { Calendar.getInstance() }
    var currentYearMonth by remember {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        mutableStateOf(sdf.format(Date()))
    }

    var selectedViewIndex by remember { mutableIntStateOf(0) } // 0: 综合看板, 1: 分类占比, 2: 趋势曲线
    var drillDownParentId by remember(currentYearMonth, selectedViewIndex) { mutableStateOf<Long?>(null) }

    val summary by repository.getMonthlySummary(currentYearMonth).collectAsState(initial = null)
    val allTransactions by repository.transactions.collectAsState()

    // 计算上个月同期支出以得出环比数据 (MoM)
    val prevMonthSummary by remember(currentYearMonth) {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val tempCal = Calendar.getInstance()
        try {
            tempCal.time = sdf.parse(currentYearMonth) ?: Date()
            tempCal.add(Calendar.MONTH, -1)
            val prevKey = sdf.format(tempCal.time)
            repository.getMonthlySummary(prevKey)
        } catch (_: Exception) {
            repository.getMonthlySummary(currentYearMonth)
        }
    }.collectAsState(initial = null)

    // 6 个月收支走势数据
    val barChartItems = remember(allTransactions, currentYearMonth) {
        val sdfMonth = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val sdfDisplay = SimpleDateFormat("M月", Locale.getDefault())
        val result = mutableListOf<BarChartItem>()
        val tempCal = Calendar.getInstance()

        for (i in 5 downTo 0) {
            tempCal.time = Date()
            tempCal.add(Calendar.MONTH, -i)
            val monthKey = sdfMonth.format(tempCal.time)
            val displayLabel = sdfDisplay.format(tempCal.time)

            var inc = 0L
            var exp = 0L
            for (tx in allTransactions) {
                if (sdfMonth.format(Date(tx.timestamp)) == monthKey) {
                    if (tx.type == TransactionType.INCOME) inc += tx.amountCents
                    if (tx.type == TransactionType.EXPENSE) exp += tx.amountCents
                }
            }
            result.add(BarChartItem(displayLabel, inc, exp))
        }
        result
    }

    // 当月每日累计现金流趋势折线点 (Bézier points)
    val trendPoints = remember(allTransactions, currentYearMonth) {
        val sdfMonth = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        val sdfDay = SimpleDateFormat("d号", Locale.getDefault())
        val currentTxs = allTransactions.filter { sdfMonth.format(Date(it.timestamp)) == currentYearMonth }
            .sortedBy { it.timestamp }

        if (currentTxs.isEmpty()) {
            listOf(TrendDataPoint("1号", 0L), TrendDataPoint("15号", 0L), TrendDataPoint("30号", 0L))
        } else {
            val dailyMap = mutableMapOf<String, Long>()
            for (tx in currentTxs) {
                val d = sdfDay.format(Date(tx.timestamp))
                if (tx.type == TransactionType.EXPENSE) {
                    dailyMap[d] = (dailyMap[d] ?: 0L) + tx.amountCents
                }
            }
            if (dailyMap.size < 2) {
                listOf(TrendDataPoint("月初", 0L), TrendDataPoint("当前", currentTxs.sumOf { it.amountCents }))
            } else {
                dailyMap.map { (day, amt) -> TrendDataPoint(day, amt) }
            }
        }
    }

    fun shiftMonth(delta: Int) {
        val sdf = SimpleDateFormat("yyyy-MM", Locale.getDefault())
        try {
            val d = sdf.parse(currentYearMonth) ?: Date()
            cal.time = d
            cal.add(Calendar.MONTH, delta)
            currentYearMonth = sdf.format(cal.time)
        } catch (_: Exception) {}
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp)
    ) {
        // Month Selector Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { shiftMonth(-1) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Previous Month",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = currentYearMonth,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            IconButton(onClick = { shiftMonth(1) }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = "Next Month",
                    tint = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // View Segmented Switcher
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val views = listOf("综合看板", "分类占比", "平滑走势")
            views.forEachIndexed { idx, label ->
                val isSel = selectedViewIndex == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { selectedViewIndex = idx }
                        .padding(vertical = 7.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        fontSize = 12.sp,
                        fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                        color = if (isSel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (summary != null) {
            val s = summary!!
            when (selectedViewIndex) {
                0 -> {
                    // 1. 综合财务健康看板
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        LuminaHealthScorecard(
                            totalIncomeCents = s.totalIncomeCents,
                            totalExpenseCents = s.totalExpenseCents,
                            netBalanceCents = s.netBalanceCents,
                            currencySymbol = currencySymbol,
                            isMasked = isMasked
                        )

                        // 环比与日均开支指标卡
                        val prevExp = prevMonthSummary?.totalExpenseCents ?: 0L
                        val momDiff = s.totalExpenseCents - prevExp
                        val momPercent = if (prevExp > 0) {
                            (momDiff.toFloat() / prevExp.toFloat()) * 100f
                        } else 0f

                        val daysInMonth = 30
                        val dailyAvgCents = s.totalExpenseCents / daysInMonth

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("环比上月支出", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (momDiff >= 0) Icons.AutoMirrored.Filled.TrendingUp else Icons.AutoMirrored.Filled.TrendingDown,
                                            contentDescription = null,
                                            tint = if (momDiff >= 0) LuminaExpense else LuminaIncome,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (prevExp == 0L) "--" else String.format(Locale.US, "%+.1f%%", momPercent),
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                            color = if (momDiff >= 0) LuminaExpense else LuminaIncome
                                        )
                                    }
                                }
                            }

                            Card(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text("预估日均支出", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    AmountText(
                                        amountCents = dailyAvgCents,
                                        currencySymbol = currencySymbol,
                                        isMasked = isMasked,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                                    )
                                }
                            }
                        }

                        // 半年收支对比柱状图卡片
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = "近半年收支走势对比",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LuminaBarChart(
                                    items = barChartItems,
                                    currencySymbol = currencySymbol,
                                    isMasked = isMasked
                                )
                            }
                        }
                    }
                }
                1 -> {
                    // 2. 发光环形分类占比 (一级分类汇总 + 点击下钻二级分类)
                    val activeParent = drillDownParentId?.let { pid ->
                        s.categoryBreakdowns.find { it.category.id == pid && it.subBreakdowns.isNotEmpty() }
                    }
                    val hasAnySubcategories = s.categoryBreakdowns.any { it.subBreakdowns.isNotEmpty() }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            AnimatedContent(
                                targetState = activeParent,
                                transitionSpec = {
                                    if (targetState != null) {
                                        (slideInHorizontally(tween(240)) { it / 4 } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(tween(200)) { -it / 4 } + fadeOut(tween(180)))
                                    } else {
                                        (slideInHorizontally(tween(240)) { -it / 4 } + fadeIn(tween(220))) togetherWith
                                            (slideOutHorizontally(tween(200)) { it / 4 } + fadeOut(tween(180)))
                                    }
                                },
                                label = "CategoryBreakdownLevelTransition"
                            ) { parentBreakdown ->
                                Column {
                                    if (parentBreakdown == null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "一级分类支出占比",
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            if (hasAnySubcategories) {
                                                Text(
                                                    text = "点击含子项查看细分",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        LuminaDonutChart(
                                            breakdowns = s.categoryBreakdowns,
                                            totalExpenseCents = s.totalExpenseCents,
                                            currencySymbol = currencySymbol,
                                            isMasked = isMasked,
                                            centerTitle = "总支出",
                                            onCategoryDrillDown = { clicked ->
                                                if (clicked.subBreakdowns.isNotEmpty()) {
                                                    drillDownParentId = clicked.category.id
                                                }
                                            }
                                        )
                                    } else {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${parentBreakdown.category.name} · 二级分类",
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "占本月总支出 ${String.format(Locale.US, "%.1f%%", parentBreakdown.percentage * 100f)}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            TextButton(onClick = { drillDownParentId = null }) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                                    contentDescription = "返回一级分类",
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("返回一级", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        LuminaDonutChart(
                                            breakdowns = parentBreakdown.subBreakdowns,
                                            totalExpenseCents = parentBreakdown.totalCents,
                                            currencySymbol = currencySymbol,
                                            isMasked = isMasked,
                                            centerTitle = parentBreakdown.category.name,
                                            onCategoryDrillDown = null
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    // 3. 贝塞尔曲线平滑走势
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "支出趋势贝塞尔曲线 (可触控游标滑动)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            LuminaBezierTrendChart(
                                points = trendPoints,
                                currencySymbol = currencySymbol,
                                isMasked = isMasked
                            )
                        }
                    }
                }
            }
        }
    }
}
