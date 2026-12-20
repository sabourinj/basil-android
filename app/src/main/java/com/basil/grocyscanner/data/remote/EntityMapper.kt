package com.basil.grocyscanner.data.remote

import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.FieldLookupSetting
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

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
                            )
                        },
                )
            }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * An entity's items from /objects/userobjects. Basil Server sends each one's values with it
     * (as "userfields"); for Grocy each item's values are one more request (see [hasValues]).
     */
    fun toItems(rows: JsonArray): List<EntityItem> = rows.mapNotNull { row ->
        val obj = row as? JsonObject ?: return@mapNotNull null
        val id = (obj["id"] as? JsonPrimitive)?.let { it.intOrNull ?: it.content.toIntOrNull() } ?: return@mapNotNull null
        val values = (obj["userfields"] as? JsonObject)?.toFields().orEmpty().mapValues { EntityValues.textOf(it.value) }
        EntityItem(id, values)
    }

    /** Whether every row came with its values, so no item needs asking for them. */
    fun hasValues(rows: JsonArray): Boolean = rows.all { (it as? JsonObject)?.get("userfields") is JsonObject }

    fun valuesOf(fields: Map<String, Any?>): Map<String, String> = fields.mapValues { EntityValues.textOf(it.value) }
}
