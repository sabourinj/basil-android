package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyUserEntityDto
import com.basil.grocyscanner.data.remote.GrocyUserfieldDto
import com.basil.grocyscanner.data.repository.GrocyCache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.file.Files

/** The menu's flags and lists kept on the device (GrocyCache), so the tab bar starts as it was. */
class MenuCacheTest {

    private val url = "https://basil.example"

    @Test
    fun `the menu comes back for the same server and user only`() {
        val cache = GrocyCache(Files.createTempDirectory("menu").toFile())
        val features = GrocyFeatures(chores = false, modules = mapOf("stock" to "view", "entity:3" to "none"), admin = false, itemLabels = true)
        val books = GrocyUserEntityDto(id = 3, name = "books", caption = "Books", codePrefix = "BK", codeNext = 4)
        val title = GrocyUserfieldDto(id = 9, name = "title", entity = "userentity-books", caption = "Title", type = "text-single-line")
        cache.updateMenu(url, "alice") { it.copy(features = features) }
        cache.updateMenu(url, "alice") { it.copy(entities = listOf(books), fields = listOf(title)) }

        val menu = cache.readMenu(url, "alice")!!
        assertEquals(features, menu.features)
        assertEquals(false, menu.features!!.scan)  // View on Stock: no Scan tab
        val entity = EntityMapper.toEntities(menu.entities!!, menu.fields).single()
        assertEquals("Books" to listOf("title"), entity.label to entity.fields.map { it.name })

        // Another user or server starts over
        assertNull(cache.readMenu(url, "bob"))
        assertNull(cache.readMenu("https://other.example", "alice"))
        cache.updateMenu(url, "bob") { it.copy(features = GrocyFeatures()) }
        assertNull(cache.readMenu(url, "bob")!!.entities)
    }
}
