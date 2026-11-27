package app.wallettracker.data

import app.wallettracker.data.CategoryKind.EXPENSE
import app.wallettracker.data.CategoryKind.INCOME

/** Built-in categories and colours created on first launch. */
object Defaults {

    data class Cat(val key: String, val kind: CategoryKind, val icon: String, val color: Long)

    val categories = listOf(
        Cat("food", EXPENSE, "restaurant", 0xFFEF6C00),
        Cat("groceries", EXPENSE, "cart", 0xFF43A047),
        Cat("household", EXPENSE, "home", 0xFF8D6E63),
        Cat("rent", EXPENSE, "house", 0xFF6D4C41),
        Cat("bills", EXPENSE, "receipt", 0xFFFDD835),
        Cat("transport", EXPENSE, "bus", 0xFF1E88E5),
        Cat("health", EXPENSE, "health", 0xFFE53935),
        Cat("personal_care", EXPENSE, "spa", 0xFFEC407A),
        Cat("clothing", EXPENSE, "clothes", 0xFFAB47BC),
        Cat("education", EXPENSE, "school", 0xFF3949AB),
        Cat("subscriptions", EXPENSE, "renew", 0xFF00ACC1),
        Cat("leisure", EXPENSE, "games", 0xFF7E57C2),
        Cat("sport", EXPENSE, "fitness", 0xFF26A69A),
        Cat("travel", EXPENSE, "flight", 0xFF29B6F6),
        Cat("gifts", EXPENSE, "gift", 0xFFF06292),
        Cat("loans", EXPENSE, "handshake", 0xFF78909C),
        Cat("unexpected", EXPENSE, "warning", 0xFFFF7043),
        Cat("sent", EXPENSE, "send", 0xFF5C6BC0),
        Cat("misc", EXPENSE, "more", 0xFF9E9E9E),
        Cat("salary", INCOME, "work", 0xFF43A047),
        Cat("side_work", INCOME, "handyman", 0xFF7CB342),
        // Tips are not a category of their own: they are Regali ricevuti › Mance.
        Cat("sales", INCOME, "sell", 0xFF00897B),
        Cat("refunds", INCOME, "undo", 0xFF039BE5),
        Cat("investments", INCOME, "trending", 0xFF5E35B1),
        Cat("gifts_in", INCOME, "gift", 0xFFF06292),
        Cat("other_income", INCOME, "money", 0xFF9E9E9E),
    )

    /**
     * Built-in sub-categories by category key, for a new install: a general starting list for anyone.
     * Categories not listed have none. All of them can be renamed, added or deleted in the app.
     * Each one: Italian name, (old) emoji, icon in the same style as the categories, and the English
     * name (written by hand, so built-ins are always right).
     */
    data class Sub(val name: String, val emoji: String, val icon: String, val en: String) {
        val names: Map<String, String> get() = mapOf("it" to name, "en" to en)
    }

    val subcategories: Map<String, List<Sub>> = mapOf(
        "food" to listOf(Sub("Ristorante", "🍽️", "restaurant", "Restaurant"), Sub("Bar", "☕", "cafe", "Café / bar"), Sub("Fast Food", "🍔", "fastfood", "Fast food"), Sub("Delivery", "🛵", "delivery", "Delivery")),
        "bills" to listOf(Sub("Luce", "💡", "bolt", "Electricity"), Sub("Gas", "🔥", "fire", "Gas"), Sub("Acqua", "💧", "water", "Water"), Sub("Internet", "🌐", "wifi", "Internet"), Sub("Rifiuti", "🗑️", "trash", "Waste collection")),
        "transport" to listOf(
            Sub("Uber", "🚕", "taxi", "Uber"), Sub("Treno", "🚆", "train", "Train"), Sub("Bus / Metro", "🚌", "subway", "Bus / metro"),
            Sub("Carburante", "⛽", "fuel", "Fuel"), Sub("Parcheggio", "🅿️", "parking", "Parking"), Sub("Pedaggi", "🛣️", "road", "Tolls"),
        ),
        "health" to listOf(Sub("Farmacia", "💊", "pharmacy", "Pharmacy"), Sub("Medico", "🩺", "doctor", "Doctor"), Sub("Dentista", "🦷", "healing", "Dentist")),
        "personal_care" to listOf(Sub("Parrucchiere", "💇", "haircut", "Hairdresser"), Sub("Cosmetici", "💄", "beauty", "Cosmetics")),
        "clothing" to listOf(Sub("Vestiti", "👕", "clothes", "Clothes"), Sub("Scarpe", "👟", "shoes", "Shoes"), Sub("Accessori", "👜", "watch", "Accessories")),
        "education" to listOf(Sub("Corsi", "🎓", "school", "Courses"), Sub("Libri", "📚", "book", "Books")),
        "subscriptions" to listOf(Sub("Streaming", "📺", "movie", "Streaming"), Sub("Musica", "🎵", "music", "Music"), Sub("App e software", "💻", "laptop", "Apps and software")),
        "leisure" to listOf(Sub("Club / Eventi", "🎉", "nightlife", "Clubs / events"), Sub("Cinema", "🎬", "movie", "Cinema"), Sub("Giochi", "🎮", "games", "Games"), Sub("Hobby", "🎨", "palette", "Hobbies")),
        "sport" to listOf(Sub("Palestra", "🏋️", "fitness", "Gym"), Sub("Attrezzatura", "🎒", "backpack", "Gear"), Sub("Quote sportive", "🏅", "trophy", "Sports fees")),
        "travel" to listOf(
            Sub("Voli", "✈️", "flight", "Flights"), Sub("Passaggi", "🚗", "car", "Rides"), Sub("Alloggio", "🏨", "hotel", "Accommodation"),
            Sub("Cibo in viaggio", "🥡", "lunch", "Food while travelling"), Sub("Attività", "🎟️", "ticket", "Activities"),
        ),
        "gifts" to listOf(Sub("Compleanni", "🎂", "cake", "Birthdays"), Sub("Feste", "🥳", "party", "Parties"), Sub("Donazioni", "💝", "volunteer", "Donations")),
        "unexpected" to listOf(Sub("Multe", "🚨", "gavel", "Fines"), Sub("Riparazioni urgenti", "🔧", "tools", "Urgent repairs"), Sub("Spese mediche urgenti", "🚑", "emergency", "Urgent medical costs")),
        "sent" to listOf(Sub("Famiglia", "👨‍👩‍👧", "family", "Family"), Sub("Amici", "🤝", "group", "Friends")),
        "side_work" to listOf(Sub("Freelance", "💻", "laptop", "Freelance"), Sub("Lavoretti", "🛠️", "handyman", "Side jobs")),
        "gifts_in" to listOf(Sub("Mance", "💶", "coins", "Tips")),
    )
    /** Colours offered for accounts and categories. */
    val palette: List<Long> = listOf(
        0xFF3D8BFD, 0xFF00ACC1, 0xFF26A69A, 0xFF43A047, 0xFF8BC34A, 0xFFA6F52E,
        0xFFFDD835, 0xFFFFB300, 0xFFEF6C00, 0xFFE53935, 0xFFEC407A, 0xFFAB47BC,
        0xFF7E57C2, 0xFF3949AB, 0xFF8D6E63, 0xFF78909C,
    )

    /** Starting accounts: bank account, card, cash. Names come from string resources. */
    val accountColors = listOf(0xFF3D8BFD, 0xFFA6F52E, 0xFF26C6DA)
}
