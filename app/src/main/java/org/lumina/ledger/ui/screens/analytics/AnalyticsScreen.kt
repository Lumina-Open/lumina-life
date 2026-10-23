package org.lumina.ledger.ui.screens.analytics

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.components.BarChartItem
import org.lumina.ledger.ui.components.LuminaBarChart
import org.lumina.ledger.ui.components.LuminaDonutChart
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

    val summary by repository.getMonthlySummary(currentYearMonth).collectAsState(initial = null)
    val allTransactions by repository.transactions.collectAsState()

    // 6 Months trend calculation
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
                .padding(horizontal = 16.dp, vertical = 8.dp),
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

        // Cash Flow Overview Card
        if (summary != null) {
            val s = summary!!
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "当月净结余",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AmountText(
                                amountCents = s.netBalanceCents,
                                currencySymbol = currencySymbol,
                                isMasked = isMasked,
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (s.netBalanceCents >= 0) LuminaIncome else LuminaExpense
                            )
                        }
                        // Savings rate
                        val savingsRate = if (s.totalIncomeCents > 0) {
                            ((s.netBalanceCents.toFloat() / s.totalIncomeCents) * 100).coerceAtLeast(0f)
                        } else 0f
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "储蓄率",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = String.format(Locale.US, "%.1f%%", savingsRate),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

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
                                amountCents = s.totalIncomeCents,
                                currencySymbol = currencySymbol,
                                isMasked = isMasked,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LuminaIncome
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "总支出",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            AmountText(
                                amountCents = s.totalExpenseCents,
                                currencySymbol = currencySymbol,
                                isMasked = isMasked,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = LuminaExpense
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Donut Chart Card (Expense Breakdown)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "支出分类占比",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    LuminaDonutChart(
                        breakdowns = s.categoryBreakdowns,
                        totalExpenseCents = s.totalExpenseCents,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // 6-Month Trend Bar Chart Card
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = "近半年收支走势",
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
