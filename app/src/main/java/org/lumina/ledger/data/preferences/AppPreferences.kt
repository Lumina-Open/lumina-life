package org.lumina.ledger.data.preferences

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppThemeMode {
    SYSTEM,
    SLATE,
    AMOLED,
    LIGHT
}

data class CurrencyConfig(
    val code: String,
    val symbol: String,
    val nameResId: Int
)

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val _themeModeFlow = MutableStateFlow(getThemeMode())
    val themeModeFlow: StateFlow<AppThemeMode> = _themeModeFlow.asStateFlow()

    private val _currencyCodeFlow = MutableStateFlow(getCurrencyCode())
    val currencyCodeFlow: StateFlow<String> = _currencyCodeFlow.asStateFlow()

    private val _currencySymbolFlow = MutableStateFlow(getCurrencySymbol())
    val currencySymbolFlow: StateFlow<String> = _currencySymbolFlow.asStateFlow()

    private val _biometricEnabledFlow = MutableStateFlow(isBiometricEnabled())
    val biometricEnabledFlow: StateFlow<Boolean> = _biometricEnabledFlow.asStateFlow()

    private val _maskBalanceFlow = MutableStateFlow(isMaskBalanceEnabled())
    val maskBalanceFlow: StateFlow<Boolean> = _maskBalanceFlow.asStateFlow()

    fun getThemeMode(): AppThemeMode {
        val name = prefs.getString(KEY_THEME_MODE, AppThemeMode.SLATE.name)
        return try {
            AppThemeMode.valueOf(name ?: AppThemeMode.SLATE.name)
        } catch (_: Exception) {
            AppThemeMode.SLATE
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _themeModeFlow.value = mode
    }

    fun getCurrencyCode(): String {
        return prefs.getString(KEY_CURRENCY_CODE, "CNY") ?: "CNY"
    }

    fun getCurrencySymbol(): String {
        return when (getCurrencyCode()) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "JPY" -> "¥"
            else -> "¥"
        }
    }

    fun setCurrency(code: String) {
        prefs.edit().putString(KEY_CURRENCY_CODE, code).apply()
        _currencyCodeFlow.value = code
        _currencySymbolFlow.value = when (code) {
            "USD" -> "$"
            "EUR" -> "€"
            "GBP" -> "£"
            "JPY" -> "¥"
            else -> "¥"
        }
    }

    fun isBiometricEnabled(): Boolean {
        return prefs.getBoolean(KEY_BIOMETRIC_ENABLED, false)
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIOMETRIC_ENABLED, enabled).apply()
        _biometricEnabledFlow.value = enabled
    }

    fun isMaskBalanceEnabled(): Boolean {
        return prefs.getBoolean(KEY_MASK_BALANCE, false)
    }

    fun setMaskBalanceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MASK_BALANCE, enabled).apply()
        _maskBalanceFlow.value = enabled
    }

    companion object {
        private const val PREFS_NAME = "lumina_ledger_prefs"
        private const val KEY_THEME_MODE = "key_theme_mode"
        private const val KEY_CURRENCY_CODE = "key_currency_code"
        private const val KEY_BIOMETRIC_ENABLED = "key_biometric_enabled"
        private const val KEY_MASK_BALANCE = "key_mask_balance"
    }
}
