package org.lumina.ledger.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import org.lumina.ledger.model.TransactionType
import org.lumina.ledger.ui.theme.LuminaExpense
import org.lumina.ledger.ui.theme.LuminaIncome
import org.lumina.ledger.ui.theme.LuminaTransfer
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
fun AmountText(
    amountCents: Long,
    currencySymbol: String = "¥",
    isMasked: Boolean = false,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    color: Color = Color.Unspecified,
    showSign: Boolean = false,
    type: TransactionType? = null
) {
    if (isMasked) {
        Text(
            text = "$currencySymbol ••••••",
            style = style,
            color = color,
            modifier = modifier
        )
        return
    }

    val finalColor = if (color != Color.Unspecified) {
        color
    } else {
        when (type) {
            TransactionType.INCOME -> LuminaIncome
            TransactionType.EXPENSE -> LuminaExpense
            TransactionType.TRANSFER -> LuminaTransfer
            null -> MaterialTheme.colorScheme.onSurface
        }
    }

    val symbols = DecimalFormatSymbols(Locale.US)
    val formatter = DecimalFormat("#,##0.00", symbols)
    val absVal = Math.abs(amountCents) / 100.0
    val formattedNumber = formatter.format(absVal)

    val sign = when {
        showSign && type == TransactionType.INCOME -> "+"
        showSign && type == TransactionType.EXPENSE -> "-"
        amountCents < 0 -> "-"
        else -> ""
    }

    Text(
        text = "$sign$currencySymbol$formattedNumber",
        style = style,
        color = finalColor,
        modifier = modifier
    )
}
