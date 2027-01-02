package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.BasilRecipeShareDto
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.RecipeShare
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Share on a recipe's card: its public link (Basil Server's feature "recipe_share"). */
class RecipeShareTest {

    @Test
    fun `the feature shows only where Basil Server lists it`() {
        assertTrue(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"name": "basil-server", "features": ["recipe_steps", "recipe_share"]}}""").recipeShare)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"server": {"features": ["recipe_steps"]}}""").recipeShare)
        // Grocy sends no server object
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{}""").recipeShare)
    }

    @Test
    fun `reads the server's answer`() {
        val shared = GrocyJson.decodeFromString<BasilRecipeShareDto>(
            """{"shared": true, "token": "abc123", "path": "/share/abc123", "url": "https://basil.example.com/share/abc123"}""",
        )
        assertTrue(shared.shared)
        assertEquals("/share/abc123", shared.path)
        assertEquals("https://basil.example.com/share/abc123", shared.url)
        val not = GrocyJson.decodeFromString<BasilRecipeShareDto>("""{"shared": false, "token": null, "path": null, "url": null}""")
        assertFalse(not.shared)
        assertNull(not.token)
    }

    @Test
    fun `the link is the server's public address when it has one`() {
        val s = RecipeShare(true, "abc", "/share/abc", "https://basil.example.com/share/abc")
        assertEquals("https://basil.example.com/share/abc", s.link("http://192.168.1.5:9283"))
    }

    @Test
    fun `without a public address the link is at the address this device uses`() {
        val s = RecipeShare(true, "abc", "/share/abc", null)
        assertEquals("http://192.168.1.5:9283/share/abc", s.link("http://192.168.1.5:9283"))
        assertEquals("http://192.168.1.5:9283/share/abc", s.link("http://192.168.1.5:9283/"))
        // An address saved with Grocy's /api on the end
        assertEquals("https://basil.example.com/share/abc", s.link("https://basil.example.com/api/"))
        // Not a web address: no link to give, and the dialog says to set the Public address
        assertNull(s.link("basil.local"))
        assertNull(s.link(""))
    }

    @Test
    fun `no link when it isn't shared`() {
        assertNull(RecipeShare.NOT_SHARED.link("http://192.168.1.5:9283"))
        assertNull(RecipeShare(false, null, null, "https://basil.example.com/share/old").link("http://x"))
    }
}
