package org.lumina.ledger

import android.os.Bundle
import android.os.SystemClock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import org.lumina.ledger.core.recurring.RecurringTransactionScheduler
import org.lumina.ledger.ui.screens.accounts.AccountsScreen
import org.lumina.ledger.ui.screens.analytics.AnalyticsScreen
import org.lumina.ledger.ui.screens.categories.CategoryManagerScreen
import org.lumina.ledger.ui.screens.entry.QuickEntryBottomSheet
import org.lumina.ledger.ui.screens.ledger.LedgerScreen
import org.lumina.ledger.ui.screens.mortgage.MortgageCalculatorScreen
import org.lumina.ledger.ui.screens.recurring.RecurringTransactionsScreen
import org.lumina.ledger.ui.screens.settings.SettingsScreen
import org.lumina.ledger.ui.security.BiometricHelper
import org.lumina.ledger.ui.theme.LuminaTheme

enum class LedgerNavigationTab(val title: String, val icon: ImageVector) {
    LEDGER("明细", Icons.AutoMirrored.Filled.ReceiptLong),
    ANALYTICS("统计", Icons.Default.BarChart),
    ACCOUNTS("账户", Icons.Default.AccountBalanceWallet),
    SETTINGS("设置", Icons.Default.Settings)
}

private enum class SecondaryOverlay {
    NONE,
    MORTGAGE,
    CATEGORY_MANAGER,
    RECURRING
}

private const val BIOMETRIC_RELOCK_TIMEOUT_MS = 60_000L

