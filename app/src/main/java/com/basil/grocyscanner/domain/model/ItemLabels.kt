package com.basil.grocyscanner.domain.model

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.Locale

/** A change to an item's code: a pre-printed sticker's, its entity's next number, or none. */
sealed interface ItemCodeChange {
    data class Sticker(val code: String) : ItemCodeChange
    data object Number : ItemCodeChange
    data object Remove : ItemCodeChange
}

/** An entity's code prefix and next number, as typed in its sheet. */
data class EntityNumbering(
    val prefix: String,
    val next: String,
    // Whether its cards show the items' codes; null where the server has no such setting, so it isn't sent
    val codesOnCards: Boolean? = null,
    // Whether its items print labels (label_switch); null where the server has no such setting
    val printLabels: Boolean? = null,
) {
    /** What stops it being saved, as the message to show; null when it can be. */
    fun problem(): String? = ItemLabels.prefixProblem(prefix) ?: ItemLabels.nextProblem(next)
}

/** An item a scanned code found, with the entity it's in. */
data class FoundItem(val entityId: Int, val entityLabel: String, val item: EntityItem)

/**
 * Item labels for custom entities, library style (Basil Server's item_labels): each item can carry
 * one code of its own, a sticker's or its entity's next number (BK-0001), printed on its label and
 * scanned to find it again. These are the server's rules, checked before asking it.
 */
object ItemLabels {

    private val PREFIX = Regex("^[A-Z0-9]{1,8}$")
    // Printable, no spaces, short enough for a label
    private val CODE = Regex("^[\\x21-\\x7e]{1,64}$")

    /** Pictures and files don't print on a label; any other field can. */
    fun canBeOnLabel(type: String): Boolean = type != UserField.IMAGE && type != UserField.FILE

    /** A prefix as the server keeps it: "bk-" is BK. Empty turns numbering off. */
    fun cleanPrefix(typed: String): String = typed.trim().trimEnd('-').trim().uppercase(Locale.ROOT)

    /** What's wrong with a typed prefix, as the message to show; null when it's fine (empty is). */
    fun prefixProblem(typed: String): String? {
        val prefix = cleanPrefix(typed)
        return if (prefix.isEmpty() || PREFIX.matches(prefix)) null else "A code prefix is 1 to 8 letters or digits, like BK."
    }

    /** What's wrong with a typed next number; null when it's a whole number from 1. */
    fun nextProblem(typed: String): String? {
        val n = typed.trim().toIntOrNull() ?: return "The next number must be a whole number."
        return if (n < 1) "The next number must be 1 or more." else null
    }

    /** The code numbered [number] under [prefix]: BK-0001. */
    fun formatCode(prefix: String, number: Int): String = String.format(Locale.ROOT, "%s-%04d", prefix, number)

    /** The hint under the prefix: how new items will be numbered, with what was typed. */
    fun numberingHint(typedPrefix: String, typedNext: String): String {
        val prefix = cleanPrefix(typedPrefix)
        if (prefix.isEmpty()) return "Empty: new items aren't numbered, and each can take a sticker's code."
        val next = typedNext.trim().toIntOrNull()?.takeIf { it >= 1 } ?: 1
        return "New items are numbered ${formatCode(prefix, next)}, ${formatCode(prefix, next + 1)}…"
    }

    /**
     * The entity's numbering for PUT /objects/userentities/{id}: no prefix is null. Whether its cards
     * show codes goes only when [codesOnCards] says, to a server that has the setting.
     */
    fun entityFields(typedPrefix: String, typedNext: String, codesOnCards: Boolean? = null, printLabels: Boolean? = null): Map<String, JsonElement> {
        val prefix = cleanPrefix(typedPrefix)
        return buildMap {
            put("code_prefix", if (prefix.isEmpty()) JsonNull else JsonPrimitive(prefix))
            typedNext.trim().toIntOrNull()?.takeIf { it >= 1 }?.let { put("code_next", JsonPrimitive(it)) }
            codesOnCards?.let { put("codes_on_cards", JsonPrimitive(if (it) 1 else 0)) }
            printLabels?.let { put("print_labels", JsonPrimitive(if (it) 1 else 0)) }
        }
    }

    /** A field's Print on label as saved: only to a server that has it, and off for pictures and files. */
    fun savedOnLabel(draft: FieldDraft, itemLabels: Boolean): Map<String, JsonElement> =
        if (itemLabels) mapOf("on_label" to JsonPrimitive(if (draft.onLabel && draft.canBeOnLabel) 1 else 0)) else emptyMap()

    /** What's wrong with a sticker's code as typed or scanned; null when the server may take it. */
    fun stickerProblem(typed: String): String? {
        val code = typed.trim()
        return when {
            code.isEmpty() -> "Scan or type the sticker's code."
            code.any { it.isWhitespace() } -> "A code has no spaces."
            code.startsWith("grcy:", ignoreCase = true) -> "Codes starting grcy: are grocy's own labels."
            !CODE.matches(code) -> "A code is 1 to 64 letters, digits or symbols."
            else -> null
        }
    }

    /** PUT /basil/items/{id}/code's body: {"code": "..."}, {} for the next number, {"code": null} for none. */
    fun codeBody(change: ItemCodeChange): JsonObject = when (change) {
        is ItemCodeChange.Sticker -> JsonObject(mapOf("code" to JsonPrimitive(change.code.trim())))
        ItemCodeChange.Number -> JsonObject(emptyMap())
        ItemCodeChange.Remove -> JsonObject(mapOf("code" to JsonNull))
    }

    /**
     * Whether [entity] has issued labels under its prefix (an item coded BK-...), so the prefix is
     * fixed, as Basil Server holds it. With its items not loaded, a next number past 1 says so.
     */
    fun prefixIssued(entity: UserEntity, items: List<EntityItem>?): Boolean {
        val prefix = entity.codePrefix?.takeIf { it.isNotBlank() } ?: return false
        if (items == null) return entity.codeNext > 1
        return items.any { it.code?.startsWith("$prefix-", ignoreCase = true) == true }
    }

    /** Whether Give it a number fits: it has no code yet, and its entity numbers items. */
    fun canNumber(entity: UserEntity, item: EntityItem?): Boolean =
        item != null && item.code.isNullOrBlank() && !entity.codePrefix.isNullOrBlank()

    /**
     * Whether a scanned code could be an item's, once no product has it: grocy's own grcy: labels
     * never are, and a code has no spaces.
     */
    fun mayBeItemCode(scanned: String): Boolean {
        val code = scanned.trim()
        return code.isNotEmpty() && code.none { it.isWhitespace() } && !code.startsWith("grcy:", ignoreCase = true)
    }
}
