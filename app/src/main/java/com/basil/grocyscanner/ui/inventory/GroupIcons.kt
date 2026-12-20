package com.basil.grocyscanner.ui.inventory

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.BreakfastDining
import androidx.compose.material.icons.outlined.Cake
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Celebration
import androidx.compose.material.icons.outlined.ChildCare
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.DinnerDining
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Egg
import androidx.compose.material.icons.outlined.FoodBank
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Icecream
import androidx.compose.material.icons.outlined.KebabDining
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Liquor
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.LocalLaundryService
import androidx.compose.material.icons.outlined.LocalPizza
import androidx.compose.material.icons.outlined.Medication
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RamenDining
import androidx.compose.material.icons.outlined.RiceBowl
import androidx.compose.material.icons.outlined.SetMeal
import androidx.compose.material.icons.outlined.Soap
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material.icons.outlined.SportsBar
import androidx.compose.material.icons.outlined.TakeoutDining
import androidx.compose.material.icons.outlined.Toys
import androidx.compose.material.icons.outlined.WineBar
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * An icon for a Grocy product group, guessed from its name. Groups are whatever the
 * household calls them, so this reads the name for the words a group is likely to be
 * about. Rules are tried in order and the first match wins, so a name covering two things
 * ("Fresh Meat & Seafood", "Pantry & Baking") gets the earlier rule's icon. Anything
 * unrecognised gets the plain category icon.
 */
object GroupIcons {

    /** Stock's Leftovers group: the takeout box leftovers use for pictures. */
    val LEFTOVERS: ImageVector get() = Icons.Outlined.TakeoutDining

    fun forName(name: String): ImageVector =
        RULES.firstOrNull { (pattern, _) -> pattern.containsMatchIn(name) }?.second ?: Icons.Outlined.Category

    // Each pattern matches at the start of a word: "can" is canned goods, not candy
    private fun words(vararg stems: String) =
        Regex("""\b(${stems.joinToString("|")})""", RegexOption.IGNORE_CASE)

    private val RULES: List<Pair<Regex, ImageVector>> = listOf(
        // Before anything they'd otherwise be read as: frozen fish is frozen, pet fish is a pet
        words("ice ?cream", "gelato", "popsicle") to Icons.Outlined.Icecream,
        words("frozen", "freez") to Icons.Outlined.AcUnit,
        words("pets?\\b", "dogs?\\b", "cats?\\b", "aquarium", "bird ?seed", "litter") to Icons.Outlined.Pets,
        words("baby", "babies", "infant", "diaper", "nappy", "nappies", "formula") to Icons.Outlined.ChildCare,
        words("laundry", "detergent") to Icons.Outlined.LocalLaundryService,
        words("household", "clean", "paper goods", "paper products", "toilet paper", "tissue", "trash bags?") to
            Icons.Outlined.CleaningServices,
        words("health", "medic", "pharma", "vitamin", "supplement", "first aid") to Icons.Outlined.Medication,
        words("personal care", "toiletr", "hygiene", "beauty", "cosmetic", "bath", "soap", "shampoo") to Icons.Outlined.Soap,

        // Food, freshest first
        words("seafood", "fish", "shellfish") to Icons.Outlined.SetMeal,
        words("meat", "poultry", "chicken", "beef", "pork", "deli", "cold cuts", "butcher", "charcuterie") to
            Icons.Outlined.KebabDining,
        words("produce", "fruit", "veg", "salad", "greens", "herbs?\\b") to Icons.Outlined.Eco,
        words("dairy", "milk", "cheese", "yogh?urt", "eggs?\\b", "butter") to Icons.Outlined.Egg,
        words("refrigerat", "fridge", "chilled") to Icons.Outlined.Kitchen,

        // Drinks
        words("coffee", "tea\\b", "teas\\b", "espresso") to Icons.Outlined.LocalCafe,
        words("wine", "liquor", "spirits", "alcohol", "booze") to Icons.Outlined.WineBar,
        words("beer", "cider", "brew") to Icons.Outlined.SportsBar,
        words("beverage", "drink", "juice", "soda", "pop\\b", "water") to Icons.Outlined.LocalDrink,

        // Shelf food
        words("snack", "chips", "crisps", "cracker", "candy", "candies", "sweets", "dessert", "cookie", "chocolate", "treats?\\b") to
            Icons.Outlined.Cookie,
        words("bakery", "bread", "bagel", "pastr", "buns?\\b", "rolls?\\b", "tortilla") to Icons.Outlined.BakeryDining,
        words("breakfast", "cereal") to Icons.Outlined.BreakfastDining,
        words("pasta", "noodle", "ramen") to Icons.Outlined.RamenDining,
        words("grain", "rice", "oats?\\b", "quinoa", "beans?\\b", "legume", "lentil") to Icons.Outlined.RiceBowl,
        words("cann?(ed|s)?\\b", "tinned", "tins?\\b", "jar", "soup") to Icons.Outlined.SoupKitchen,
        words("condiment", "sauce", "spice", "season", "dressing", "oils?\\b", "vinegar") to Icons.Outlined.Liquor,
        words("pantry", "dry goods", "staples", "flour", "sugar") to Icons.Outlined.FoodBank,
        words("bak(e|ing)", "cake") to Icons.Outlined.Cake,
        words("pizza") to Icons.Outlined.LocalPizza,
        words("meal", "prep", "ready", "leftover", "prepared", "entree", "dinner") to Icons.Outlined.DinnerDining,
        words("international", "ethnic", "world", "asian", "mexican", "latin", "indian") to Icons.Outlined.Public,

        // Not food
        words("garden", "plants?\\b", "lawn", "outdoor") to Icons.Outlined.Yard,
        words("tools?\\b", "hardware") to Icons.Outlined.Handyman,
        words("electronic", "batter(y|ies)") to Icons.Outlined.Devices,
        words("toys?\\b", "kids") to Icons.Outlined.Toys,
        words("party", "celebrat", "holiday", "gift") to Icons.Outlined.Celebration,
    )
}
