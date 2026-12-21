package com.basil.grocyscanner.domain.model

import java.util.Locale

/**
 * One icon a custom list can have: Basil's [id], what it's of ([label]), and the Font Awesome icon
 * Grocy's own pages draw for it ([fa], with [aliases] that read as this icon too).
 */
data class ListIcon(val id: String, val label: String, val fa: String, val aliases: List<String> = emptyList()) {
    /** What it's saved as in the list's icon_css_class, a class Grocy's own sidebar draws. */
    val cssClass: String get() = "fa-solid fa-$fa"
}

/**
 * The icons a custom list can have, the same as Basil Web's. A list keeps its icon in Grocy's
 * userentities.icon_css_class, as a Font Awesome class ("fa-solid fa-book") so Grocy's own sidebar
 * shows it too, on Grocy and on Basil Server alike. Reading one, any Font Awesome class Basil knows,
 * old names included ("fas fa-tools"), is the nearest Basil icon; one it doesn't know, or none, is
 * the plain list icon.
 */
object ListIcons {

    // In the picker's order: hobbies, the house, living things, getting about, paperwork
    val ALL = listOf(
        ListIcon("book", "Books", "book", listOf("book-open", "book-bookmark", "book-open-reader", "book-reader", "bookmark", "book-atlas", "atlas")),
        ListIcon("music", "Music", "music", listOf("compact-disc", "record-vinyl", "guitar", "headphones", "headphones-simple", "headphones-alt", "drum", "microphone")),
        ListIcon("movie", "Movies", "film", listOf("video", "clapperboard", "tv", "ticket", "ticket-simple", "ticket-alt")),
        ListIcon("game", "Games", "gamepad", listOf("dice", "dice-d6", "chess", "chess-board", "chess-knight", "puzzle-piece", "ghost", "robot")),
        ListIcon("photo", "Photos", "camera", listOf("camera-retro", "camera-alt", "image", "images", "photo-film", "photo-video")),
        ListIcon("art", "Art", "palette", listOf("paint-roller", "brush", "paintbrush", "paint-brush", "fill-drip", "swatchbook", "droplet", "tint")),
        ListIcon("crafts", "Crafts", "scissors", listOf("cut", "ruler", "pen-ruler", "pencil-ruler", "ruler-combined", "tape")),
        ListIcon("school", "School", "graduation-cap", listOf("school", "chalkboard", "chalkboard-user", "chalkboard-teacher", "user-graduate", "pencil", "pencil-alt", "pen")),
        ListIcon("tools", "Tools", "screwdriver-wrench", listOf("tools", "wrench", "toolbox", "hammer", "screwdriver", "gear", "cog", "gears", "cogs", "trowel")),
        ListIcon("electronics", "Electronics", "laptop", listOf("computer", "desktop", "display", "tablet", "tablet-screen-button", "tablet-alt", "mobile", "mobile-screen", "mobile-screen-button", "mobile-alt", "plug", "hard-drive", "hdd", "keyboard", "computer-mouse", "mouse", "microchip", "server", "wifi")),
        ListIcon("batteries", "Batteries", "battery-full", listOf("battery-half", "battery-three-quarters", "battery-quarter", "battery-empty", "battery", "battery-4", "car-battery", "bolt")),
        ListIcon("bulbs", "Light bulbs", "lightbulb", listOf("lamp")),
        ListIcon("keys", "Keys", "key", listOf("lock", "unlock", "lock-open", "door-closed", "door-open")),
        ListIcon("home", "Home", "house", listOf("home", "house-chimney", "home-lg", "home-alt", "house-user", "building", "warehouse")),
        ListIcon("furniture", "Furniture", "couch", listOf("chair", "bed", "bath", "rug", "sink", "toilet")),
        ListIcon("kitchen", "Kitchen", "kitchen-set", listOf("blender", "utensils", "mug-hot", "mug-saucer", "coffee", "bowl-food", "plate-wheat", "kitchen", "jar", "fire-burner")),
        ListIcon("plants", "Plants", "seedling", listOf("leaf", "tree", "clover", "spa", "plant-wilt", "sun-plant-wilt", "pagelines", "lemon", "apple-whole", "carrot")),
        ListIcon("pets", "Pets", "paw", listOf("dog", "cat", "fish", "horse", "dove", "crow", "kiwi-bird", "bone", "frog", "spider", "hippo", "otter", "shrimp")),
        ListIcon("baby", "Baby", "baby-carriage", listOf("baby", "child", "children", "carriage-baby", "child-reaching")),
        ListIcon("clothes", "Clothes", "shirt", listOf("tshirt", "socks", "vest", "user-tie", "hat-cowboy", "mitten", "glasses", "shoe-prints", "bag-shopping", "shopping-bag")),
        ListIcon("jewelry", "Jewelry", "gem", listOf("ring", "crown")),
        ListIcon("gifts", "Gifts", "gift", listOf("gifts", "cake-candles", "birthday-cake", "holly-berry", "candy-cane")),
        ListIcon("cars", "Cars", "car", listOf("car-side", "car-rear", "truck", "truck-pickup", "motorcycle", "van-shuttle", "shuttle-van", "gas-pump", "oil-can", "caravan", "trailer")),
        ListIcon("bikes", "Bikes", "bicycle", listOf("person-biking", "biking")),
        ListIcon("travel", "Travel", "suitcase", listOf("suitcase-rolling", "plane", "plane-departure", "map", "map-location-dot", "globe", "earth-americas", "luggage-cart")),
        ListIcon("outdoors", "Outdoors", "person-hiking", listOf("hiking", "campground", "tent", "mountain", "mountain-sun", "compass", "fire", "fire-flame-curved", "binoculars", "fish-fins")),
        ListIcon("sports", "Sports", "dumbbell", listOf("futbol", "football", "basketball", "baseball", "baseball-ball", "volleyball", "table-tennis-paddle-ball", "table-tennis", "golf-ball-tee", "golf-ball", "hockey-puck", "person-running", "running", "person-swimming", "swimmer", "person-skiing", "skiing", "medal", "trophy")),
        ListIcon("wine", "Wine", "wine-bottle", listOf("wine-glass", "wine-glass-empty", "wine-glass-alt", "champagne-glasses", "glass-cheers", "beer-mug-empty", "beer", "martini-glass", "glass-martini", "martini-glass-citrus", "cocktail", "whiskey-glass", "glass-whiskey", "bottle-water")),
        ListIcon("firstaid", "First aid", "kit-medical", listOf("first-aid", "medkit", "briefcase-medical", "pills", "capsules", "prescription-bottle", "prescription-bottle-medical", "syringe", "notes-medical", "stethoscope", "heart-pulse", "heartbeat", "band-aid", "bandage", "tablets", "tooth")),
        ListIcon("documents", "Documents", "file-lines", listOf("file", "file-alt", "file-contract", "file-signature", "folder", "folder-open", "file-pdf", "passport", "id-card", "id-badge", "envelope")),
        ListIcon("receipts", "Receipts", "receipt", listOf("file-invoice", "file-invoice-dollar", "money-bill", "money-bill-wave", "cash-register", "basket-shopping", "shopping-basket", "cart-shopping", "shopping-cart")),
        ListIcon("warranties", "Warranties", "shield-halved", listOf("shield", "shield-alt", "shield-heart", "shield-check", "certificate", "award", "stamp")),
        ListIcon("money", "Money", "piggy-bank", listOf("coins", "wallet", "sack-dollar", "dollar-sign", "dollar", "money-check", "money-check-dollar", "credit-card", "landmark", "euro-sign", "sterling-sign", "chart-line")),
        ListIcon("boxes", "Boxes", "box-archive", listOf("archive", "box", "boxes", "box-open", "boxes-stacked", "boxes-alt", "dolly", "truck-ramp-box", "pallet", "cubes")),
        ListIcon("checklist", "Checklist", "list-check", listOf("tasks", "list", "list-ul", "list-ol", "clipboard-list", "clipboard-check", "clipboard", "check-double", "square-check", "check-square")),
        ListIcon("dates", "Dates", "calendar-days", listOf("calendar", "calendar-alt", "calendar-check", "calendar-day", "calendar-week", "clock", "stopwatch", "hourglass", "hourglass-half", "bell")),
        ListIcon("places", "Places", "location-dot", listOf("map-marker", "map-marker-alt", "location-pin", "thumbtack", "map-pin", "signs-post", "map-signs", "city")),
        ListIcon("people", "People", "users", listOf("user", "user-group", "user-friends", "address-book", "address-card", "people-group", "people-roof", "person", "people-arrows")),
        ListIcon("favorites", "Favorites", "star", listOf("heart", "thumbs-up", "face-smile", "smile", "flag", "trophy-star")),
    )

