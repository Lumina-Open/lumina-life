package org.lumina.ledger.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector

fun getCategoryIcon(iconName: String): ImageVector {
    return when (iconName.lowercase()) {
        "restaurant" -> Icons.Default.Restaurant
        "shopping_cart" -> Icons.Default.ShoppingCart
        "shopping_bag" -> Icons.Default.ShoppingBag
        "directions_car" -> Icons.Default.DirectionsCar
        "sports_esports" -> Icons.Default.SportsEsports
        "home" -> Icons.Default.Home
        "account_balance" -> Icons.Default.AccountBalance
        "local_hospital" -> Icons.Default.LocalHospital
        "school" -> Icons.Default.School
        "more_horiz" -> Icons.Default.MoreHoriz
        "account_balance_wallet" -> Icons.Default.AccountBalanceWallet
        "card_giftcard" -> Icons.Default.CardGiftcard
        "trending_up" -> Icons.AutoMirrored.Filled.TrendingUp
        "work" -> Icons.Default.Work
        "add_circle" -> Icons.Default.AddCircle
        "payments" -> Icons.Default.Payments
        "credit_card" -> Icons.Default.CreditCard
        "payment" -> Icons.Default.Payment
        else -> Icons.AutoMirrored.Filled.ReceiptLong
    }
}
