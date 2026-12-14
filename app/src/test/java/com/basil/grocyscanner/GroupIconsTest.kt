package com.basil.grocyscanner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.BakeryDining
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DinnerDining
import androidx.compose.material.icons.outlined.Eco
import androidx.compose.material.icons.outlined.Egg
import androidx.compose.material.icons.outlined.FoodBank
import androidx.compose.material.icons.outlined.Icecream
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.outlined.LocalDrink
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.RamenDining
import androidx.compose.material.icons.outlined.SetMeal
import androidx.compose.material.icons.outlined.SoupKitchen
import androidx.compose.material.icons.outlined.WineBar
import com.basil.grocyscanner.ui.inventory.GroupIcons
import org.junit.Assert.assertEquals
import org.junit.Test

class GroupIconsTest {

    @Test
    fun `the groups Basil was modelled on each get their own icon`() {
        mapOf(
            "Dairy & Refrigerated" to Icons.Outlined.Egg,
            "Fresh Meat & Seafood" to Icons.Outlined.SetMeal,
            "Fresh Produce" to Icons.Outlined.Eco,
            "Pantry & Baking" to Icons.Outlined.FoodBank,
            "Beverages & Coffee" to Icons.Outlined.LocalCafe,
            "Snacks & Sweets" to Icons.Outlined.Cookie,
            "Frozen Foods" to Icons.Outlined.AcUnit,
            "Household & Cleaning" to Icons.Outlined.CleaningServices,
            "Pet & Aquarium Care" to Icons.Outlined.Pets,
            "Meal Kits & Prepped" to Icons.Outlined.DinnerDining,
            "Bakery & Bread" to Icons.Outlined.BakeryDining,
            "Dry Grains & Pasta" to Icons.Outlined.RamenDining,
            "Canned & Jarred Goods" to Icons.Outlined.SoupKitchen,
        ).forEach { (name, icon) -> assertEquals(name, icon.name, GroupIcons.forName(name).name) }
    }

    @Test
    fun `other likely names match by word, and anything else is a plain category`() {
        assertEquals(Icons.Outlined.Icecream.name, GroupIcons.forName("Frozen desserts & ice cream").name)
        assertEquals(Icons.Outlined.Cookie.name, GroupIcons.forName("Candy").name) // not canned
        assertEquals(Icons.Outlined.LocalDrink.name, GroupIcons.forName("drinks").name)
        assertEquals(Icons.Outlined.WineBar.name, GroupIcons.forName("Wine & Spirits").name)
        assertEquals(Icons.Outlined.Category.name, GroupIcons.forName("Ungrouped").name)
        // "tea" only at the start of a word: not the coffee cup for steak
        assertEquals(Icons.Outlined.Category.name, GroupIcons.forName("Steak night").name)
    }
}
