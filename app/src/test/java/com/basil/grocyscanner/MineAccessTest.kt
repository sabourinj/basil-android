package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocySystemInfoDto
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

/** Basil Server's Mine level (access_mine): between View and Edit, on Chores and custom entities. */
class MineAccessTest {

    private fun chore(assignee: Int?) = Chore(
        id = 1, name = "Bins", description = "", schedule = "Every week", lastTracked = null,
        nextDue = null, dateOnly = true, assigneeId = assignee, assigneeName = null, listed = null,
    )

    private fun done(by: Int?) = ChoreLogEntry(id = 9, at = LocalDateTime.of(2026, 12, 1, 0, 0), skipped = false, doneBy = null, doneById = by)

    private val people = UserField(name = "who", caption = "Who", type = UserField.PEOPLE)
    private val title = UserField(name = "title", caption = "Title", type = UserField.TEXT)
    private val list = UserEntity(id = 3, name = "jobs", caption = null, description = null, fields = listOf(title, people))

    @Test
    fun mineRanksBetweenViewAndEdit() {
        val features = GrocyFeatures().withModules(mapOf("chores" to "mine", "entity:3" to "mine"))
        assertTrue(features.can("chores", "view"))
        assertTrue(features.can("chores", "mine"))
        assertFalse(features.can("chores", "edit"))
        assertTrue(features.chores)
        assertTrue(features.canEntity(3, "view"))
        assertFalse(features.canEntity(3, "edit"))
        assertTrue(features.isMine("chores"))
        assertTrue(features.isMine("entity:3"))
        // Edit is above Mine; View below it
        val edit = GrocyFeatures().withModules(mapOf("chores" to "edit", "stock" to "view"))
        assertTrue(edit.can("chores", "mine"))
        assertFalse(edit.can("stock", "mine"))
        assertFalse(edit.isMine("chores"))
        // A level the app doesn't know still reads as Edit
        val odd = GrocyFeatures().withModules(mapOf("chores" to "someday"))
        assertTrue(odd.can("chores", "edit"))
        assertFalse(odd.can("chores", "manage"))
    }

    @Test
    fun grocyHasNoMine() {
        val grocy = GrocyFeatures()
        assertFalse(grocy.isMine("chores"))
        val rights = grocy.choreRights
        assertTrue(rights.track)
        assertFalse(rights.onlyMine)
        assertTrue(rights.canSkip)
        assertTrue(rights.canDone(chore(assignee = 7)))
        assertTrue(rights.canUndo(done(by = 7)))
        assertTrue(grocy.canEditItem(list, EntityItem(1, mapOf("who" to "7"))))
        assertTrue(grocy.canEditItem(list, null))
        assertEquals(emptySet<String>(), grocy.lockedFields(list))
        assertTrue(grocy.canDeleteItem(list))
    }

    @Test
    fun theServerAdvertisesMine() {
        fun info(vararg features: String) = GrocyJson.decodeFromString<GrocySystemInfoDto>(
            """{"server":{"name":"basil-server","features":[${features.joinToString(",") { "\"$it\"" }}]}}""",
        )
        assertTrue(info("module_access", "access_mine").accessMine)
        assertFalse(info("module_access").accessMine)
        assertFalse(GrocyJson.decodeFromString<GrocySystemInfoDto>("""{"grocy_version":{"Version":"4.2"}}""").accessMine)
    }

    @Test
    fun choresMineIsYourTurnOnly() {
        val rights = GrocyFeatures(myUserId = 2).withModules(mapOf("chores" to "mine")).choreRights
        assertTrue(rights.track)
        assertTrue(rights.onlyMine)
        assertTrue(rights.canDone(chore(assignee = 2)))
        assertFalse(rights.canDone(chore(assignee = 5)))
        assertFalse("nobody's turn isn't yours", rights.canDone(chore(assignee = null)))
        assertFalse(rights.canSkip)
        assertTrue(rights.canUndo(done(by = 2)))
        assertFalse(rights.canUndo(done(by = 5)))
        assertFalse(rights.canUndo(done(by = null)))
        // Not knowing who you are, nothing is yours
        val unknown = rights.copy(myUserId = null)
        assertFalse(unknown.canDone(chore(assignee = 2)))
        assertFalse(unknown.canUndo(done(by = 2)))
    }

    @Test
    fun choresViewTracksNothing() {
        val rights = GrocyFeatures(myUserId = 2).withModules(mapOf("chores" to "view")).choreRights
        assertFalse(rights.canDone(chore(assignee = 2)))
        assertFalse(rights.canSkip)
        assertFalse(rights.canUndo(done(by = 2)))
    }

    @Test
    fun anItemNamesYouInAPeopleField() {
        assertTrue(EntityValues.namesUser(list, EntityItem(1, mapOf("who" to "1,3")), 3))
        assertTrue(EntityValues.namesUser(list, EntityItem(1, mapOf("who" to " 3 ")), 3))
        assertFalse(EntityValues.namesUser(list, EntityItem(1, mapOf("who" to "1,13")), 3))
        assertFalse(EntityValues.namesUser(list, EntityItem(1, mapOf("who" to "")), 3))
        assertFalse(EntityValues.namesUser(list, EntityItem(1, mapOf("who" to "3")), null))
        // A text field that happens to say 3 names nobody
        assertFalse(EntityValues.namesUser(list, EntityItem(1, mapOf("title" to "3")), 3))
        // A list with no people field: Mine is View
        val plain = list.copy(fields = listOf(title))
        assertFalse(EntityValues.namesUser(plain, EntityItem(1, mapOf("title" to "3")), 3))
    }

    @Test
    fun listMineChangesOnlyYourItems() {
        val features = GrocyFeatures().withModules(mapOf("entity:3" to "mine")).copy(myUserId = 3)
        val mine = EntityItem(1, mapOf("title" to "Paint", "who" to "1,3"))
        val theirs = EntityItem(2, mapOf("title" to "Mow", "who" to "1"))
        assertTrue(features.canEditItem(list, mine))
        assertFalse(features.canEditItem(list, theirs))
        assertFalse("Mine never adds", features.canEditItem(list, null))
        assertFalse("Mine never deletes", features.canDeleteItem(list))
        assertEquals(setOf("who"), features.lockedFields(list))
        // Edit on the list: everything, nothing locked
        val edit = GrocyFeatures().withModules(mapOf("entity:3" to "edit")).copy(myUserId = 3)
        assertTrue(edit.canEditItem(list, theirs))
        assertTrue(edit.canDeleteItem(list))
        assertEquals(emptySet<String>(), edit.lockedFields(list))
        // View: nothing
        val view = GrocyFeatures().withModules(mapOf("entity:3" to "view")).copy(myUserId = 3)
        assertFalse(view.canEditItem(list, mine))
    }
}
