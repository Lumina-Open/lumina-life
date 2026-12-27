package org.lumina.ledger.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.os.Environment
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import kotlinx.coroutines.launch
import org.lumina.ledger.data.preferences.AppPreferences
import org.lumina.ledger.data.preferences.AppThemeMode
import org.lumina.ledger.data.repository.LedgerRepository
import org.lumina.ledger.ui.components.parseAmountCents
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    preferences: AppPreferences,
    repository: LedgerRepository,
    onOpenMortgageCalculator: () -> Unit = {},
    onOpenRecurringTransactions: () -> Unit = {},
    onOpenCategoryManager: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val currentTheme by preferences.themeModeFlow.collectAsState()
    val currencyCode by preferences.currencyCodeFlow.collectAsState()
    val isBiometricEnabled by preferences.biometricEnabledFlow.collectAsState()
    val isMaskBalance by preferences.maskBalanceFlow.collectAsState()
    val monthlyBudgetCents by preferences.monthlyBudgetCentsFlow.collectAsState()
    val quickEntryOnLaunch by preferences.quickEntryOnLaunchFlow.collectAsState()
    val recurringRules by repository.recurringTransactions.collectAsState()
    val activeRecurringCount = remember(recurringRules) { recurringRules.count { it.isEnabled } }
    val allCategories by repository.categories.collectAsState()
    val primaryCatCount = remember(allCategories) { allCategories.count { it.parentId == null } }
    val subCatCount = remember(allCategories) { allCategories.count { it.parentId != null } }

    val (appVersionName, appVersionCode) = remember(context) {
        try {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pInfo.versionName ?: "1.1.0"
            val vCode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            vName to vCode
        } catch (_: Exception) {
            "1.1.0" to 6L
        }
    }

    var showThemeDialog by remember { mutableStateOf(false) }
    var showCurrencyDialog by remember { mutableStateOf(false) }
    var showBudgetDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Appearance
        SettingsSection(title = "外观与个性化") {
            SettingsClickItem(
                icon = Icons.Default.Palette,
                title = "主题外观",
                subtitle = when (currentTheme) {
                    AppThemeMode.SLATE -> "Slate 石板灰 (柔和深色)"
                    AppThemeMode.AMOLED -> "AMOLED 纯黑 (极致省电)"
                    AppThemeMode.LIGHT -> "明亮浅色"
                    AppThemeMode.SYSTEM -> "跟随系统设置"
                },
                onClick = { showThemeDialog = true }
            )
            SettingsClickItem(
                icon = Icons.Default.Payments,
                title = "主货币符号",
                subtitle = "$currencyCode (${preferences.getCurrencySymbol()})",
                onClick = { showCurrencyDialog = true }
            )
        }

        // Bookkeeping Habits & Budget
        SettingsSection(title = "记账习惯与预算") {
            SettingsClickItem(
                icon = Icons.Default.Tune,
                title = "月度支出预算",
                subtitle = if (monthlyBudgetCents > 0) {
                    "${preferences.getCurrencySymbol()}${String.format(Locale.US, "%.2f", monthlyBudgetCents / 100.0)} / 月"
                } else {
                    "未设置 (点击配置消费上限与超支提醒)"
                },
                onClick = { showBudgetDialog = true }
            )
            SettingsSwitchItem(
                icon = Icons.Default.FlashOn,
                title = "启动即打开记账",
                subtitle = "冷启动应用时直接弹出极速记账面板",
                checked = quickEntryOnLaunch,
                onCheckedChange = { preferences.setQuickEntryOnLaunch(it) }
            )
            SettingsClickItem(
                icon = Icons.Default.EventRepeat,
                title = "周期账",
                subtitle = if (activeRecurringCount > 0) {
                    "已启用 $activeRecurringCount 项，支持按日/月/年自动入账"
                } else {
                    "未设置 (按日/月/年自动记账，支持设置起止日期)"
                },
                onClick = onOpenRecurringTransactions
            )
            SettingsClickItem(
                icon = Icons.Default.Category,
                title = "账目分类管理",
                subtitle = "一级分类 $primaryCatCount 个 · 二级分类 $subCatCount 个 (支持自定义)",
                onClick = onOpenCategoryManager
            )
        }

        // Financial Tools
        SettingsSection(title = "金融计算工具") {
            SettingsClickItem(
                icon = Icons.Default.Calculate,
                title = "专业房贷与贷款计算器",
                subtitle = "商贷/公积金/组合贷款、等额本息/本金测算及还款计划表",
                onClick = onOpenMortgageCalculator
            )
        }

        // Privacy & Security
        SettingsSection(title = "隐私与安全") {
            SettingsSwitchItem(
                icon = Icons.Default.Fingerprint,
                title = "生物识别安全锁",
                subtitle = "启动应用时进行指纹或面部识别验证",
                checked = isBiometricEnabled,
                onCheckedChange = { preferences.setBiometricEnabled(it) }
            )
            SettingsSwitchItem(
                icon = Icons.Default.Visibility,
                title = "金额遮蔽打码",
                subtitle = "隐藏主界面与统计中的敏感具体金额",
                checked = isMaskBalance,
                onCheckedChange = { preferences.setMaskBalanceEnabled(it) }
            )
        }

        // Data Management
        SettingsSection(title = "数据备份与导出 (100% 本地)") {
            SettingsClickItem(
                icon = Icons.Default.Storage,
                title = "导出流水为 CSV",
                subtitle = "导出为 Excel/Numbers 兼容表格至本地存储",
                onClick = {
                    scope.launch {
                        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                        val timeStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                        val file = File(downloadsDir, "lumina_ledger_$timeStr.csv")
                        val result = repository.exportToCsv(file)
                        result.onSuccess { count ->
                            Toast.makeText(context, "已导出 $count 笔明细至: ${file.name}", Toast.LENGTH_LONG).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "导出失败: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
            SettingsClickItem(
                icon = Icons.Default.Storage,
                title = "备份本地完整数据 (JSON)",
                subtitle = "导出账户与账单全量数据用于迁移备份",
                onClick = {
                    scope.launch {
                        val downloadsDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
                        val timeStr = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                        val file = File(downloadsDir, "lumina_ledger_backup_$timeStr.json")
                        val result = repository.exportToJson(file)
                        result.onSuccess { count ->
                            Toast.makeText(context, "已备份 $count 笔账目至: ${file.name}", Toast.LENGTH_LONG).show()
                        }.onFailure { err ->
                            Toast.makeText(context, "备份失败: ${err.message}", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            )
            SettingsClickItem(
                icon = Icons.Default.Storage,
                title = "从 JSON 恢复数据",
                subtitle = "将外部备份数据导入恢复",
                onClick = { showRestoreDialog = true }
            )
        }

        // About
        SettingsSection(title = "关于") {
            SettingsClickItem(
                icon = Icons.Default.Info,
                title = "关于 Lumina Life",
                subtitle = "版本 $appVersionName · 开发者 eddy",
                onClick = { showAboutDialog = true }
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }

    // Theme Dialog
    if (showThemeDialog) {
        AlertDialog(
            onDismissRequest = { showThemeDialog = false },
            title = { Text("选择主题外观") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val themes = listOf(
                        AppThemeMode.SLATE to "Slate 石板灰 (柔和深色护眼)",
                        AppThemeMode.AMOLED to "AMOLED 纯黑 (极致省电)",
                        AppThemeMode.LIGHT to "明亮浅色",
                        AppThemeMode.SYSTEM to "跟随系统设置"
                    )
                    themes.forEach { (mode, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    preferences.setThemeMode(mode)
                                    showThemeDialog = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (currentTheme == mode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (currentTheme == mode) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    // Budget Dialog
    if (showBudgetDialog) {
        var budgetInputStr by remember {
            mutableStateOf(
                if (monthlyBudgetCents > 0) (monthlyBudgetCents / 100.0).toString() else ""
            )
        }

        AlertDialog(
            onDismissRequest = { showBudgetDialog = false },
            title = { Text("设置月度支出预算") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "设置每月期望的消费上限，超出或接近时将自动给出视觉警戒。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = budgetInputStr,
                        onValueChange = { budgetInputStr = it },
                        label = { Text("每月预算金额 (${preferences.getCurrencySymbol()})") },
                        placeholder = { Text("例如 5000 (输入 0 取消预算)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val cents = parseAmountCents(budgetInputStr)
                        preferences.setMonthlyBudgetCents(cents)
                        showBudgetDialog = false
                    }
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBudgetDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    // Currency Dialog
    if (showCurrencyDialog) {
        AlertDialog(
            onDismissRequest = { showCurrencyDialog = false },
            title = { Text("选择主货币单位") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val currencies = listOf(
                        "CNY" to "人民币 (¥ CNY)",
                        "USD" to "美元 ($ USD)",
                        "EUR" to "欧元 (€ EUR)",
                        "GBP" to "英镑 (£ GBP)",
                        "JPY" to "日元 (¥ JPY)"
                    )
                    currencies.forEach { (code, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    preferences.setCurrency(code)
                                    showCurrencyDialog = false
                                }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (currencyCode == code) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = if (currencyCode == code) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }
            },
            confirmButton = {}
        )
    }

    // About Dialog
    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("Lumina Life") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("版本: $appVersionName (Build $appVersionCode)")
                    Text("开发者: eddy")
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Lumina 软件家族遵循纯净离线首要原则：\n" +
                                "• 零外部网络请求（无网络权限声明）\n" +
                                "• 零用户行为追踪与分析\n" +
                                "• 零开屏与应用内广告\n" +
                                "• 毫秒级闪电启动与沉浸体验",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("确定")
                }
            }
        )
    }

    // Restore Dialog
    if (showRestoreDialog) {
        var jsonInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("粘贴备份 JSON 内容恢复") },
            text = {
                OutlinedTextField(
                    value = jsonInput,
                    onValueChange = { jsonInput = it },
                    label = { Text("JSON 字符串") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp),
                    maxLines = 8
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val res = repository.importFromJson(jsonInput)
                            res.onSuccess { count ->
                                Toast.makeText(context, "成功恢复备份（含 $count 笔账单）！", Toast.LENGTH_SHORT).show()
                                showRestoreDialog = false
                            }.onFailure { err ->
                                Toast.makeText(context, "解析失败: ${err.message}", Toast.LENGTH_SHORT).show()
                            }
                        }
                    }
                ) {
                    Text("开始恢复")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun SettingsSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(vertical = 4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsClickItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Icon(
            imageVector = Icons.Default.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
