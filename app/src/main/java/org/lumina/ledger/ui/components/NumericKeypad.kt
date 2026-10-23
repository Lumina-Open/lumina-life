package org.lumina.ledger.ui.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun NumericKeypad(
    inputExpression: String,
    onExpressionChanged: (String) -> Unit,
    onSaveClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val view = LocalView.current

    fun performHaptic() {
        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
    }

    fun onDigit(char: Char) {
        performHaptic()
        if (inputExpression == "0" && char != '.') {
            onExpressionChanged(char.toString())
        } else {
            // Prevent multiple decimals in current operand
            if (char == '.') {
                val lastOperatorIdx = inputExpression.indexOfLast { it == '+' || it == '-' }
                val currentToken = if (lastOperatorIdx >= 0) inputExpression.substring(lastOperatorIdx + 1) else inputExpression
                if (currentToken.contains('.')) return
                if (currentToken.isEmpty()) {
                    onExpressionChanged(inputExpression + "0.")
                    return
                }
            }
            // Limit decimal digits to 2
            val lastDotIdx = inputExpression.lastIndexOf('.')
            val lastOpIdx = inputExpression.indexOfLast { it == '+' || it == '-' }
            if (lastDotIdx > lastOpIdx && lastDotIdx != -1) {
                val decimals = inputExpression.length - 1 - lastDotIdx
                if (decimals >= 2) return
            }
            onExpressionChanged(inputExpression + char)
        }
    }

    fun onOperator(op: Char) {
        performHaptic()
        if (inputExpression.isEmpty()) return
        val last = inputExpression.last()
        if (last == '+' || last == '-') {
            onExpressionChanged(inputExpression.dropLast(1) + op)
        } else if (last != '.') {
            // If already contains an operator earlier, evaluate it first
            val evaluated = evaluateExpression(inputExpression)
            onExpressionChanged("$evaluated$op")
        }
    }

    fun onBackspace() {
        performHaptic()
        if (inputExpression.isNotEmpty()) {
            val updated = inputExpression.dropLast(1)
            onExpressionChanged(if (updated.isEmpty()) "0" else updated)
        }
    }

    fun onClear() {
        performHaptic()
        onExpressionChanged("0")
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: 7, 8, 9, Clear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KeypadButton("7", Modifier.weight(1f)) { onDigit('7') }
            KeypadButton("8", Modifier.weight(1f)) { onDigit('8') }
            KeypadButton("9", Modifier.weight(1f)) { onDigit('9') }
            KeypadActionButton("C", contentColor = Color(0xFFEF4444), modifier = Modifier.weight(1f)) { onClear() }
        }

        // Row 2: 4, 5, 6, +
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KeypadButton("4", Modifier.weight(1f)) { onDigit('4') }
            KeypadButton("5", Modifier.weight(1f)) { onDigit('5') }
            KeypadButton("6", Modifier.weight(1f)) { onDigit('6') }
            KeypadActionButton("+", contentColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f)) { onOperator('+') }
        }

        // Row 3: 1, 2, 3, -
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KeypadButton("1", Modifier.weight(1f)) { onDigit('1') }
            KeypadButton("2", Modifier.weight(1f)) { onDigit('2') }
            KeypadButton("3", Modifier.weight(1f)) { onDigit('3') }
            KeypadActionButton("-", contentColor = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f)) { onOperator('-') }
        }

        // Row 4: ., 0, Backspace, Done / Save
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            KeypadButton(".", Modifier.weight(1f)) { onDigit('.') }
            KeypadButton("0", Modifier.weight(1f)) { onDigit('0') }
            KeypadIconButton(
                icon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                        contentDescription = "Backspace",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                },
                modifier = Modifier.weight(1f)
            ) { onBackspace() }
            KeypadActionButton(
                label = "✓",
                contentColor = MaterialTheme.colorScheme.onPrimary,
                containerColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            ) {
                performHaptic()
                onSaveClicked()
            }
        }
    }
}

@Composable
private fun KeypadButton(
    text: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun KeypadActionButton(
    label: String,
    contentColor: Color,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(containerColor)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            color = contentColor
        )
    }
}

@Composable
private fun KeypadIconButton(
    icon: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

fun evaluateExpression(expr: String): String {
    if (expr.isEmpty()) return "0"
    val clean = expr.trim()
    val plusIndex = clean.indexOf('+')
    val minusIndex = clean.lastIndexOf('-')

    return try {
        if (plusIndex > 0) {
            val op1 = clean.substring(0, plusIndex).toDoubleOrNull() ?: 0.0
            val op2 = clean.substring(plusIndex + 1).toDoubleOrNull() ?: 0.0
            val res = op1 + op2
            formatEvaluated(res)
        } else if (minusIndex > 0) {
            val op1 = clean.substring(0, minusIndex).toDoubleOrNull() ?: 0.0
            val op2 = clean.substring(minusIndex + 1).toDoubleOrNull() ?: 0.0
            val res = op1 - op2
            formatEvaluated(res)
        } else {
            clean
        }
    } catch (_: Exception) {
        clean
    }
}

private fun formatEvaluated(value: Double): String {
    return if (value == value.toLong().toDouble()) {
        value.toLong().toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", value)
    }
}

fun parseAmountCents(expression: String): Long {
    val evaluated = evaluateExpression(expression)
    val doubleVal = evaluated.toDoubleOrNull() ?: 0.0
    return Math.round(doubleVal * 100.0)
}
