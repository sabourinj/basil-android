package com.basil.grocyscanner

import com.basil.grocyscanner.data.remote.ChoreMapper
import com.basil.grocyscanner.data.remote.GrocyChoreCurrentDto
import com.basil.grocyscanner.data.remote.GrocyChoreDto
import com.basil.grocyscanner.data.remote.GrocyChoreLogDto
import com.basil.grocyscanner.data.remote.GrocyFeatures
import com.basil.grocyscanner.data.remote.GrocyJson
import com.basil.grocyscanner.data.remote.GrocyReply
import com.basil.grocyscanner.data.remote.GrocyUserDto
import com.basil.grocyscanner.data.repository.GrocyHouseholdSource
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreGroup
import com.basil.grocyscanner.domain.model.ChorePerson
import com.basil.grocyscanner.domain.model.ChoreSchedule
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

class ChoresTest {

    private val locale = Locale.US
    // A Wednesday afternoon
    private val now = LocalDateTime.of(2026, 12, 16, 15, 0)

    private fun chore(
        id: Int,
        due: LocalDateTime?,
        dateOnly: Boolean = true,
        name: String = "Chore $id",
        assignee: Int? = null,
        assigneeName: String? = null,
        rotation: List<Int> = emptyList(),
    ) = Chore(
        id = id, name = name, description = "", schedule = "", lastTracked = null, nextDue = due,
        dateOnly = dateOnly, assigneeId = assignee, assigneeName = assigneeName, listed = null, rotation = rotation,
    )

    private fun due(c: Chore) = ChoreSchedule.dueOf(c, now, soonDays = 5, locale = locale)

    @Test
    fun `when a chore is due reads as words in its group`() {
        val today = now.toLocalDate()
        assertEquals(ChoreGroup.WHENEVER, due(chore(1, null)).group)
        assertEquals("No schedule", due(chore(1, null)).label)
        assertEquals("Due yesterday", due(chore(1, today.minusDays(1).atStartOfDay())).label)
        assertEquals("3 days overdue", due(chore(1, today.minusDays(3).atStartOfDay())).label)
        assertEquals(ChoreGroup.OVERDUE, due(chore(1, today.minusDays(3).atStartOfDay())).group)
        assertEquals(ChoreGroup.TODAY, due(chore(1, today.atStartOfDay())).group)
        assertEquals("Due today", due(chore(1, today.atStartOfDay())).label)
        assertEquals("Due tomorrow", due(chore(1, today.plusDays(1).atStartOfDay())).label)
        assertEquals("Due Saturday", due(chore(1, today.plusDays(3).atStartOfDay())).label)
        assertEquals(ChoreGroup.SOON, due(chore(1, today.plusDays(5).atStartOfDay())).group)
        assertEquals(ChoreGroup.LATER, due(chore(1, today.plusDays(6).atStartOfDay())).group)
        assertEquals("Due Dec 30", due(chore(1, today.plusDays(14).atStartOfDay())).label)
    }

    @Test
    fun `a chore with a time is overdue once that time today has gone by`() {
        val at = ChoreSchedule.timeText(now.withHour(9), locale)
        val morning = due(chore(1, now.withHour(9), dateOnly = false))
        assertEquals(ChoreGroup.OVERDUE, morning.group)
        assertEquals("Overdue since $at", morning.label)
        val evening = due(chore(1, now.withHour(20), dateOnly = false))
        assertEquals(ChoreGroup.TODAY, evening.group)
        assertEquals("Due today at ${ChoreSchedule.timeText(now.withHour(20), locale)}", evening.label)
        assertTrue(due(chore(1, now.plusDays(1).withHour(8), dateOnly = false)).label.startsWith("Due tomorrow at "))
    }

