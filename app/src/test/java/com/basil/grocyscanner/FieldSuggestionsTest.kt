package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.FieldLookupSetting
import com.basil.grocyscanner.domain.model.FieldSuggestions
import com.basil.grocyscanner.domain.model.SuggestedValue
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.domain.model.ValueMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FieldSuggestionsTest {

    private val series = UserField("series", "Series", UserField.TEXT)
    private fun items(vararg values: String?) = values.mapIndexed { i, v -> EntityItem(i + 1, if (v == null) emptyMap() else mapOf("series" to v)) }

    @Test
    fun `a field whose values repeat suggests them, most used first`() {
        val pool = FieldSuggestions.pool(series, items("Dog Man", "Magic Tree House", "Magic Tree House ", "magic  tree house", "Dog Man", "Magic Tree House", null, ""))!!
        assertEquals(listOf(SuggestedValue("Magic Tree House", 3), SuggestedValue("Dog Man", 2), SuggestedValue("magic tree house", 1)), pool)
    }

    @Test
    fun `a field of nearly all different values, or one too short to tell, suggests nothing`() {
        assertNull(FieldSuggestions.pool(series, items("A", "B", "C", "D", "E")))
        assertNull(FieldSuggestions.pool(series, items("Dog Man")))
        assertEquals(SuggestedValue("D", 3), FieldSuggestions.pool(series, items("A", "B", "C", "D", "D", "D"))!!.first())
    }

    @Test
    fun `the item being edited doesn't count, nor do code, lookup or non-text fields`() {
        assertNull(FieldSuggestions.pool(series, items("Dog Man", "Dog Man"), exceptId = 1))
        val list = items("Dog Man", "Dog Man")
        assertNull(FieldSuggestions.pool(series.copy(scanBarcode = true), list))
        assertNull(FieldSuggestions.pool(series.copy(lookup = FieldLookupSetting("books")), list))
        assertNull(FieldSuggestions.pool(series.copy(type = UserField.PRESET), list))
    }

    private val pool = listOf(
        SuggestedValue("Diary of a Wimpy Kid", 18), SuggestedValue("Magic Tree House", 23), SuggestedValue("Dragon Masters", 14),
        SuggestedValue("Dog Man", 4), SuggestedValue("The Pigeon", 7), SuggestedValue("Heroes in Training", 1),
    ).sortedByDescending { it.count }

    @Test
    fun `suggestions hold what's typed, those starting with it first, five at most`() {
        assertEquals(listOf("Diary of a Wimpy Kid", "Dragon Masters", "Dog Man"), FieldSuggestions.suggestions(pool, "d").map { it.value }.take(3))
        assertEquals(listOf("Magic Tree House", "Dragon Masters"), FieldSuggestions.suggestions(pool, "ag").map { it.value })
        assertEquals(listOf("Diary of a Wimpy Kid"), FieldSuggestions.suggestions(pool, "WIMPY").map { it.value })
        assertEquals(5, FieldSuggestions.suggestions(pool, "").size)
        assertEquals(emptyList<SuggestedValue>(), FieldSuggestions.suggestions(pool, "dog man"))
    }

    @Test
    fun `a value spelled another way snaps to the list's spelling`() {
        assertEquals(ValueMatch(snap = "Diary of a Wimpy Kid"), FieldSuggestions.match(pool, " diary of a  wimpy kid "))
        assertEquals(ValueMatch(snap = "Dog Man"), FieldSuggestions.match(pool, "Dog Man"))
    }

    @Test
    fun `a letter or two away is offered, a new value isn't`() {
        assertEquals(ValueMatch(maybe = "Heroes in Training"), FieldSuggestions.match(pool, "Heros in Training"))
        assertEquals(ValueMatch(maybe = "The Pigeon"), FieldSuggestions.match(pool, "The Pigoen"))
        assertEquals(ValueMatch(maybe = "Dog Man"), FieldSuggestions.match(pool, "Dog Mn"))
        assertNull(FieldSuggestions.match(pool, "Dog"))
        assertNull(FieldSuggestions.match(pool, "Captain Underpants"))
        assertNull(FieldSuggestions.match(pool, ""))
    }

    @Test
    fun `distance counts edits and swaps, and gives up past the limit`() {
        assertEquals(0, FieldSuggestions.distance("abc", "abc", 2))
        assertEquals(1, FieldSuggestions.distance("abc", "acb", 2))
        assertEquals(2, FieldSuggestions.distance("kitten", "sittin", 2))
        assertEquals(3, FieldSuggestions.distance("kitten", "sitting", 2))
    }
}
