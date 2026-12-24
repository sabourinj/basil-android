package com.basil.grocyscanner.domain.model

import com.basil.grocyscanner.data.remote.RecentProductDto
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * One product on Recently added (Basil Server's /basil/products/recent): made since someone last looked
 * it over, with the fields the page can fix, and when, who and how it was made.
 */
data class RecentProduct(
    val id: Int,
    val name: String,
    val brand: String?,
    val productGroupId: Int?,
    val locationId: Int?,
    val pictureFileName: String?,
    val created: LocalDateTime?,
    val createdByName: String?,
    val createdVia: String?,
)

/** A fix in progress on Recently added: what the fields say now. Saving it takes the product off the list. */
data class RecentFix(
    val productId: Int,
    val name: String,
    val brand: String,
    val productGroupId: Int?,
    val locationId: Int?,
    // A new picture, already shrunk to a JPEG; null keeps the one it has
    val picture: ByteArray? = null,
) {
    override fun equals(other: Any?): Boolean = other is RecentFix && productId == other.productId && name == other.name &&
        brand == other.brand && productGroupId == other.productGroupId && locationId == other.locationId &&
        picture.contentEquals(other.picture)

    override fun hashCode(): Int = listOf(productId, name, brand, productGroupId, locationId, picture?.contentHashCode()).hashCode()
}

/** Recently added's words and rules, as Basil Web's recent.js has them. */
object RecentlyAdded {

    fun from(dto: RecentProductDto): RecentProduct = RecentProduct(
        id = dto.id,
        name = dto.name,
        brand = dto.brand?.trim()?.takeIf { it.isNotEmpty() },
        productGroupId = dto.productGroupId,
        locationId = dto.locationId,
        pictureFileName = dto.pictureFileName?.takeIf { it.isNotBlank() },
        created = parse(dto.created),
        createdByName = dto.createdByName?.takeIf { it.isNotBlank() },
        createdVia = dto.createdVia?.takeIf { it.isNotBlank() },
    )

    private fun parse(stamp: String): LocalDateTime? =
        runCatching { LocalDateTime.parse(stamp.trim().replace(' ', 'T')) }.getOrNull()

    /** "Today, 3:15 PM", "Yesterday, 9:02 AM", "Dec 18, 3:15 PM" (with the year when it isn't this one). */
    fun whenText(at: LocalDateTime?, today: LocalDate = LocalDate.now(), locale: Locale = Locale.getDefault()): String {
        at ?: return ""
        val time = at.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale))
        val day = when (ChronoUnit.DAYS.between(at.toLocalDate(), today)) {
            0L -> "Today"
            1L -> "Yesterday"
            else -> at.format(DateTimeFormatter.ofPattern(if (at.year == today.year) "MMM d" else "MMM d, yyyy", locale))
        }
        return "$day, $time"
    }

    /** What it is: brand · group · location, the group said to be missing when it is. */
    fun details(product: RecentProduct, groupName: (Int) -> String?, locationName: (Int) -> String?): String =
        listOfNotNull(
            product.brand,
            product.productGroupId?.let(groupName)?.takeIf { it.isNotBlank() } ?: "No group",
            product.locationId?.let(locationName)?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")

    /** Where it came from: when · who · how they were connected. */
    fun origin(product: RecentProduct, today: LocalDate = LocalDate.now(), locale: Locale = Locale.getDefault()): String =
        listOf(whenText(product.created, today, locale), product.createdByName.orEmpty(), product.createdVia.orEmpty())
            .filter { it.isNotBlank() }
            .joinToString(" · ")

    /** The fix as it starts: what the product has. */
    fun startFix(product: RecentProduct) = RecentFix(product.id, product.name, product.brand.orEmpty(), product.productGroupId, product.locationId)

    /**
     * The product fields a fix changes, for PUT /objects/products: only what differs, a cleared brand or group
     * as null. Empty when nothing changed (saving then only marks it fine). Null when the name is blank.
     */
    fun changes(product: RecentProduct, fix: RecentFix): Map<String, Any?>? {
        val name = fix.name.trim()
        if (name.isEmpty()) return null
        val brand = fix.brand.trim()
        return buildMap {
            if (name != product.name) put("name", name)
            if (brand != product.brand.orEmpty()) put("brand", brand.ifEmpty { null })
            if (fix.productGroupId != product.productGroupId) put("product_group_id", fix.productGroupId)
            if (fix.locationId != product.locationId && fix.locationId != null) put("location_id", fix.locationId)
        }
    }

    /** What the toast says once [ids] are marked fine. */
    fun fineText(ids: List<Int>, products: List<RecentProduct>): String {
        val one = ids.singleOrNull()?.let { id -> products.firstOrNull { it.id == id } }
        return if (one != null) "${one.name} looks fine" else "${ids.size} marked fine"
    }

    /** More's subtitle for the page. */
    fun subtitle(count: Int): String = if (count > 0) "$count to look over" else "New products to look over"
}
