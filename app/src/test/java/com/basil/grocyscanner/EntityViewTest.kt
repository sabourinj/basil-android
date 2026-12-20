package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.EntityView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntityViewTest {

    @Test
    fun `an entity with no view chosen shows the grid, as Basil Web does`() {
        assertEquals(EntityView.GRID, EntityView.DEFAULT)
        assertEquals(EntityView.GRID, EntityView.of(emptyMap(), 4))
        assertEquals(EntityView.TILES, EntityView.of(mapOf(4 to EntityView.TILES), 4))
        assertEquals(EntityView.GRID, EntityView.of(mapOf(4 to EntityView.TILES), 5))
    }

    @Test
    fun `each entity's view is kept and read back`() {
        val views = mapOf(7 to EntityView.TILES, 3 to EntityView.LIST)
        val saved = EntityView.encode(views)
        assertEquals("3=LIST,7=TILES", saved)
        assertEquals(views, EntityView.decode(saved))
    }

    @Test
    fun `nothing saved, or something that doesn't read, is skipped`() {
        assertEquals(emptyMap<Int, EntityView>(), EntityView.decode(null))
        assertEquals(emptyMap<Int, EntityView>(), EntityView.decode(""))
        assertEquals(mapOf(2 to EntityView.LIST), EntityView.decode("x=GRID,2=list,5=SHELF,9,=TILES"))
        assertNull(EntityView.fromName("shelf"))
    }

    @Test
    fun `choosing again for one entity replaces only its view`() {
        val before = EntityView.decode("1=LIST,2=TILES")
        assertEquals("1=GRID,2=TILES", EntityView.encode(before + (1 to EntityView.GRID)))
    }

    @Test
    fun `columns follow Basil Web's layout`() {
        // A phone, 411dp wide less the list's sides
        assertEquals(1, EntityView.columns(EntityView.LIST, 379))
        assertEquals(1, EntityView.columns(EntityView.GRID, 379))
        assertEquals(2, EntityView.columns(EntityView.TILES, 379))
        // A small phone still gets two tiles from 292dp
        assertEquals(2, EntityView.columns(EntityView.TILES, 292))
        assertEquals(1, EntityView.columns(EntityView.TILES, 291))
        // A tablet: cards side by side, tiles at least 170dp
        assertEquals(1, EntityView.columns(EntityView.LIST, 768))
        assertEquals(2, EntityView.columns(EntityView.GRID, 768))
        assertEquals(4, EntityView.columns(EntityView.TILES, 768))
        // Never none
        assertEquals(1, EntityView.columns(EntityView.TILES, 50))
    }

    @Test
    fun `a tile's colour is the hue Basil Web picks for the same title`() {
        // Worked out with the web's hue(): h = (h * 31 + char code) % 360 over the title
        assertEquals(0, EntityView.hueOf(""))
        assertEquals(65, EntityView.hueOf("A"))
        assertEquals((65 * 31 + 98) % 360, EntityView.hueOf("Ab"))
        // An emoji is one step, adding its first UTF-16 unit, as for...of and charCodeAt(0) do
        assertEquals(0xD83D % 360, EntityView.hueOf("\uD83D\uDC31"))
    }
}
