package com.basil.grocyscanner

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Notes
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Handyman
import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.domain.model.ListIcons
import com.basil.grocyscanner.ui.entityItem
import com.basil.grocyscanner.ui.more.ListIconVectors
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ListIconsTest {

    @Test
    fun `about forty icons, each with its own id, Font Awesome name and Material icon`() {
        assertTrue(ListIcons.ALL.size in 30..45)
        assertEquals(ListIcons.ALL.size, ListIcons.ALL.map { it.id }.toSet().size)
        assertEquals(ListIcons.ALL.size, ListIcons.ALL.map { it.fa }.toSet().size)
        ListIcons.ALL.forEach { assertTrue(it.id, ListIconVectors.of(it.id) != ListIconVectors.PLAIN) }
    }

    @Test
    fun `no Font Awesome name reads as two icons`() {
        val names = ListIcons.ALL.flatMap { listOf(it.fa) + it.aliases }
        assertEquals(names.groupBy { it }.filter { it.value.size > 1 }.keys, emptySet<String>())
    }

    @Test
    fun `an icon is saved as a Font Awesome class Grocy draws, and read back`() {
        val book = ListIcons.byId("book")!!
        assertEquals("fa-solid fa-book", book.cssClass)
        ListIcons.ALL.forEach { assertEquals(it, ListIcons.fromClass(it.cssClass)) }
    }

    @Test
    fun `Grocy's classes, old and new, read as the nearest Basil icon`() {
        assertEquals("book", ListIcons.fromClass("fas fa-book-open")?.id)
        assertEquals("tools", ListIcons.fromClass("fa-solid fa-toolbox")?.id)
        assertEquals("tools", ListIcons.fromClass("fas fa-tools")?.id)
        assertEquals("batteries", ListIcons.fromClass("fa-solid fa-battery-half")?.id)
        assertEquals("firstaid", ListIcons.fromClass("fas fa-first-aid")?.id)
        assertEquals("pets", ListIcons.fromClass("  FA-Solid   FA-Dog ")?.id)
        assertEquals("wine", ListIcons.fromClass("fa-fw fa-wine-glass")?.id)
    }

    @Test
    fun `none, or a class Basil has no icon for, is the plain list icon`() {
        assertNull(ListIcons.fromClass(null))
        assertNull(ListIcons.fromClass(""))
        assertNull(ListIcons.fromClass("fa-solid fa-anchor"))
        assertNull(ListIcons.fromClass("fa-solid"))
        assertEquals(ListIconVectors.PLAIN, ListIconVectors.forClass("fa-solid fa-anchor"))
    }

    @Test
    fun `a Basil id on its own reads as that icon`() {
        assertEquals("book", ListIcons.fromClass("book")?.id)
    }

    @Test
    fun `saving changes the class only when the icon changes`() {
        // Unchanged: a class set in Grocy stays as Grocy wrote it
        assertNull(ListIcons.classToSave("tools", "fa-solid fa-toolbox"))
        assertNull(ListIcons.classToSave(null, null))
        assertNull(ListIcons.classToSave(null, "fa-solid fa-anchor"))
        assertEquals("fa-solid fa-book", ListIcons.classToSave("book", null))
        assertEquals("fa-solid fa-book", ListIcons.classToSave("book", "fa-solid fa-anchor"))
        assertEquals("", ListIcons.classToSave(null, "fa-solid fa-book"))
    }

    @Test
    fun `a list's icon comes from icon_css_class to its menu item`() {
        val json = """[{"id":1,"name":"library","caption":"Library","icon_css_class":"fa-solid fa-book"},{"id":2,"name":"paint","icon_css_class":""}]"""
        val entities = EntityMapper.toEntities(GrocyJson.decodeFromString<List<GrocyUserEntityDto>>(json), emptyList())
        assertEquals("fa-solid fa-book", entities[0].iconClass)
        assertNull(entities[1].iconClass)
        assertEquals(Icons.Filled.Book, entityItem(1, "Library", entities[0].iconClass).selectedIcon)
        assertEquals(Icons.AutoMirrored.Filled.Notes, entityItem(2, "Paint", entities[1].iconClass).selectedIcon)
        assertEquals(Icons.Filled.Handyman, entityItem(3, "Equipment", "fa-solid fa-toolbox").selectedIcon)
    }
}