    @Test
    fun `chores group in order, soonest first, and My turn keeps just yours`() {
        val today = now.toLocalDate()
        val chores = listOf(
            chore(1, null),
            chore(2, today.plusDays(2).atStartOfDay(), assignee = 7),
            chore(3, today.minusDays(1).atStartOfDay(), name = "b"),
            chore(4, today.minusDays(1).atStartOfDay(), name = "A", assignee = 7),
            chore(5, today.plusDays(1).atStartOfDay()),
        )
        val groups = ChoreSchedule.grouped(chores, now, 5, locale = locale)
        assertEquals(listOf(ChoreGroup.OVERDUE, ChoreGroup.SOON, ChoreGroup.WHENEVER), groups.map { it.first })
        assertEquals(listOf(4, 3), groups[0].second.map { it.first.id })
        assertEquals(listOf(5, 2), groups[1].second.map { it.first.id })
        val mine = ChoreSchedule.grouped(chores, now, 5, onlyUserId = 7, locale = locale)
        assertEquals(listOf(4, 2), mine.flatMap { it.second }.map { it.first.id })
        assertEquals(2, ChoreSchedule.dueNowCount(chores, now, 5))
    }

    @Test
    fun `schedules read as words`() {
        assertEquals("Every day", ChoreSchedule.scheduleText("daily", 1, null, null, locale))
        assertEquals("Every 3 days", ChoreSchedule.scheduleText("daily", 3, null, null, locale))
        assertEquals("Every week on Mon, Thu", ChoreSchedule.scheduleText("weekly", 1, "monday,thursday", null, locale))
        assertEquals("Every 2 weeks", ChoreSchedule.scheduleText("weekly", 2, "", null, locale))
        assertEquals("Every month on the 22nd", ChoreSchedule.scheduleText("monthly", 1, null, 22, locale))
        assertEquals("Every 4 hours", ChoreSchedule.scheduleText("hourly", 4, null, null, locale))
        assertEquals("Every year", ChoreSchedule.scheduleText("yearly", null, null, null, locale))
        assertEquals("As often as it's usually done", ChoreSchedule.scheduleText("adaptive", 1, null, null, locale))
        assertEquals("No schedule", ChoreSchedule.scheduleText("manually", 1, null, null, locale))
        assertEquals(listOf("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st", "101st"), listOf(1, 2, 3, 4, 11, 12, 13, 21, 101).map(ChoreSchedule::ordinal))
    }

    @Test
    fun `when it was last done reads as words`() {
        val today = now.toLocalDate()
        assertEquals("Never done", ChoreSchedule.agoText(null, today, locale))
        assertEquals("Done today", ChoreSchedule.agoText(now.minusHours(2), today, locale))
        assertEquals("Done yesterday", ChoreSchedule.agoText(now.minusDays(1), today, locale))
        assertEquals("Done 12 days ago", ChoreSchedule.agoText(now.minusDays(12), today, locale))
        assertEquals("Done Oct 1, 2026", ChoreSchedule.agoText(LocalDateTime.of(2026, 10, 1, 9, 0), today, locale))
    }

    @Test
    fun `Grocy's times, and its never, parse`() {
        assertEquals(LocalDateTime.of(2026, 12, 16, 8, 30), ChoreSchedule.parseTime("2026-12-16 08:30:00"))
        assertEquals(LocalDate.of(2026, 12, 16).atStartOfDay(), ChoreSchedule.parseTime("2026-12-16"))
        assertNull(ChoreSchedule.parseTime("2999-12-31 23:59:59"))
        assertNull(ChoreSchedule.parseTime(""))
        assertNull(ChoreSchedule.parseTime(null))
        assertEquals("2026-12-16 08:30:00", ChoreSchedule.formatTime(LocalDateTime.of(2026, 12, 16, 8, 30, 0)))
    }

    @Test
    fun `done on another day is recorded now, at the day's start, or at noon`() {
        val today = now.toLocalDate()
        assertEquals(now, ChoreSchedule.trackedTimeFor(today, now.withNano(5), dateOnly = true))
        assertEquals(today.minusDays(2).atStartOfDay(), ChoreSchedule.trackedTimeFor(today.minusDays(2), now, dateOnly = true))
        assertEquals(today.minusDays(2).atTime(12, 0), ChoreSchedule.trackedTimeFor(today.minusDays(2), now, dateOnly = false))
    }

