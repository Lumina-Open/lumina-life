package org.lumina.ledger.ui.screens.mortgage

import android.widget.Toast
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import org.lumina.ledger.core.calculator.MortgageCalculator
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.model.DebtItem
import org.lumina.ledger.model.DebtType
import org.lumina.ledger.model.MortgageLoanType
import org.lumina.ledger.model.MortgageRepaymentMethod
import org.lumina.ledger.ui.components.AmountText
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MortgageCalculatorScreen(
    repository: LedgerRepository,
    currencySymbol: String = "¥",
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current

    var loanType by remember { mutableStateOf(MortgageLoanType.COMMERCIAL) }
    var repaymentMethod by remember { mutableStateOf(MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST) }

    // Commercial inputs
    var commercialAmountWanStr by remember { mutableStateOf("100") } // 100万元
    var commercialRateStr by remember { mutableStateOf("3.5") }     // 3.5%

    // Provident inputs
    var providentAmountWanStr by remember { mutableStateOf("50") }   // 50万元
    var providentRateStr by remember { mutableStateOf("2.85") }     // 2.85%

    var termYears by remember { mutableIntStateOf(30) }              // 30年

    var showSchedule by remember { mutableStateOf(false) }

    // Dynamic Calculation
    val calculationResult by remember(
        loanType, repaymentMethod,
        commercialAmountWanStr, commercialRateStr,
        providentAmountWanStr, providentRateStr,
        termYears
    ) {
        derivedStateOf {
            val cAmountWan = commercialAmountWanStr.toDoubleOrNull() ?: 0.0
            val cPrincipalCents = Math.round(cAmountWan * 10000.0 * 100.0)
            val cRate = commercialRateStr.toDoubleOrNull() ?: 0.0

            val pAmountWan = providentAmountWanStr.toDoubleOrNull() ?: 0.0
            val pPrincipalCents = Math.round(pAmountWan * 10000.0 * 100.0)
            val pRate = providentRateStr.toDoubleOrNull() ?: 0.0

            when (loanType) {
                MortgageLoanType.COMMERCIAL -> {
                    MortgageCalculator.calculateSingle(
                        principalCents = cPrincipalCents,
                        annualRatePercent = cRate,
                        years = termYears,
                        method = repaymentMethod,
                        loanType = MortgageLoanType.COMMERCIAL
                    )
                }
                MortgageLoanType.PROVIDENT_FUND -> {
                    MortgageCalculator.calculateSingle(
                        principalCents = pPrincipalCents,
                        annualRatePercent = pRate,
                        years = termYears,
                        method = repaymentMethod,
                        loanType = MortgageLoanType.PROVIDENT_FUND
                    )
                }
                MortgageLoanType.COMBINED -> {
                    MortgageCalculator.calculateCombined(
                        commercialPrincipalCents = cPrincipalCents,
                        commercialRatePercent = cRate,
                        providentPrincipalCents = pPrincipalCents,
                        providentRatePercent = pRate,
                        years = termYears,
                        method = repaymentMethod
                    )
                }
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "专业房贷计算器",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onSurface,
                    navigationIconContentColor = MaterialTheme.colorScheme.onSurface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Loan Type Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val types = listOf(
                    MortgageLoanType.COMMERCIAL to "商业贷款",
                    MortgageLoanType.PROVIDENT_FUND to "公积金贷款",
                    MortgageLoanType.COMBINED to "组合贷款"
                )
                types.forEach { (type, label) ->
                    val isSel = loanType == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { loanType = type }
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

            // Repayment Method Tabs
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val methods = listOf(
                    MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST to "等额本息 (每月月供固定)",
                    MortgageRepaymentMethod.EQUAL_PRINCIPAL to "等额本金 (月供逐月递减)"
                )
                methods.forEach { (method, label) ->
                    val isSel = repaymentMethod == method
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                            .clickable { repaymentMethod = method }
                            .padding(vertical = 8.dp),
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

            // Input Parameters Card
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (loanType == MortgageLoanType.COMMERCIAL || loanType == MortgageLoanType.COMBINED) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = commercialAmountWanStr,
                                onValueChange = { commercialAmountWanStr = it },
                                label = { Text(if (loanType == MortgageLoanType.COMBINED) "商贷本金 (万元)" else "贷款本金 (万元)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = commercialRateStr,
                                onValueChange = { commercialRateStr = it },
                                label = { Text("商贷年利率 (%)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }

                    if (loanType == MortgageLoanType.PROVIDENT_FUND || loanType == MortgageLoanType.COMBINED) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = providentAmountWanStr,
                                onValueChange = { providentAmountWanStr = it },
                                label = { Text(if (loanType == MortgageLoanType.COMBINED) "公积金本金 (万元)" else "贷款本金 (万元)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            OutlinedTextField(
                                value = providentRateStr,
                                onValueChange = { providentRateStr = it },
                                label = { Text("公积金利率 (%)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                        }
                    }

                    // Term Selector (Years)
                    Text("按揭贷款年限", style = MaterialTheme.typography.labelSmall)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val terms = listOf(10, 15, 20, 25, 30)
                        terms.forEach { y ->
                            val isSel = termYears == y
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSel) MaterialTheme.colorScheme.primaryContainer
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable { termYears = y }
                                    .padding(vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${y}年",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSel) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }

            // Results Overview Card
            val res = calculationResult
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = if (repaymentMethod == MortgageRepaymentMethod.EQUAL_PRINCIPAL_AND_INTEREST) "每月应还月供" else "首月还款额 (递减)",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    AmountText(
                        amountCents = res.firstMonthPaymentCents,
                        currencySymbol = currencySymbol,
                        style = MaterialTheme.typography.displayLarge.copy(fontSize = 32.sp),
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (repaymentMethod == MortgageRepaymentMethod.EQUAL_PRINCIPAL) {
                        Text(
                            text = "每月递减约 $currencySymbol${String.format(Locale.US, "%.2f", res.monthlyDecreaseCents / 100.0)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = LuminaIncome,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("还款总额", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AmountText(
                                amountCents = res.totalRepaymentCents,
                                currencySymbol = currencySymbol,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Column {
                            Text("贷款总本金", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AmountText(
                                amountCents = res.totalPrincipalCents,
                                currencySymbol = currencySymbol,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("支付总利息", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AmountText(
                                amountCents = res.totalInterestCents,
                                currencySymbol = currencySymbol,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LuminaExpense
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Action: Save to Debts
                    Button(
                        onClick = {
                            if (res.totalPrincipalCents <= 0) {
                                Toast.makeText(context, "请输入有效贷款金额", Toast.LENGTH_SHORT).show()
                                return@Button
                            }
                            val debt = DebtItem(
                                name = when (loanType) {
                                    MortgageLoanType.COMMERCIAL -> "商业房贷 (${termYears}年)"
                                    MortgageLoanType.PROVIDENT_FUND -> "公积金房贷 (${termYears}年)"
                                    MortgageLoanType.COMBINED -> "组合房贷 (${termYears}年)"
                                },
                                type = DebtType.MORTGAGE,
                                totalPrincipalCents = res.totalPrincipalCents,
                                remainingPrincipalCents = res.totalPrincipalCents,
                                interestRatePercent = if (loanType == MortgageLoanType.COMMERCIAL) {
                                    commercialRateStr.toDoubleOrNull() ?: 3.5
                                } else if (loanType == MortgageLoanType.PROVIDENT_FUND) {
                                    providentRateStr.toDoubleOrNull() ?: 2.85
                                } else 3.2,
                                monthlyPaymentCents = res.firstMonthPaymentCents,
                                dueDayOfMonth = 10,
                                totalPeriods = res.totalMonths,
                                remainingPeriods = res.totalMonths,
                                note = "来自房贷计算器测算存入"
                            )
                            repository.addDebt(debt)
                            Toast.makeText(context, "已成功一键存入负债管理！可在账户页查看", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("一键存入负债管理追踪")
                    }
                }
            }

            // Toggle Amortization Schedule
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { showSchedule = !showSchedule }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "查看逐月还款明细计划表 (${res.schedule.size} 期)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Icon(
                    imageVector = if (showSchedule) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            if (showSchedule && res.schedule.isNotEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("期数", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(42.dp))
                            Text("月供", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            Text("本金", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            Text("利息", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            Text("剩余本金", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1.2f))
                        }

                        // Display first 60 months or full
                        res.schedule.take(120).forEach { m ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${m.period}期", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(42.dp))
                                Text("$currencySymbol${m.paymentCents / 100}", fontSize = 11.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                Text("$currencySymbol${m.principalCents / 100}", fontSize = 11.sp, color = LuminaIncome, modifier = Modifier.weight(1f))
                                Text("$currencySymbol${m.interestCents / 100}", fontSize = 11.sp, color = LuminaExpense, modifier = Modifier.weight(1f))
                                Text("$currencySymbol${m.remainingPrincipalCents / 100}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1.2f))
                            }
                        }
                        if (res.schedule.size > 120) {
                            Text(
                                text = "… 其余 ${res.schedule.size - 120} 期已按银行基准摊还",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
