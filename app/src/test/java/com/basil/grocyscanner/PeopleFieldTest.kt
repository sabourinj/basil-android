package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.EntityMapper
import com.basil.grocyscanner.data.remote.GrocyUserDto
import com.basil.grocyscanner.domain.model.EntityFilter
import com.basil.grocyscanner.domain.model.EntityFilters
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntitySetup
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.Person
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** People fields (Basil Server's user_fields): a custom field holding the ids of one or more users, "1,3". */
class PeopleFieldTest {

    private val people = listOf(Person(1, "Ana"), Person(3, "Ben"))
    private val owner = UserField("owner", "Owner", UserField.PEOPLE, people = people)
    private val chores = UserEntity(id = 1, name = "chores", caption = "Chores", description = null,
        fields = listOf(UserField("task", "Task", UserField.TEXT), owner))

    @Test
    fun `a people field reads as names, and someone it doesn't know as Someone`() {
        assertEquals("Ana, Ben", EntityValues.shown(owner, "1,3"))
        assertEquals("Ben, Someone", EntityValues.shown(owner, "3, 9"))
        assertEquals("", EntityValues.shown(owner, ""))
        assertEquals(listOf("1" to "Ana", "3" to "Ben"), owner.choices)
        assertTrue(owner.picks && owner.picksMany)
    }

    @Test
    fun `its picker sums up who, in the people's order`() {
        assertEquals("Ana, Ben", EntityValues.pickedSummary(owner, "3,1"))
        assertNull(EntityValues.pickedSummary(owner, ""))
        assertEquals("3,1", EntityValues.toggleChecklist("3", "1"))
    }

    @Test
    fun `it filters by person and its chip names them`() {
        val items = listOf(EntityItem(1, mapOf("task" to "Dishes", "owner" to "1,3")), EntityItem(2, mapOf("task" to "Trash", "owner" to "3")), EntityItem(3, mapOf("task" to "Mow")))
        val filter = EntityFilter.Choices(linkedSetOf("1"))
        assertTrue(EntityFilters.filterable(owner))
        assertEquals(listOf(1), EntityFilters.apply(chores, items, mapOf("owner" to filter)).map { it.id })
        assertEquals("Ana", EntityFilters.summary(filter, field = owner))
    }

    @Test
    fun `people are named by first name and put on People fields only`() {
        val users = listOf(GrocyUserDto(1, "admin"), GrocyUserDto(2, "sam", firstName = "Sam"), GrocyUserDto(3, "kid", displayName = "Kiddo"))
        assertEquals(listOf(Person(1, "admin"), Person(2, "Sam"), Person(3, "Kiddo")), EntityMapper.toPeople(users))
        val bare = chores.copy(fields = chores.fields.map { it.copy(people = emptyList()) })
        val withPeople = EntityMapper.withPeople(listOf(bare), people).single()
        assertEquals(people, withPeople.fields.first { it.name == "owner" }.people)
        assertEquals(emptyList<Person>(), withPeople.fields.first { it.name == "task" }.people)
    }

    @Test
    fun `the field dialog says what changing into People keeps`() {
        assertEquals("People", EntitySetup.kindLabel(UserField.PEOPLE))
        assertNull(EntitySetup.peopleHint(null, UserField.PEOPLE))
        assertNull(EntitySetup.peopleHint(UserField.TEXT, UserField.NUMBER))
        assertEquals("Each item keeps its people's names, as text.", EntitySetup.peopleHint(UserField.PEOPLE, UserField.TEXT))
        assertEquals(
            "Names already here are matched to people by first name or username: 2 items keep someone. Grandma, Grandpa match no one, and are cleared.",
            EntitySetup.peopleHint(UserField.TEXT, UserField.PEOPLE, 2, listOf("Grandma", "Grandpa")),
        )
        assertEquals(
            "Names already here are matched to people by first name or username: 1 item keeps someone.",
            EntitySetup.peopleHint(UserField.TEXT, UserField.PEOPLE, 1),
        )
    }
}
