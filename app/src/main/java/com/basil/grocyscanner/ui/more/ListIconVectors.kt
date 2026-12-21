package com.basil.grocyscanner.ui.more

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.automirrored.outlined.Notes
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.ChildFriendly
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Hiking
import androidx.compose.material.icons.filled.House
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Kitchen
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Luggage
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PedalBike
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.WineBar
import androidx.compose.material.icons.filled.Yard
import androidx.compose.material.icons.outlined.BatteryFull
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.Checkroom
import androidx.compose.material.icons.outlined.ChildFriendly
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.House
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Kitchen
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Luggage
import androidx.compose.material.icons.outlined.MedicalServices
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PedalBike
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Pets
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WineBar
import androidx.compose.material.icons.outlined.Yard
import androidx.compose.ui.graphics.vector.ImageVector
import com.basil.grocyscanner.domain.model.ListIcons

/** A list icon as drawn: filled where it's chosen (a selected tab), outlined where it isn't. */
data class ListIconPair(val filled: ImageVector, val outlined: ImageVector)

/** The Material icons for Basil's list icons (ListIcons), the ones Basil Web draws too. */
object ListIconVectors {

    /** A list with no icon of its own, or one Basil doesn't know. */
    val PLAIN = ListIconPair(Icons.AutoMirrored.Filled.Notes, Icons.AutoMirrored.Outlined.Notes)

    private val BY_ID: Map<String, ListIconPair> = mapOf(
        "book" to ListIconPair(Icons.Filled.Book, Icons.Outlined.Book),
        "music" to ListIconPair(Icons.Filled.MusicNote, Icons.Outlined.MusicNote),
        "movie" to ListIconPair(Icons.Filled.Movie, Icons.Outlined.Movie),
        "game" to ListIconPair(Icons.Filled.SportsEsports, Icons.Outlined.SportsEsports),
        "photo" to ListIconPair(Icons.Filled.PhotoCamera, Icons.Outlined.PhotoCamera),
        "art" to ListIconPair(Icons.Filled.Palette, Icons.Outlined.Palette),
        "crafts" to ListIconPair(Icons.Filled.ContentCut, Icons.Outlined.ContentCut),
        "school" to ListIconPair(Icons.Filled.School, Icons.Outlined.School),
        "tools" to ListIconPair(Icons.Filled.Handyman, Icons.Outlined.Handyman),
        "electronics" to ListIconPair(Icons.Filled.Devices, Icons.Outlined.Devices),
        "batteries" to ListIconPair(Icons.Filled.BatteryFull, Icons.Outlined.BatteryFull),
        "bulbs" to ListIconPair(Icons.Filled.Lightbulb, Icons.Outlined.Lightbulb),
        "keys" to ListIconPair(Icons.Filled.Key, Icons.Outlined.Key),
        "home" to ListIconPair(Icons.Filled.House, Icons.Outlined.House),
        "furniture" to ListIconPair(Icons.Filled.Chair, Icons.Outlined.Chair),
        "kitchen" to ListIconPair(Icons.Filled.Kitchen, Icons.Outlined.Kitchen),
        "plants" to ListIconPair(Icons.Filled.Yard, Icons.Outlined.Yard),
        "pets" to ListIconPair(Icons.Filled.Pets, Icons.Outlined.Pets),
        "baby" to ListIconPair(Icons.Filled.ChildFriendly, Icons.Outlined.ChildFriendly),
        "clothes" to ListIconPair(Icons.Filled.Checkroom, Icons.Outlined.Checkroom),
        "jewelry" to ListIconPair(Icons.Filled.Diamond, Icons.Outlined.Diamond),
        "gifts" to ListIconPair(Icons.Filled.CardGiftcard, Icons.Outlined.CardGiftcard),
        "cars" to ListIconPair(Icons.Filled.DirectionsCar, Icons.Outlined.DirectionsCar),
        "bikes" to ListIconPair(Icons.Filled.PedalBike, Icons.Outlined.PedalBike),
        "travel" to ListIconPair(Icons.Filled.Luggage, Icons.Outlined.Luggage),
        "outdoors" to ListIconPair(Icons.Filled.Hiking, Icons.Outlined.Hiking),
        "sports" to ListIconPair(Icons.Filled.FitnessCenter, Icons.Outlined.FitnessCenter),
        "wine" to ListIconPair(Icons.Filled.WineBar, Icons.Outlined.WineBar),
        "firstaid" to ListIconPair(Icons.Filled.MedicalServices, Icons.Outlined.MedicalServices),
        "documents" to ListIconPair(Icons.Filled.Description, Icons.Outlined.Description),
        "receipts" to ListIconPair(Icons.Filled.Receipt, Icons.Outlined.Receipt),
        "warranties" to ListIconPair(Icons.Filled.VerifiedUser, Icons.Outlined.VerifiedUser),
        "money" to ListIconPair(Icons.Filled.Savings, Icons.Outlined.Savings),
        "boxes" to ListIconPair(Icons.Filled.Inventory2, Icons.Outlined.Inventory2),
        "checklist" to ListIconPair(Icons.Filled.Checklist, Icons.Outlined.Checklist),
        "dates" to ListIconPair(Icons.Filled.Event, Icons.Outlined.Event),
        "places" to ListIconPair(Icons.Filled.Place, Icons.Outlined.Place),
        "people" to ListIconPair(Icons.Filled.People, Icons.Outlined.People),
        "favorites" to ListIconPair(Icons.Filled.Star, Icons.Outlined.Star),
    )

    /** The icons for Basil icon [id]; the plain list icon for none. */
    fun of(id: String?): ListIconPair = id?.let { BY_ID[it] } ?: PLAIN

    /** The icons for a list whose icon_css_class is [cssClass]. */
    fun forClass(cssClass: String?): ListIconPair = of(ListIcons.fromClass(cssClass)?.id)
}
