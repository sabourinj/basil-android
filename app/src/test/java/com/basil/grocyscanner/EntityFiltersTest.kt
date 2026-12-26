package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.DatePreset
import com.basil.grocyscanner.domain.model.EntityFilter
import com.basil.grocyscanner.domain.model.EntityFilters
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class EntityFiltersTest {

    private val today = LocalDate.of(2026, 12, 21)

    private val warranties = UserEntity(
        id = 1,
        name = "warranties",
        caption = "Warranties",
        description = null,
        fields = listOf(
            UserField("item", "Item", UserField.TEXT),
            UserField("store", "Store", UserField.PRESET, options = listOf("Costco", "Target", "Amazon")),
            UserField("tags", "Tags", UserField.CHECKLIST, options = listOf("Kitchen", "Garage", "Office")),
            UserField("expires", "Covered until", UserField.DATE),
            UserField("bought", "Bought", UserField.DATETIME),
            UserField("registered", "Registered", UserField.CHECKBOX),
        ),
    )

    private val items = listOf(
        EntityItem(1, mapOf("item" to "Dishwasher", "store" to "Costco", "tags" to "Kitchen", "expires" to "2028-01-25", "bought" to "2025-01-25 10:00:00", "registered" to "1")),
        EntityItem(2, mapOf("item" to "Headphones", "store" to "Amazon", "tags" to "Office,Kitchen", "expires" to "2026-12-01", "bought" to "2026-12-10 18:30:00", "registered" to "1")),
        EntityItem(3, mapOf("item" to "Stand mixer", "store" to "Target", "tags" to "", "expires" to "2027-01-04", "registered" to "0")),
        EntityItem(4, mapOf("item" to "Drill")),
    )

    private fun ids(filters: Map<String, EntityFilter>) = EntityFilters.apply(warranties, items, filters, today).map { it.id }

    @Test
    fun `only lists, yes or no and dates filter`() {
        assertEquals(listOf("store", "tags", "expires", "bought", "registered"), warranties.fields.filter { EntityFilters.filterable(it) }.map { it.name })
    }

    @Test
    fun `a list's choices keep items with any of them`() {
        assertEquals(listOf(1, 2), ids(mapOf("store" to EntityFilter.Choices(setOf("Costco", "Amazon")))))
        assertEquals(listOf(1, 2), ids(mapOf("tags" to EntityFilter.Choices(setOf("Kitchen")))))
        assertEquals(listOf(2), ids(mapOf("tags" to EntityFilter.Choices(setOf("Office", "Garage")))))
    }

    @Test
    fun `None keeps items with nothing picked, alone or with choices`() {
        val none = EntityFilters.NONE
        assertEquals(listOf(4), ids(mapOf("store" to EntityFilter.Choices(setOf(none)))))
        assertEquals(listOf(3, 4), ids(mapOf("tags" to EntityFilter.Choices(setOf(none)))))
        assertEquals(listOf(2, 3, 4), ids(mapOf("tags" to EntityFilter.Choices(setOf(none, "Office")))))
        assertEquals("None, Costco", EntityFilters.summary(EntityFilter.Choices(linkedSetOf(none, "Costco"))))
        // Kept as a blank, as Basil Web keeps it
        val saved = EntityFilters.encode(mapOf(1 to mapOf("store" to EntityFilter.Choices(setOf(none)))))
        assertEquals("""{"1":{"store":[""]}}""", saved)
        assertEquals(mapOf(1 to mapOf("store" to EntityFilter.Choices(setOf(none)))), EntityFilters.decode(saved))
    }

    @Test
    fun `yes or no counts an empty value as no`() {
        assertEquals(listOf(1, 2), ids(mapOf("registered" to EntityFilter.YesNo(true))))
        assertEquals(listOf(3, 4), ids(mapOf("registered" to EntityFilter.YesNo(false))))
    }

    @Test
    fun `date spans, and an item with no date is left out`() {
        assertEquals(listOf(2), ids(mapOf("expires" to EntityFilter.Dates(DatePreset.PAST))))
        assertEquals(listOf(3), ids(mapOf("expires" to EntityFilter.Dates(DatePreset.NEXT_30))))
        assertEquals(listOf(2), ids(mapOf("bought" to EntityFilter.Dates(DatePreset.LAST_30))))
        assertEquals(listOf(2), ids(mapOf("bought" to EntityFilter.Dates(DatePreset.THIS_YEAR))))
        assertEquals(listOf(1, 3), ids(mapOf("expires" to EntityFilter.Dates(DatePreset.RANGE, from = LocalDate.of(2027, 1, 1)))))
        assertEquals(listOf(2, 3), ids(mapOf("expires" to EntityFilter.Dates(DatePreset.RANGE, to = LocalDate.of(2027, 1, 4)))))
        // Ends the wrong way round still make a span
        assertEquals(listOf(3), ids(mapOf("expires" to EntityFilter.Dates(DatePreset.RANGE, LocalDate.of(2027, 2, 1), LocalDate.of(2027, 1, 1)))))
    }

    @Test
    fun `filters on different fields all apply`() {
        assertEquals(listOf(2), ids(mapOf("tags" to EntityFilter.Choices(setOf("Kitchen")), "expires" to EntityFilter.Dates(DatePreset.PAST))))
        assertEquals(emptyList<Int>(), ids(mapOf("store" to EntityFilter.Choices(setOf("Target")), "registered" to EntityFilter.YesNo(true))))
    }

    @Test
    fun `filters on fields gone, or of another kind now, or empty, are left out`() {
        val stale = mapOf(
            "gone" to EntityFilter.YesNo(true),
            "item" to EntityFilter.Choices(setOf("Drill")),
            "store" to EntityFilter.Choices(emptySet()),
            "expires" to EntityFilter.Dates(DatePreset.RANGE),
        )
        assertTrue(EntityFilters.active(warranties, stale).isEmpty())
        assertEquals(listOf(1, 2, 3, 4), ids(stale))
    }

    @Test
    fun `what a chip says`() {
        assertEquals("Costco, Amazon", EntityFilters.summary(EntityFilter.Choices(linkedSetOf("Costco", "Amazon"))))
        assertEquals("Costco, Amazon +1", EntityFilters.summary(EntityFilter.Choices(linkedSetOf("Costco", "Amazon", "Target"))))
        assertEquals("No", EntityFilters.summary(EntityFilter.YesNo(false)))
        assertEquals("Next 30 days", EntityFilters.summary(EntityFilter.Dates(DatePreset.NEXT_30)))
        assertEquals("From Jan 1, 2027", EntityFilters.summary(EntityFilter.Dates(DatePreset.RANGE, from = LocalDate.of(2027, 1, 1)), Locale.US))
    }

    @Test
    fun `kept in Basil Web's shape, and read back`() {
        val all = mapOf(
            3 to mapOf(
                "store" to EntityFilter.Choices(setOf("Costco")),
                "registered" to EntityFilter.YesNo(false),
                "expires" to EntityFilter.Dates(DatePreset.RANGE, from = LocalDate.of(2027, 1, 1)),
            ),
            4 to emptyMap(),
        )
        val saved = EntityFilters.encode(all)
        assertEquals("""{"3":{"store":["Costco"],"registered":"no","expires":{"preset":"range","from":"2027-01-01"}}}""", saved)
        assertEquals(all - 4, EntityFilters.decode(saved))
        // As Basil Web writes an open end, and things that don't read
        assertEquals(
            mapOf(5 to mapOf("expires" to EntityFilter.Dates(DatePreset.RANGE, to = LocalDate.of(2027, 2, 1)))),
            EntityFilters.decode("""{"5":{"expires":{"preset":"range","from":"","to":"2027-02-01"},"x":"maybe","y":[]},"z":{}}"""),
        )
        assertTrue(EntityFilters.decode("not json").isEmpty())
        assertFalse(EntityFilters.decode(null).isNotEmpty())
    }
}