    @Test
    fun `a description's bullet list shows its first item and how many more`() {
        assertEquals("Smoke alarm +2", ChoreSchedule.listedText("Batteries to change:\n• Smoke alarm\n• Remote\n•  Doorbell"))
        assertEquals("Remote", ChoreSchedule.listedText("• Remote"))
        assertNull(ChoreSchedule.listedText("Just do it"))
    }

    @Test
    fun `chores join their definitions, drop inactive ones and name whose turn`() {
        val users = listOf(GrocyUserDto(id = 1, username = "sam", firstName = "Sam", lastName = "Lee"), GrocyUserDto(id = 2, username = "alex", displayName = "Alex"))
        val chores = ChoreMapper.toChores(
            current = listOf(
                GrocyChoreCurrentDto(
                    choreId = 1, choreName = "Water plants", lastTrackedTime = "2026-12-14 09:00:00",
                    nextEstimatedExecutionTime = "2026-12-17 00:00:00", trackDateOnly = 1, nextExecutionAssignedToUserId = 1,
                ),
                GrocyChoreCurrentDto(
                    choreId = 2, choreName = "Batteries", nextEstimatedExecutionTime = "2999-12-31 23:59:59",
                    nextExecutionAssignedToUserId = 3,
                    nextExecutionAssignedUser = GrocyUserDto(id = 3, username = "kim"),
                ),
                GrocyChoreCurrentDto(choreId = 3, choreName = "Old one"),
            ),
            definitions = listOf(
                GrocyChoreDto(id = 1, name = "Water plants", periodType = "weekly", periodInterval = 1, periodConfig = "monday,thursday", active = 1),
                GrocyChoreDto(id = 2, name = "Batteries", description = "<ul><li>Smoke alarm</li><li>Remote</li></ul>", periodType = "manually", active = 1, consumeProductOnExecution = 1, productId = 4),
                GrocyChoreDto(id = 3, name = "Old one", active = 0),
            ),
            users = users,
            locale = locale,
        )
        assertEquals(listOf(1, 2), chores.map { it.id })
        val plants = chores[0]
        assertEquals("Every week on Mon, Thu", plants.schedule)
        assertEquals(LocalDateTime.of(2026, 12, 17, 0, 0), plants.nextDue)
        assertTrue(plants.dateOnly)
        assertEquals("Sam", plants.assigneeName)  // first name only, with no other Sam
        assertFalse(plants.consumesProduct)
        val batteries = chores[1]
        assertNull(batteries.nextDue)
        // Grocy's own name for the assignee, when the user list doesn't have them
        assertEquals("kim", batteries.assigneeName)
        assertEquals("Smoke alarm +1", batteries.listed)
        assertTrue(batteries.consumesProduct)
    }

    @Test
    fun `the log is newest first, without undone times, and names who did it`() {
        val log = ChoreMapper.toLog(
            listOf(
                GrocyChoreLogDto(id = 1, choreId = 5, trackedTime = "2026-12-10 08:00:00", doneByUserId = 2),
                GrocyChoreLogDto(id = 2, choreId = 5, trackedTime = "2026-12-12 08:00:00", skipped = 1),
                GrocyChoreLogDto(id = 3, choreId = 5, trackedTime = "2026-12-14 08:00:00", undone = 1),
            ),
            users = listOf(GrocyUserDto(id = 2, username = "alex")),
        )
        assertEquals(listOf(2, 1), log.map { it.id })
        assertTrue(log[0].skipped)
        assertEquals("alex", log[1].doneBy)
    }

