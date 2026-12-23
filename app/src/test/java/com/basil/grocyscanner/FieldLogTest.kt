package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.FieldDraft
import com.basil.grocyscanner.domain.model.FieldLogData
import com.basil.grocyscanner.domain.model.FieldLogSetting
import com.basil.grocyscanner.domain.model.FieldLogs
import com.basil.grocyscanner.domain.model.LogEntry
import com.basil.grocyscanner.domain.model.LogPeriod
import com.basil.grocyscanner.domain.model.LogPerson
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

/** Basil Server's Log fields (field_log): a number adding up entries with who and when. */
class FieldLogTest {

    @Test
    fun `the setting reads as JSON text or an object`() {
        assertEquals(FieldLogSetting("minutes", 20.0), FieldLogSetting.parse(JsonPrimitive("""{"unit": "minutes", "step": 20}""")))
        assertEquals(FieldLogSetting("", 0.5), FieldLogSetting.parse(buildJsonObject { put("step", 0.5) }))
        assertEquals(FieldLogSetting("uses", 1.0), FieldLogSetting.parse(buildJsonObject { put("unit", "uses"); put("step", 0) }))
        assertNull(FieldLogSetting.parse(JsonPrimitive("")))
        assertNull(FieldLogSetting.parse(null))
        assertTrue(FieldLogSetting("minutes", 20.0).whole)
        assertFalse(FieldLogSetting("hours", 0.5).whole)
    }

    @Test
    fun `a Log saves as a whole number or a number, by its step`() {
        val log = FieldDraft("Minutes read", type = UserField.LOG, unit = "minutes", step = "20")
        assertEquals(UserField.WHOLE_NUMBER, log.savedType)
        assertEquals(FieldLogSetting("minutes", 20.0), log.logSetting)
        assertEquals(UserField.NUMBER, log.copy(step = "0,5").savedType)
        assertEquals("Each tap must add more than 0.", log.copy(step = "0").problem())
        assertNull(FieldDraft("Title").logSetting)
        assertEquals(UserField.TEXT, FieldDraft("Title").savedType)
        // A Log field opens as a Log, its step without a needless .0
        val field = UserField("minutes", "Minutes read", UserField.WHOLE_NUMBER, log = FieldLogSetting("minutes", 20.0))
        val draft = FieldDraft.of(field)
        assertEquals(UserField.LOG, draft.type)
        assertEquals("20", draft.step)
        assertEquals("minutes", draft.unit)
    }

    @Test
    fun `a log's total reads with its unit and names nothing`() {
        val minutes = UserField("minutes", "Minutes", UserField.WHOLE_NUMBER, log = FieldLogSetting("minutes", 20.0))
        assertEquals("57 minutes", EntityValues.shown(minutes, "57", Locale.US))
        val entity = UserEntity(id = 1, name = "reading", caption = "Reading", description = null, fields = listOf(minutes))
        assertEquals("Reading #4", EntityValues.titleOf(entity, EntityItem(4, mapOf("minutes" to "57")), Locale.US))
    }

    @Test
    fun `the Log button says what a tap logs`() {
        assertEquals("Log 20 minutes", FieldLogs.buttonLabel("20", "minutes", Locale.US))
        assertEquals("Log 1.5 hours", FieldLogs.buttonLabel("1,5", "hours", Locale.US))
        assertEquals("Log 3", FieldLogs.buttonLabel("3", "", Locale.US))
        assertEquals("Log", FieldLogs.buttonLabel("", "minutes", Locale.US))
        assertEquals("Log", FieldLogs.buttonLabel("0", "minutes", Locale.US))
    }

    @Test
    fun `who logs, and the report's totals`() {
        val data = FieldLogData(
            people = listOf(LogPerson(1, "admin"), LogPerson(2, "Sam"), LogPerson(3, "Alex")),
            entries = listOf(
                LogEntry(4, 10, 7, 3, 35.0, "2030-03-05 18:00:00"),
                LogEntry(3, 10, 8, 2, 20.0, "2030-03-04 18:00:00"),
                LogEntry(2, 10, 7, 2, 20.0, "2030-02-20 18:00:00"),
                LogEntry(1, 10, 7, null, 2.0, "2030-01-01 12:00:00", "Before the log"),
            ),
            me = 1,
        )
        assertEquals(2, FieldLogs.who(data, saved = 2))
        assertEquals(1, FieldLogs.who(data, saved = 99))  // someone no longer here: the signed-in user
        assertEquals(1, FieldLogs.who(data, saved = null))

        val today = LocalDate.of(2030, 3, 6)  // a Wednesday
        assertEquals("2030-03-04", FieldLogs.since(LogPeriod.WEEK, today))
        assertEquals("2030-03-01", FieldLogs.since(LogPeriod.MONTH, today))
        assertEquals("2030-01-01", FieldLogs.since(LogPeriod.YEAR, today))
        val week = FieldLogs.entries(data, 10, FieldLogs.since(LogPeriod.WEEK, today), withoutStart = true)
        assertEquals(listOf(3 to 35.0, 2 to 20.0), FieldLogs.totals(week) { it.userId })
        val all = FieldLogs.entries(data, 10, withoutStart = true)
        assertEquals(listOf(2 to 40.0, 3 to 35.0), FieldLogs.totals(all) { it.userId })
        assertEquals(listOf(7 to 55.0, 8 to 20.0), FieldLogs.totals(all) { it.objectId })
        assertEquals("Before the log", FieldLogs.personName(data, null))
        assertEquals("1.5 hours", FieldLogs.amount(1.5, "hours", Locale.US))
    }

    @Test
    fun `without manage you log for yourself and delete only your own`() {
        val people = listOf(LogPerson(2, "Sam"), LogPerson(3, "Alex"))
        val mine = LogEntry(1, 10, 7, 2, 20.0, "2030-03-04 18:00:00")
        val theirs = LogEntry(2, 10, 7, 3, 35.0, "2030-03-05 18:00:00")
        val sam = FieldLogData(people, listOf(theirs, mine), me = 2, manage = false)
        assertEquals(2, FieldLogs.who(sam, saved = 3))  // a pick saved earlier doesn't count
        assertEquals(true, sam.owns(mine))
        assertEquals(false, sam.owns(theirs))
        val manager = sam.copy(manage = true)
        assertEquals(3, FieldLogs.who(manager, saved = 3))
        assertEquals(true, manager.owns(theirs))
    }

    @Test
    fun `an item's picture is its list's first picture field`() {
        val fields = listOf(
            UserField("title", "Title", UserField.TEXT),
            UserField("cover", "Cover", UserField.IMAGE),
            UserField("back", "Back", UserField.IMAGE),
        )
        val books = UserEntity(id = 2, name = "books", caption = "Books", description = null, fields = fields)
        assertEquals("cover", EntityValues.pictureField(books)?.name)
        assertEquals(null, EntityValues.pictureField(books.copy(fields = fields.take(1))))
    }
}