    private val BY_ID = ALL.associateBy { it.id }

    // Font Awesome names, without fa-, to Basil's icons: each icon's own name first, then the aliases
    private val BY_FA: Map<String, ListIcon> = buildMap {
        ALL.forEach { put(it.fa, it) }
        ALL.forEach { icon -> icon.aliases.forEach { putIfAbsent(it, icon) } }
    }

    fun byId(id: String?): ListIcon? = id?.let { BY_ID[it] }

    /**
     * The Basil icon a list's icon_css_class names: the first Font Awesome name in it that Basil
     * knows ("fa-solid fa-book", "fas fa-book-open"), or a Basil icon's own id. Null for none, and
     * for a class Basil has no icon for: the list keeps the plain list icon.
     */
    fun fromClass(cssClass: String?): ListIcon? {
        val tokens = cssClass?.trim()?.lowercase(Locale.ROOT)?.split(Regex("\\s+")).orEmpty().filter { it.isNotEmpty() }
        tokens.forEach { token -> if (token.startsWith("fa-")) BY_FA[token.removePrefix("fa-")]?.let { return it } }
        return tokens.firstNotNullOfOrNull { BY_ID[it] }
    }

    /**
     * What to save as icon_css_class when the list's icon is now [chosen] (a Basil id, null for
     * none) and was saved as [current]. Null when nothing changes: a class read as the same icon
     * stays as it is, so a Font Awesome class set in Grocy isn't rewritten. None saves "".
     */
    fun classToSave(chosen: String?, current: String?): String? {
        val now = byId(chosen)
        if (now?.id == fromClass(current)?.id) return null
        return now?.cssClass ?: ""
    }
}