    @Test
    fun `chores from Grocy's JSON, numbers as strings included`() {
        val json = """[{"chore_id":"6","chore_name":"Mop","last_tracked_time":null,"next_estimated_execution_time":"2026-12-20 18:00:00",
            "track_date_only":"0","next_execution_assigned_to_user_id":"2","next_execution_assigned_user":{"id":"2","username":"alex","display_name":"Alex"}}]"""
        val dto = GrocyJson.decodeFromString<List<GrocyChoreCurrentDto>>(json).single()
        assertEquals(6, dto.choreId)
        assertEquals(0, dto.trackDateOnly)
        assertEquals("Alex", dto.nextExecutionAssignedUser?.shownName)
    }

    @Test
    fun `Grocy's feature flags turn pages off, and missing ones stay on`() {
        fun features(json: String) = GrocyFeatures.from(GrocyJson.decodeFromString<JsonObject>(json))
        assertEquals(GrocyFeatures(recipes = false, chores = true, mealPlan = true), features("""{"FEATURE_FLAG_RECIPES":false,"FEATURE_FLAG_CHORES":true}"""))
        assertEquals(GrocyFeatures(recipes = true, chores = false, mealPlan = false), features("""{"FEATURE_FLAG_CHORES":"0","FEATURE_FLAG_RECIPES_MEALPLAN":0}"""))
        assertEquals(GrocyFeatures(), features("{}"))
    }

    @Test
    fun `the current user's id from either shape of Grocy's answer`() {
        fun reply(text: String) = GrocyReply(200, text, "application/json")
        assertEquals(4, GrocyHouseholdSource.currentUserId(reply("""{"id":4,"username":"sam"}""")))
        assertEquals(5, GrocyHouseholdSource.currentUserId(reply("""[{"id":"5","username":"sam"}]""")))
        assertNull(GrocyHouseholdSource.currentUserId(reply("[]")))
    }

    private val sam = ChorePerson(1, "Sam")
    private val alex = ChorePerson(2, "Alex")
    private val kim = ChorePerson(3, "Kim")

    @Test
    fun `by person lists people in Grocy's order and the shared chores last`() {
        val today = now.toLocalDate().atStartOfDay()
        val chores = listOf(
            chore(1, today, assignee = 2, rotation = listOf(1, 2)),
            chore(2, today, name = "Water plants"),
            chore(3, today, assignee = 1, rotation = listOf(1, 2)),
        )
        val groups = ChoreSchedule.byPerson(chores, listOf(sam, alex, kim), now, soonDays = 5, myUserId = 2, locale = locale)
        assertEquals(listOf(sam, alex, null), groups.map { it.person })
        assertTrue(groups.last().shared)
        assertEquals(listOf(2), groups.last().rows.map { it.first.id })
        // Kim takes turns at nothing, so isn't listed
        assertFalse(groups.any { it.person == kim })
        assertEquals(listOf(false, true, false), groups.map { it.me })
    }

    @Test
    fun `by person shows whoever is in a rotation, even with nothing their turn`() {
        val chores = listOf(chore(1, now.toLocalDate().atStartOfDay(), assignee = 1, rotation = listOf(1, 3)))
        val groups = ChoreSchedule.byPerson(chores, listOf(sam, alex, kim), now, soonDays = 5, myUserId = null, locale = locale)
        assertEquals(listOf(sam, kim), groups.map { it.person })
        val idle = groups[1]
        assertTrue(idle.rows.isEmpty())
        assertEquals(0, idle.dueNow)
        assertEquals(0, idle.notYet)
    }

    @Test
    fun `without Grocy's user list, by person names people from their chores`() {
        val chores = listOf(
            chore(1, null, assignee = 4, assigneeName = "Robin"),
            chore(2, null, assignee = 4, assigneeName = "Robin"),
            chore(3, null, assignee = 5),
        )
        val groups = ChoreSchedule.byPerson(chores, emptyList(), now, soonDays = 5, myUserId = 4, locale = locale)
        // Someone with no name to show is left out, as Web does
        assertEquals(listOf(ChorePerson(4, "Robin")), groups.map { it.person })
        assertTrue(groups.single().me)
    }

