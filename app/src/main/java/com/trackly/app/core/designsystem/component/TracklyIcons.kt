package com.trackly.app.core.designsystem.component

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildFriendly
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.CreditScore
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Icecream
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.Luggage
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Redeem
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingBasket
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Subway
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector
import com.trackly.app.core.model.AccountType

/** 图标注册表。数据库只保存 key，和具体图标库解耦，以后换图标不影响数据。 */
object TracklyIcons {

    val categoryIcons: List<Pair<String, ImageVector>> = listOf(
        "restaurant" to Icons.Rounded.Restaurant,
        "coffee" to Icons.Rounded.LocalCafe,
        "snack" to Icons.Rounded.Icecream,
        "drink" to Icons.Rounded.LocalBar,
        "bus" to Icons.Rounded.DirectionsBus,
        "subway" to Icons.Rounded.Subway,
        "taxi" to Icons.Rounded.LocalTaxi,
        "car" to Icons.Rounded.DirectionsCar,
        "fuel" to Icons.Rounded.LocalGasStation,
        "parking" to Icons.Rounded.LocalParking,
        "flight" to Icons.Rounded.Flight,
        "travel" to Icons.Rounded.Luggage,
        "hotel" to Icons.Rounded.Hotel,
        "shopping_bag" to Icons.Rounded.ShoppingBag,
        "basket" to Icons.Rounded.ShoppingBasket,
        "clothes" to Icons.Rounded.Checkroom,
        "beauty" to Icons.Rounded.Spa,
        "digital" to Icons.Rounded.Devices,
        "home" to Icons.Rounded.Home,
        "electric" to Icons.Rounded.Bolt,
        "water" to Icons.Rounded.WaterDrop,
        "phone" to Icons.Rounded.PhoneIphone,
        "wifi" to Icons.Rounded.Wifi,
        "repair" to Icons.Rounded.Build,
        "movie" to Icons.Rounded.Movie,
        "game" to Icons.Rounded.SportsEsports,
        "music" to Icons.Rounded.MusicNote,
        "fitness" to Icons.Rounded.FitnessCenter,
        "subscription" to Icons.Rounded.Subscriptions,
        "book" to Icons.AutoMirrored.Rounded.MenuBook,
        "school" to Icons.Rounded.School,
        "medical" to Icons.Rounded.MedicalServices,
        "pets" to Icons.Rounded.Pets,
        "baby" to Icons.Rounded.ChildFriendly,
        "gift" to Icons.Rounded.CardGiftcard,
        "cake" to Icons.Rounded.Cake,
        "insurance" to Icons.Rounded.Shield,
        "tax" to Icons.Rounded.AccountBalance,
        "salary" to Icons.Rounded.Payments,
        "bonus" to Icons.Rounded.EmojiEvents,
        "investment" to Icons.AutoMirrored.Rounded.TrendingUp,
        "red_packet" to Icons.Rounded.Redeem,
        "refund" to Icons.Rounded.Replay,
        "savings" to Icons.Rounded.Savings,
        "work" to Icons.Rounded.Work,
        "other" to Icons.Rounded.MoreHoriz,
    )

    private val categoryMap = categoryIcons.toMap()

    fun category(key: String?): ImageVector = categoryMap[key] ?: Icons.Rounded.MoreHoriz

    fun account(type: AccountType): ImageVector = when (type) {
        AccountType.CASH -> Icons.Rounded.Payments
        AccountType.DEBIT_CARD -> Icons.Rounded.CreditCard
        AccountType.CREDIT_CARD -> Icons.Rounded.CreditScore
        AccountType.ALIPAY -> Icons.Rounded.AccountBalanceWallet
        AccountType.WECHAT -> Icons.Rounded.ChatBubble
        AccountType.OTHER -> Icons.Rounded.Savings
    }

    val transfer: ImageVector get() = Icons.Rounded.SwapHoriz
}
