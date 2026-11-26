package app.dingen.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.CurrencyBitcoin
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Dns
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Laptop
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.MonitorHeart
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Park
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingCart
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Spa
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.outlined.Work
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * The icon of an area. Area icon ids follow the Lucide set (entities.md
 * section 3); here each is shown with the closest Material icon. An id this
 * client does not know gives null: the default look.
 */
fun areaIcon(id: String?): ImageVector? = when (id) {
    "home" -> Icons.Outlined.Home
    "briefcase" -> Icons.Outlined.Work
    "building" -> Icons.Outlined.Apartment
    "heart" -> Icons.Outlined.FavoriteBorder
    "heart-pulse" -> Icons.Outlined.MonitorHeart
    "dumbbell" -> Icons.Outlined.FitnessCenter
    "wrench" -> Icons.Outlined.Build
    "hammer" -> Icons.Outlined.Handyman
    "server" -> Icons.Outlined.Dns
    "cpu" -> Icons.Outlined.Memory
    "bot" -> Icons.Outlined.SmartToy
    "code" -> Icons.Outlined.Code
    "laptop" -> Icons.Outlined.Laptop
    "wallet" -> Icons.Outlined.AccountBalanceWallet
    "piggy-bank" -> Icons.Outlined.Savings
    "bitcoin" -> Icons.Outlined.CurrencyBitcoin
    "landmark" -> Icons.Outlined.AccountBalance
    "receipt" -> Icons.AutoMirrored.Outlined.ReceiptLong
    "book-open" -> Icons.AutoMirrored.Outlined.MenuBook
    "graduation-cap" -> Icons.Outlined.School
    "pen-line" -> Icons.Outlined.Edit
    "palette" -> Icons.Outlined.Palette
    "camera" -> Icons.Outlined.PhotoCamera
    "music" -> Icons.Outlined.MusicNote
    "gamepad" -> Icons.Outlined.SportsEsports
    "plane" -> Icons.Outlined.Flight
    "car" -> Icons.Outlined.DirectionsCar
    "bike" -> Icons.AutoMirrored.Outlined.DirectionsBike
    "trees" -> Icons.Outlined.Park
    "sprout" -> Icons.Outlined.Spa
    "sun" -> Icons.Outlined.WbSunny
    "dog" -> Icons.Outlined.Pets
    "baby" -> Icons.Outlined.ChildCare
    "users" -> Icons.Outlined.Group
    "shopping-cart" -> Icons.Outlined.ShoppingCart
    "utensils" -> Icons.Outlined.Restaurant
    "coffee" -> Icons.Outlined.Coffee
    "gift" -> Icons.Outlined.CardGiftcard
    "calendar" -> Icons.Outlined.CalendarToday
    "clipboard-list" -> Icons.AutoMirrored.Outlined.Assignment
    "folder" -> Icons.Outlined.Folder
    "archive" -> Icons.Outlined.Archive
    "globe" -> Icons.Outlined.Public
    "zap" -> Icons.Outlined.Bolt
    "shield" -> Icons.Outlined.Shield
    "lightbulb" -> Icons.Outlined.Lightbulb
    "star" -> Icons.Outlined.StarBorder
    "flag" -> Icons.Outlined.Flag
    else -> null
}

/** The icon ids a user can give an area, in the order of the web app's picker. */
val AREA_ICON_IDS: List<String> = listOf(
    "home",
    "briefcase",
    "building",
    "heart",
    "heart-pulse",
    "dumbbell",
    "wrench",
    "hammer",
    "server",
    "cpu",
    "bot",
    "code",
    "laptop",
    "wallet",
    "piggy-bank",
    "bitcoin",
    "landmark",
    "receipt",
    "book-open",
    "graduation-cap",
    "pen-line",
    "palette",
    "camera",
    "music",
    "gamepad",
    "plane",
    "car",
    "bike",
    "trees",
    "sprout",
    "sun",
    "dog",
    "baby",
    "users",
    "shopping-cart",
    "utensils",
    "coffee",
    "gift",
    "calendar",
    "clipboard-list",
    "folder",
    "archive",
    "globe",
    "zap",
    "shield",
    "lightbulb",
    "star",
    "flag",
)

/** The colour ids a user can give an area (gray shows as the muted colour); null is the default look. */
val AREA_COLOR_IDS: List<String> = listOf("gray", "red", "orange", "yellow", "green", "mint", "blue", "indigo", "purple", "pink")