    @Test
    fun `there is no shared group when every chore is someone's turn`() {
        val chores = listOf(chore(1, null, assignee = 1, rotation = listOf(1)))
        val groups = ChoreSchedule.byPerson(chores, listOf(sam), now, soonDays = 5, myUserId = null, locale = locale)
        assertFalse(groups.any { it.shared })
    }

    @Test
    fun `each person's rows are late, today and soon, soonest first, and the rest are counted`() {
        val day = now.toLocalDate()
        val chores = listOf(
            chore(1, day.plusDays(2).atStartOfDay(), assignee = 1, name = "Bins"),
            chore(2, day.minusDays(1).atStartOfDay(), assignee = 1, name = "Sheets"),
            chore(3, day.atStartOfDay(), assignee = 1, name = "b fish"),
            chore(4, day.atStartOfDay(), assignee = 1, name = "A dog"),
            chore(5, day.plusDays(20).atStartOfDay(), assignee = 1, name = "Gutters"),
            chore(6, null, assignee = 1, name = "Batteries"),
        )
        val sams = ChoreSchedule.byPerson(chores, listOf(sam), now, soonDays = 5, myUserId = null, locale = locale).single()
        assertEquals(listOf(2, 4, 3, 1), sams.rows.map { it.first.id })
        assertEquals(1, sams.late)
        assertEquals(3, sams.dueNow)
        // Gutters (later) and Batteries (no schedule)
        assertEquals(2, sams.notYet)
    }

    @Test
    fun `by person's rows say when in a word or two`() {
        val day = now.toLocalDate()
        fun short(c: Chore) = ChoreSchedule.shortDue(c, due(c), now, locale)
        assertEquals("Late", short(chore(1, day.minusDays(2).atStartOfDay())))
        assertEquals("Late", short(chore(1, now.withHour(9), dateOnly = false)))
        assertEquals("Today", short(chore(1, day.atStartOfDay())))
        assertEquals(ChoreSchedule.timeText(now.withHour(18), locale), short(chore(1, now.withHour(18), dateOnly = false)))
        assertEquals("Tomorrow", short(chore(1, day.plusDays(1).atStartOfDay())))
        assertEquals("Sat", short(chore(1, day.plusDays(3).atStartOfDay())))
        assertEquals("Dec 30", short(chore(1, day.plusDays(14).atStartOfDay())))
    }

    @Test
    fun `who takes turns comes from the chore's assignment`() {
        assertEquals(listOf(1, 2), ChoreMapper.rotationOf(GrocyChoreDto(id = 1, assignmentType = "in-alphabetical-order", assignmentConfig = "1, 2,2")))
        assertEquals(emptyList<Int>(), ChoreMapper.rotationOf(GrocyChoreDto(id = 1, assignmentType = "no-assignment", assignmentConfig = "1,2")))
        assertEquals(emptyList<Int>(), ChoreMapper.rotationOf(GrocyChoreDto(id = 1)))
        assertEquals(emptyList<Int>(), ChoreMapper.rotationOf(null))
        val people = ChoreMapper.toPeople(listOf(GrocyUserDto(id = 1, username = "sam", firstName = "Sam"), GrocyUserDto(id = 2)))
        assertEquals(listOf(ChorePerson(1, "Sam")), people)
    }

    @Test
    fun `people go by first name, with a last initial when two share it`() {
        val users = listOf(
            GrocyUserDto(id = 1, username = "samk", firstName = "Sam", lastName = "Kim"),
            GrocyUserDto(id = 2, username = "saml", firstName = "sam", lastName = "Lee"),
            GrocyUserDto(id = 3, username = "ana", firstName = "Ana", lastName = "Ruiz"),
            GrocyUserDto(id = 4, username = "jop", firstName = "Jo", lastName = "Park"),
            GrocyUserDto(id = 5, username = "jopi", firstName = "Jo", lastName = "Pine"),
            GrocyUserDto(id = 6, username = "kid", displayName = "Kiddo"),
        )
        assertEquals(
            listOf("Sam K.", "sam L.", "Ana", "Jo Park", "Jo Pine", "Kiddo"),
            ChoreMapper.toPeople(users).map { it.name },
        )
    }

