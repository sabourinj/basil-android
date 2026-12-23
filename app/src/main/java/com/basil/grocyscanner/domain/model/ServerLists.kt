package com.basil.grocyscanner.domain.model

import java.text.NumberFormat
import java.util.Locale

/** A quantity unit, as Settings lists and edits it: [description] is plain text. */
data class QuantityUnit(
    val id: Int,
    val name: String,
    val plural: String = "",
    val description: String = "",
)

/** 1 [fromId] is [factor] [toId], for one product ([productId]) or, null, every product. */
data class UnitConversion(
    val id: Int,
    val productId: Int?,
    val fromId: Int,
    val toId: Int,
    val factor: Double,
)

/** A shopping list or a store: a name, and a store's plain-text [description]. */
data class NamedEntry(val id: Int, val name: String, val description: String = "")

/**
 * Who is signed in to Basil Server, from /api/admin/me: an admin sees the Server admin page row,
 * and Your API keys lists [userId]'s keys. [actingBy] names the admin behind an Act as.
 */
data class ServerAccount(
    val isAdmin: Boolean,
    val userId: Int?,
    val publicUrl: String?,
    val actingBy: String? = null,
    // The signed-in user's name, or the one acted as
    val userName: String? = null,
)

/** An API key as Basil Server lists it, without its secret: [preview] is "****" and its last four characters. */
data class ApiKeyInfo(
    val id: Int,
    val description: String?,
    val userId: Int,
    val keyType: String,
    val lastUsed: String?,
    val preview: String,
)

/** One of your API keys: its name, last four characters and when it was last used; [thisDevice] is the key Basil uses here. */
data class ApiKeyEntry(
    val id: Int,
    val name: String,
    val preview: String,
    val lastUsed: String?,
    val thisDevice: Boolean,
)

/**
 * Grocy's lists that Settings edits besides locations, groups and meals, as Basil Web shows them:
 * quantity units, unit conversions, shopping lists and stores; and on Basil Server, the account.
 */
data class ServerLists(
    val units: List<QuantityUnit> = emptyList(),
    val conversions: List<UnitConversion> = emptyList(),
    val shoppingLists: List<NamedEntry> = emptyList(),
    val stores: List<NamedEntry> = emptyList(),
    val account: ServerAccount? = null,
    val loaded: Boolean = false,
) {
    /** By name, as Settings lists them. */
    val sortedUnits: List<QuantityUnit> get() = units.sortedBy { it.name.lowercase() }

    /** The conversions for every product; the ones for a single product are kept with it. */
    val sharedConversions: List<UnitConversion> get() = conversions.filter { it.productId == null }

    val productConversionCount: Int get() = conversions.count { it.productId != null }

    /** A unit's name, plural when [amount] isn't 1; null for a unit not on the server. */
    fun unitName(id: Int, amount: Double = 1.0): String? =
        units.firstOrNull { it.id == id }?.let { if (amount == 1.0 || it.plural.isBlank()) it.name else it.plural }

    /** "1 Pack = 6 Cans", as Basil Web writes a conversion. */
    fun conversionText(c: UnitConversion): String =
        "1 ${unitName(c.fromId) ?: "?"} = ${formatAmount(c.factor)} ${unitName(c.toId, c.factor) ?: "?"}"

    companion object {
        /** An amount without trailing zeros: 6, 0.5, 1.25. */
        fun formatAmount(value: Double, locale: Locale = Locale.getDefault()): String =
            NumberFormat.getNumberInstance(locale).apply { maximumFractionDigits = 3 }.format(value)

        /** What a unit's row says under its name: its plural, when that's different. */
        fun pluralLabel(unit: QuantityUnit): String? =
            unit.plural.takeIf { it.isNotBlank() && it != unit.name }?.let { "Plural: $it" }

        /** Why a conversion can't be saved, or null: two different units and an amount above 0. */
        fun conversionProblem(fromId: Int?, toId: Int?, factor: Double?): String? = when {
            fromId == null || toId == null -> "Pick both units."
            fromId == toId -> "Pick two different units."
            factor == null || factor.isNaN() || factor <= 0.0 -> "Give how many, above 0."
            else -> null
        }

        /**
         * Basil Server's admin page, at the server's root: the public address its admin set, else the
         * address this device connected to. Null when neither is known.
         */
        fun adminAddress(publicUrl: String?, serverUrl: String?): String? {
            fun root(url: String) = url.trim().trimEnd('/').removeSuffix("/api").trimEnd('/')
            publicUrl?.takeIf { it.isNotBlank() }?.let { return root(it) + "/" }
            return serverUrl?.takeIf { it.isNotBlank() }?.let { root(it) + "/" }
        }

        /**
         * The keys that are [userId]'s own (an admin's list has everyone's), as Basil Web lists them:
         * only ordinary keys, the one ending in [deviceKeyEnding] marked as this device's.
         */
        fun yourKeys(keys: List<ApiKeyInfo>, userId: Int?, deviceKeyEnding: String?): List<ApiKeyEntry> = keys
            .filter { it.userId == userId && it.keyType == "default" }
            .map { key ->
                ApiKeyEntry(
                    id = key.id,
                    name = key.description?.takeIf { it.isNotBlank() } ?: "Untitled key",
                    preview = key.preview,
                    lastUsed = key.lastUsed,
                    thisDevice = !deviceKeyEnding.isNullOrBlank() && key.preview == "****" + deviceKeyEnding.takeLast(4),
                )
            }

        /** "last used 3/14/26", or "last used never", from the server's "2026-03-14 09:30:00". */
        fun lastUsedLabel(lastUsed: String?, locale: Locale = Locale.getDefault()): String {
            val day = lastUsed?.trim()?.takeIf { it.length >= 10 }?.let {
                runCatching { java.time.LocalDate.parse(it.substring(0, 10)) }.getOrNull()
            } ?: return "last used never"
            val format = java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.SHORT).withLocale(locale)
            return "last used " + day.format(format)
        }
    }
}
