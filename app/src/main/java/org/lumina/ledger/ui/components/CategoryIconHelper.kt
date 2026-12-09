package org.lumina.ledger.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.BakeryDining
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.LocalTaxi
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Redeem
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Subway
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.Work
import androidx.compose.ui.graphics.vector.ImageVector

data class CategoryIconOption(
    val key: String,
    val label: String,
    val icon: ImageVector
)

val CATEGORY_ICON_OPTIONS: List<CategoryIconOption> = listOf(
    CategoryIconOption("restaurant", "餐饮", Icons.Default.Restaurant),
    CategoryIconOption("local_cafe", "饮品", Icons.Default.LocalCafe),
    CategoryIconOption("fastfood", "快餐", Icons.Default.Fastfood),
    CategoryIconOption("bakery_dining", "烘焙", Icons.Default.BakeryDining),
    CategoryIconOption("shopping_cart", "买菜", Icons.Default.ShoppingCart),
    CategoryIconOption("shopping_bag", "购物", Icons.Default.ShoppingBag),
    CategoryIconOption("checkroom", "服饰", Icons.Default.Checkroom),
    CategoryIconOption("devices", "数码", Icons.Default.Devices),
    CategoryIconOption("face", "美妆", Icons.Default.Face),
    CategoryIconOption("directions_car", "出行", Icons.Default.DirectionsCar),
    CategoryIconOption("subway", "地铁", Icons.Default.Subway),
    CategoryIconOption("local_taxi", "打车", Icons.Default.LocalTaxi),
    CategoryIconOption("local_gas_station", "加油", Icons.Default.LocalGasStation),
    CategoryIconOption("flight", "旅行", Icons.Default.Flight),
    CategoryIconOption("sports_esports", "娱乐", Icons.Default.SportsEsports),
    CategoryIconOption("movie", "影音", Icons.Default.Movie),
    CategoryIconOption("fitness_center", "运动", Icons.Default.FitnessCenter),
    CategoryIconOption("home", "住房", Icons.Default.Home),
    CategoryIconOption("bolt", "水电", Icons.Default.Bolt),
    CategoryIconOption("water_drop", "水费", Icons.Default.WaterDrop),
    CategoryIconOption("wifi", "宽带", Icons.Default.Wifi),
    CategoryIconOption("phone_android", "通讯", Icons.Default.PhoneAndroid),
    CategoryIconOption("account_balance", "还款", Icons.Default.AccountBalance),
    CategoryIconOption("local_hospital", "医疗", Icons.Default.LocalHospital),
    CategoryIconOption("school", "学习", Icons.Default.School),
    CategoryIconOption("pets", "宠物", Icons.Default.Pets),
    CategoryIconOption("child_care", "育儿", Icons.Default.ChildCare),
    CategoryIconOption("card_giftcard", "礼金", Icons.Default.CardGiftcard),
    CategoryIconOption("redeem", "礼物", Icons.Default.Redeem),
    CategoryIconOption("account_balance_wallet", "工资", Icons.Default.AccountBalanceWallet),
    CategoryIconOption("trending_up", "理财", Icons.AutoMirrored.Filled.TrendingUp),
    CategoryIconOption("savings", "储蓄", Icons.Default.Savings),
    CategoryIconOption("work", "副业", Icons.Default.Work),
    CategoryIconOption("payments", "现金", Icons.Default.Payments),
    CategoryIconOption("credit_card", "银行卡", Icons.Default.CreditCard),
    CategoryIconOption("payment", "信用卡", Icons.Default.Payment),
    CategoryIconOption("add_circle", "其他收入", Icons.Default.AddCircle),
    CategoryIconOption("more_horiz", "其他", Icons.Default.MoreHoriz)
)

fun getCategoryIcon(iconName: String): ImageVector {
    return when (iconName.lowercase()) {
        "restaurant" -> Icons.Default.Restaurant
        "local_cafe" -> Icons.Default.LocalCafe
        "fastfood" -> Icons.Default.Fastfood
        "bakery_dining" -> Icons.Default.BakeryDining
        "shopping_cart" -> Icons.Default.ShoppingCart
        "shopping_bag" -> Icons.Default.ShoppingBag
        "checkroom" -> Icons.Default.Checkroom
        "devices" -> Icons.Default.Devices
        "face" -> Icons.Default.Face
        "directions_car" -> Icons.Default.DirectionsCar
        "subway" -> Icons.Default.Subway
        "local_taxi" -> Icons.Default.LocalTaxi
        "local_gas_station" -> Icons.Default.LocalGasStation
        "flight" -> Icons.Default.Flight
        "sports_esports" -> Icons.Default.SportsEsports
        "movie" -> Icons.Default.Movie
        "fitness_center" -> Icons.Default.FitnessCenter
        "home" -> Icons.Default.Home
        "bolt" -> Icons.Default.Bolt
        "water_drop" -> Icons.Default.WaterDrop
        "wifi" -> Icons.Default.Wifi
        "phone_android" -> Icons.Default.PhoneAndroid
        "account_balance" -> Icons.Default.AccountBalance
        "local_hospital" -> Icons.Default.LocalHospital
        "school" -> Icons.Default.School
        "pets" -> Icons.Default.Pets
        "child_care" -> Icons.Default.ChildCare
        "card_giftcard" -> Icons.Default.CardGiftcard
        "redeem" -> Icons.Default.Redeem
        "account_balance_wallet" -> Icons.Default.AccountBalanceWallet
        "trending_up" -> Icons.AutoMirrored.Filled.TrendingUp
        "savings" -> Icons.Default.Savings
        "work" -> Icons.Default.Work
        "add_circle" -> Icons.Default.AddCircle
        "payments" -> Icons.Default.Payments
        "credit_card" -> Icons.Default.CreditCard
        "payment" -> Icons.Default.Payment
        "more_horiz" -> Icons.Default.MoreHoriz
        else -> Icons.AutoMirrored.Filled.ReceiptLong
    }
}
