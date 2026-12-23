package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.FieldLookupSetting
import com.basil.grocyscanner.domain.model.Person
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import com.basil.grocyscanner.domain.model.FoundItem

/** Turns Grocy's custom entities, their userfields and items into what their pages show. */
object EntityMapper {

    /** The entities by name, each with its fields in Grocy's order. */
    fun toEntities(entities: List<GrocyUserEntityDto>, fields: List<GrocyUserfieldDto>): List<UserEntity> {
        val byEntity = fields
            .filter { it.entity.startsWith("userentity-") && it.name.isNotBlank() }
            .groupBy { it.entity }
        return entities
            .filter { it.name.isNotBlank() }
            .map { e ->
                UserEntity(
                    id = e.id,
                    name = e.name,
                    caption = e.caption?.trim()?.takeIf { it.isNotEmpty() },
                    description = e.description?.trim()?.takeIf { it.isNotEmpty() },
                    showInMenu = e.showInSidebarMenu == 1,
                    codePrefix = e.codePrefix?.trim()?.takeIf { it.isNotEmpty() },
                    codeNext = e.codeNext?.takeIf { it >= 1 } ?: 1,
                    codesOnCards = e.codesOnCards?.let { it != 0 },
                    onDashboard = e.showOnDashboard == 1,
                    printLabels = e.printLabels?.let { it != 0 },
                    iconClass = e.iconCssClass?.trim()?.takeIf { it.isNotEmpty() },
                    fields = byEntity["userentity-${e.name}"].orEmpty()
                        .sortedWith(compareBy<GrocyUserfieldDto>({ it.sortNumber ?: 0 }, { (it.caption ?: it.name).lowercase() }))
                        .map { f ->
                            UserField(
                                name = f.name,
                                caption = f.caption?.trim()?.takeIf { it.isNotEmpty() },
                                type = f.type?.trim()?.takeIf { it.isNotEmpty() } ?: UserField.TEXT,
                                required = f.inputRequired == 1,
                                defaultValue = f.defaultValue,
                                options = UserField.optionsOf(f.config),
                                id = f.id,
                                sortNumber = f.sortNumber ?: 0,
                                scanBarcode = f.scanBarcode == 1,
                                lookup = FieldLookupSetting.parse(f.lookup),
                                onLabel = f.onLabel == 1,
                                onCards = f.showAsColumnInTables?.let { it != 0 } ?: true,
                                log = com.basil.grocyscanner.domain.model.FieldLogSetting.parse(f.log),
                            )
                        },
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    /** The household's people, by first name (else the display name, else the username), as People fields offer them. */
    fun toPeople(users: List<GrocyUserDto>): List<Person> = users.filter { it.id > 0 }.map { u ->
        Person(u.id, u.firstName?.trim()?.takeIf { it.isNotEmpty() } ?: u.displayName?.trim()?.takeIf { it.isNotEmpty() } ?: u.username.orEmpty())
    }

    /** [entities] with [people] on each People field. */
    fun withPeople(entities: List<UserEntity>, people: List<Person>): List<UserEntity> = entities.map { e ->
        if (e.fields.none { it.type == UserField.PEOPLE }) e
        else e.copy(fields = e.fields.map { if (it.type == UserField.PEOPLE) it.copy(people = people) else it })
    }

    /**
     * An entity's items from /objects/userobjects. Basil Server sends each one's values with it
     * (as "userfields"); for Grocy each item's values are one more request (see [hasValues]).
     */
    fun toItems(rows: JsonArray): List<EntityItem> = rows.mapNotNull { row ->
        val obj = row as? JsonObject ?: return@mapNotNull null
        val id = (obj["id"] as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() } ?: return@mapNotNull null
        val values = (obj["userfields"] as? JsonObject)?.toFields().orEmpty().mapValues { EntityValues.textOf(it.value) }
        // Basil Server (item_labels): the item's label code, or null
        val code = (obj["basil_code"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        EntityItem(id, values, code)
    }

    /** Basil Server's /basil/items/by-code/{code}: {entity: {id, name, caption}, object}; null when it doesn't read. */
    fun toFoundItem(reply: JsonObject): FoundItem? {
        val entity = reply["entity"] as? JsonObject ?: return null
        val entityId = (entity["id"] as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() } ?: return null
        val item = toItems(JsonArray(listOfNotNull(reply["object"]))).firstOrNull() ?: return null
        fun text(name: String) = (entity[name] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
        return FoundItem(entityId, text("caption") ?: text("name") ?: "List", item)
    }

    /** The code a printed label carries (the server numbers an item without one first); null if it doesn't say. */
    fun printedCode(reply: JsonObject): String? =
        listOf("grocycode", "code_text").firstNotNullOfOrNull { (reply[it] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { c -> c.isNotEmpty() } }

    /** Whether every row came with its values, so no item needs asking for them. */
    fun hasValues(rows: JsonArray): Boolean = rows.all { (it as? JsonObject)?.get("userfields") is JsonObject }

    fun valuesOf(fields: Map<String, Any?>): Map<String, String> = fields.mapValues { EntityValues.textOf(it.value) }
}