class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val app = application as LuminaLedgerApp
        val preferences = app.preferences

        setContent {
            val themeMode by preferences.themeModeFlow.collectAsStateWithLifecycle()
            val currencySymbol by preferences.currencySymbolFlow.collectAsStateWithLifecycle()
            val isMasked by preferences.maskBalanceFlow.collectAsStateWithLifecycle()
            val isBiometricEnabled by preferences.biometricEnabledFlow.collectAsStateWithLifecycle()

            var isUnlocked by rememberSaveable { mutableStateOf(!isBiometricEnabled) }
            var backgroundedAtElapsedMs by rememberSaveable { mutableLongStateOf(0L) }
            val lifecycleOwner = LocalLifecycleOwner.current

            DisposableEffect(lifecycleOwner, isBiometricEnabled, isUnlocked) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (isBiometricEnabled && isUnlocked) {
                                backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
                            }
                        }
                        Lifecycle.Event.ON_START -> {
                            if (isBiometricEnabled &&
                                backgroundedAtElapsedMs > 0L &&
                                SystemClock.elapsedRealtime() - backgroundedAtElapsedMs >= BIOMETRIC_RELOCK_TIMEOUT_MS
                            ) {
                                isUnlocked = false
                            }
                            backgroundedAtElapsedMs = 0L
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            LuminaTheme(themeMode = themeMode) {
                if (!isUnlocked && isBiometricEnabled) {
                    BiometricLockGate(
                        onAuthenticate = {
                            BiometricHelper.authenticate(
                                activity = this@MainActivity,
                                onSuccess = { isUnlocked = true },
                                onError = { /* User can retry */ }
                            )
                        }
                    )
                } else {
                    MainLedgerScaffold(
                        app = app,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        onToggleMask = {
                            preferences.setMaskBalanceEnabled(!isMasked)
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val app = application as LuminaLedgerApp
        RecurringTransactionScheduler.triggerAsync(applicationContext, app.database)
    }
}

@Composable
private fun BiometricLockGate(
    onAuthenticate: () -> Unit
) {
    LaunchedEffect(Unit) {
        onAuthenticate()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(24.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Fingerprint,
                contentDescription = "Biometric Lock",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp)
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Lumina Life 已加密锁定",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "请验证生物识别或设备密码以解锁",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(onClick = onAuthenticate) {
                Text("点击进行指纹验证")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MainLedgerScaffold(
    app: LuminaLedgerApp,
    currencySymbol: String,
    isMasked: Boolean,
    onToggleMask: () -> Unit
) {
    val repository = app.repository
    val preferences = app.preferences

    val quickEntryOnLaunch by preferences.quickEntryOnLaunchFlow.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var activeOverlay by rememberSaveable { mutableStateOf(SecondaryOverlay.NONE) }
    var categoryManagerInitialType by rememberSaveable { mutableStateOf(org.lumina.ledger.model.TransactionType.EXPENSE) }
    var showQuickEntry by remember { mutableStateOf(quickEntryOnLaunch) }
    var editingTransaction by remember { mutableStateOf<org.lumina.ledger.model.TransactionRecord?>(null) }
    var recurringDraft by remember { mutableStateOf<org.lumina.ledger.model.RecurringTransaction?>(null) }
    var openRecurringEditorDirectly by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    LedgerNavigationTab.entries.forEachIndexed { index, tab ->
                        val isSelected = selectedTab == index
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = { selectedTab = index },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.title
                                )
                            },
                            label = {
                                Text(
                                    text = tab.title,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        )
                    }
                }
            },
            floatingActionButton = {
                if (selectedTab == 0) {
                    FloatingActionButton(
                        onClick = { showQuickEntry = true },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        shape = CircleShape,
                        elevation = FloatingActionButtonDefaults.elevation(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Quick Record",
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (selectedTab) {
                    0 -> LedgerScreen(
                        repository = repository,
                        preferences = preferences,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        onToggleMask = onToggleMask,
                        onEditTransaction = { tx ->
                            editingTransaction = tx
                            showQuickEntry = true
                        },
                        onQuickAdd = {
                            editingTransaction = null
                            showQuickEntry = true
                        },
                        onOpenRecurringTransactions = { activeOverlay = SecondaryOverlay.RECURRING }
                    )
                    1 -> AnalyticsScreen(
                        repository = repository,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked
                    )
                    2 -> AccountsScreen(
                        repository = repository,
                        currencySymbol = currencySymbol,
                        isMasked = isMasked,
                        onOpenMortgageCalculator = { activeOverlay = SecondaryOverlay.MORTGAGE }
                    )
                    3 -> SettingsScreen(
                        preferences = preferences,
                        repository = repository,
                        onOpenMortgageCalculator = { activeOverlay = SecondaryOverlay.MORTGAGE },
                        onOpenRecurringTransactions = { activeOverlay = SecondaryOverlay.RECURRING },
                        onOpenCategoryManager = {
                            categoryManagerInitialType = org.lumina.ledger.model.TransactionType.EXPENSE
                            activeOverlay = SecondaryOverlay.CATEGORY_MANAGER
                        }
                    )
                }
            }
        }

        // Overlay secondary screens above Scaffold so returning preserves Ledger scroll & month state
        when (activeOverlay) {
            SecondaryOverlay.NONE -> Unit
            SecondaryOverlay.MORTGAGE -> Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                MortgageCalculatorScreen(
                    repository = repository,
                    currencySymbol = currencySymbol,
                    onBack = { activeOverlay = SecondaryOverlay.NONE }
                )
            }
            SecondaryOverlay.CATEGORY_MANAGER -> Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                CategoryManagerScreen(
                    repository = repository,
                    initialType = categoryManagerInitialType,
                    onBack = { activeOverlay = SecondaryOverlay.NONE }
                )
            }
            SecondaryOverlay.RECURRING -> Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                RecurringTransactionsScreen(
                    repository = repository,
                    currencySymbol = currencySymbol,
                    isMasked = isMasked,
                    initialDraft = recurringDraft,
                    openEditorInitially = openRecurringEditorDirectly,
                    onBack = {
                        activeOverlay = SecondaryOverlay.NONE
                        recurringDraft = null
                        openRecurringEditorDirectly = false
                    }
                )
            }
        }
    }

    if (showQuickEntry) {
        val categories by repository.categories.collectAsStateWithLifecycle()
        val accounts by repository.accounts.collectAsStateWithLifecycle()
        QuickEntryBottomSheet(
            sheetState = sheetState,
            categories = categories,
            accounts = accounts,
            currencySymbol = currencySymbol,
            editingTransaction = editingTransaction,
            onDismiss = {
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showQuickEntry = false
                    editingTransaction = null
                }
            },
            onSaveTransaction = { record ->
                repository.addTransaction(record)
            },
            onUpdateTransaction = { record ->
                repository.updateTransaction(record)
            },
            onDeleteTransaction = { id ->
                repository.deleteTransaction(id)
            },
            onOpenRecurring = { draft ->
                recurringDraft = draft
                openRecurringEditorDirectly = draft != null
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showQuickEntry = false
                    editingTransaction = null
                    activeOverlay = SecondaryOverlay.RECURRING
                }
            },
            onOpenCategoryManager = { txType ->
                categoryManagerInitialType = if (txType == org.lumina.ledger.model.TransactionType.INCOME) {
                    org.lumina.ledger.model.TransactionType.INCOME
                } else {
                    org.lumina.ledger.model.TransactionType.EXPENSE
                }
                scope.launch { sheetState.hide() }.invokeOnCompletion {
                    showQuickEntry = false
                    editingTransaction = null
                    activeOverlay = SecondaryOverlay.CATEGORY_MANAGER
                }
            }
        )
    }
}