    @Test
    fun `a pause comes from Basil Server and reads as words`() {
        val chores = ChoreMapper.toChores(
            current = listOf(
                GrocyChoreCurrentDto(
                    choreId = 1, choreName = "Pack snacks", nextEstimatedExecutionTime = "2027-01-05 07:00:00",
                    pausedUntil = "2027-01-04", isPaused = 1,
                ),
                GrocyChoreCurrentDto(
                    choreId = 2, choreName = "Pack lunch", nextEstimatedExecutionTime = "2027-01-05 07:00:00",
                    pausedFrom = "2026-12-24", pausedUntil = "2027-01-04", isPaused = 0,
                ),
                GrocyChoreCurrentDto(choreId = 3, choreName = "Bins", nextEstimatedExecutionTime = "2026-12-17 07:00:00"),
            ),
            definitions = emptyList(),
            users = emptyList(),
            locale = locale,
        )
        val (snacks, lunch, bins) = chores
        assertTrue(snacks.paused)
        assertNull(snacks.pausedFrom)
        assertEquals(LocalDate.of(2027, 1, 4), snacks.pausedUntil)
        assertEquals("Paused until Jan 4", ChoreSchedule.pauseText(snacks, locale))
        // One still to come isn't on yet
        assertFalse(lunch.paused)
        assertEquals("Pausing Dec 24 to Jan 4", ChoreSchedule.pauseText(lunch, locale))
        // grocy, or no pause
        assertFalse(bins.paused)
        assertNull(ChoreSchedule.pauseText(bins, locale))
        assertFalse(GrocyFeatures().chorePause)
    }

    @Test
    fun `a reschedule is for the next time only and reads as words`() {
        val users = listOf(GrocyUserDto(id = 1, firstName = "Sam"), GrocyUserDto(id = 2, firstName = "Alex"))
        val chores = ChoreMapper.toChores(
            current = listOf(
                GrocyChoreCurrentDto(
                    choreId = 1, choreName = "Bins", nextEstimatedExecutionTime = "2026-12-31 00:00:00",
                    nextExecutionAssignedToUserId = 1, isRescheduled = 1, isReassigned = 1,
                ),
                GrocyChoreCurrentDto(
                    choreId = 2, choreName = "Dishes", nextEstimatedExecutionTime = "2026-12-17 00:00:00",
                    nextExecutionAssignedToUserId = 2, isRescheduled = 0, isReassigned = 1,
                ),
                GrocyChoreCurrentDto(choreId = 3, choreName = "Plants", nextEstimatedExecutionTime = "2026-12-20 00:00:00", isRescheduled = 1),
                GrocyChoreCurrentDto(choreId = 4, choreName = "Fish", nextEstimatedExecutionTime = "2026-12-17 08:00:00"),
            ),
            definitions = emptyList(),
            users = users,
            locale = locale,
        )
        val (bins, dishes, plants, fish) = chores
        assertTrue(bins.rescheduled && bins.reassigned)
        assertEquals("Moved to Thu, Dec 31 \u00b7 Sam\u2019s turn", ChoreSchedule.onceText(bins, mine = false, locale = locale))
        assertEquals("Your turn", ChoreSchedule.onceText(dishes, mine = true, locale = locale))
        assertEquals("Moved to Sun, Dec 20", ChoreSchedule.onceText(plants, mine = false, locale = locale))
        // grocy before 4.0, or nothing rescheduled
        assertFalse(fish.rescheduled || fish.reassigned)
        assertNull(ChoreSchedule.onceText(fish, mine = false, locale = locale))
    }
}
