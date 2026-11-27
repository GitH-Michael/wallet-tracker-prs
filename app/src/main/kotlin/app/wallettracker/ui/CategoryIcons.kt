package app.wallettracker.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.BeachAccess
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Celebration
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.House
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalBar
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.LocalPizza
import androidx.compose.material.icons.rounded.Medication
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.PedalBike
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Receipt
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Toll
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material.icons.rounded.AddRoad
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Emergency
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.Fastfood
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Hiking
import androidx.compose.material.icons.rounded.LocalActivity
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.LocalParking
import androidx.compose.material.icons.rounded.LocalPharmacy
import androidx.compose.material.icons.rounded.LocalTaxi
import androidx.compose.material.icons.rounded.LunchDining
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Nightlife
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.ScubaDiving
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Subway
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.ui.graphics.vector.ImageVector

/** Icon names stored in the database, mapped to the icons drawn on screen. */
object CategoryIcons {
    val all: Map<String, ImageVector> = linkedMapOf(
        "restaurant" to Icons.Rounded.Restaurant,
        "cart" to Icons.Rounded.ShoppingCart,
        "home" to Icons.Rounded.Home,
        "house" to Icons.Rounded.House,
        "receipt" to Icons.Rounded.Receipt,
        "bus" to Icons.Rounded.DirectionsBus,
        "health" to Icons.Rounded.LocalHospital,
        "spa" to Icons.Rounded.Spa,
        "clothes" to Icons.Rounded.Checkroom,
        "school" to Icons.Rounded.School,
        "renew" to Icons.Rounded.Autorenew,
        "games" to Icons.Rounded.SportsEsports,
        "fitness" to Icons.Rounded.FitnessCenter,
        "flight" to Icons.Rounded.Flight,
        "gift" to Icons.Rounded.CardGiftcard,
        "handshake" to Icons.Rounded.Handshake,
        "warning" to Icons.Rounded.Warning,
        "send" to Icons.AutoMirrored.Rounded.Send,
        "more" to Icons.Rounded.MoreHoriz,
        "work" to Icons.Rounded.Work,
        "handyman" to Icons.Rounded.Handyman,
        "savings" to Icons.Rounded.Savings,
        "sell" to Icons.Rounded.Sell,
        "undo" to Icons.AutoMirrored.Rounded.Undo,
        "trending" to Icons.AutoMirrored.Rounded.TrendingUp,
        "money" to Icons.Rounded.Payments,
        "cafe" to Icons.Rounded.LocalCafe,
        "bar" to Icons.Rounded.LocalBar,
        "pizza" to Icons.Rounded.LocalPizza,
        "fuel" to Icons.Rounded.LocalGasStation,
        "car" to Icons.Rounded.DirectionsCar,
        "bike" to Icons.Rounded.PedalBike,
        "train" to Icons.Rounded.Train,
        "phone" to Icons.Rounded.Smartphone,
        "wifi" to Icons.Rounded.Wifi,
        "bolt" to Icons.Rounded.Bolt,
        "water" to Icons.Rounded.WaterDrop,
        "movie" to Icons.Rounded.Movie,
        "music" to Icons.Rounded.MusicNote,
        "headphones" to Icons.Rounded.Headphones,
        "book" to Icons.Rounded.AutoStories,
        "pets" to Icons.Rounded.Pets,
        "child" to Icons.Rounded.ChildCare,
        "medication" to Icons.Rounded.Medication,
        "beauty" to Icons.Rounded.Face,
        "shopping" to Icons.Rounded.ShoppingBag,
        "laptop" to Icons.Rounded.Laptop,
        "tools" to Icons.Rounded.Build,
        "party" to Icons.Rounded.Celebration,
        "beach" to Icons.Rounded.BeachAccess,
        "hotel" to Icons.Rounded.Hotel,
        "bank" to Icons.Rounded.AccountBalance,
        "card" to Icons.Rounded.CreditCard,
        "wallet" to Icons.Rounded.AccountBalanceWallet,
        "coins" to Icons.Rounded.Toll,
        "star" to Icons.Rounded.Star,
        "heart" to Icons.Rounded.Favorite,
        "category" to Icons.Rounded.Category,
        // Added for sub-categories (same style as the rest).
        "taxi" to Icons.Rounded.LocalTaxi,
        "subway" to Icons.Rounded.Subway,
        "parking" to Icons.Rounded.LocalParking,
        "road" to Icons.Rounded.AddRoad,
        "fastfood" to Icons.Rounded.Fastfood,
        "delivery" to Icons.Rounded.DeliveryDining,
        "lunch" to Icons.Rounded.LunchDining,
        "fire" to Icons.Rounded.LocalFireDepartment,
        "trash" to Icons.Rounded.Delete,
        "pharmacy" to Icons.Rounded.LocalPharmacy,
        "doctor" to Icons.Rounded.MedicalServices,
        "healing" to Icons.Rounded.Healing,
        "emergency" to Icons.Rounded.Emergency,
        "haircut" to Icons.Rounded.ContentCut,
        "shoes" to Icons.Rounded.Hiking,
        "watch" to Icons.Rounded.Watch,
        "ai" to Icons.Rounded.SmartToy,
        "nightlife" to Icons.Rounded.Nightlife,
        "palette" to Icons.Rounded.Palette,
        "backpack" to Icons.Rounded.Backpack,
        "scuba" to Icons.Rounded.ScubaDiving,
        "trophy" to Icons.Rounded.EmojiEvents,
        "ticket" to Icons.Rounded.LocalActivity,
        "cake" to Icons.Rounded.Cake,
        "volunteer" to Icons.Rounded.VolunteerActivism,
        "gavel" to Icons.Rounded.Gavel,
        "family" to Icons.Rounded.FamilyRestroom,
        "group" to Icons.Rounded.Group,
        "piano" to Icons.Rounded.Piano,
    )

    fun get(name: String?): ImageVector = all[name] ?: Icons.Rounded.Category
}
