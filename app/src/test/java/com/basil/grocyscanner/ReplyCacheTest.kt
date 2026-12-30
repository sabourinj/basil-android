package com.basil.grocyscanner

import com.basil.grocyscanner.data.Connectivity
import com.basil.grocyscanner.data.remote.GrocyApi
import com.basil.grocyscanner.data.repository.OfflineChanges
import com.basil.grocyscanner.data.repository.PendingChange
import com.basil.grocyscanner.data.remote.ReplyCache
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

class ReplyCacheTest {

    private val server = "https://basil.example"

    // What the fake server does next: answer with this body, or drop the connection
    private var answer: String? = """[{"chore_id":1}]"""
    private var calls = 0

    private fun api(key: String = "key-1") = GrocyApi(server, key, HttpClient(MockEngine {
        calls++
        val body = answer ?: throw java.net.ConnectException("no route")
        respond(body, HttpStatusCode.OK, headersOf("Content-Type", "application/json"))
    }))

    @Before
    fun setUp() {
        ReplyCache.dir = Files.createTempDirectory("replies").toFile()
        Connectivity.reset()
        Connectivity.serverUrl = server
    }

    @After
    fun tearDown() {
        ReplyCache.dir = null
        Connectivity.reset()
    }

    @Test
    fun aReadIsAnsweredFromWhatWasKeptWhenTheServerDrops() = runBlocking {
        assertEquals(1, api().getChores().size)
        answer = null
        // The server's gone: the last answer stands in
        assertEquals(1, api().getChores().size)
        assertFalse(Connectivity.isOnline)
    }

    @Test
    fun offlineTheKeptAnswerComesWithoutAskingTheServer() = runBlocking {
        api().getChores()
        Connectivity.failed("$server/api/chores")
        val before = calls
        api().getChores()
        assertEquals(before, calls)
    }

    @Test
    fun anotherUsersAnswersAreNeverServed() {
        runBlocking { api("key-1").getChores() }
        answer = null
        val failed = runCatching { runBlocking { api("key-2").getChores() } }
        assertTrue(failed.isFailure)
    }

    @Test
    fun withNothingKeptTheFailureStands() {
        answer = null
        assertTrue(runCatching { runBlocking { api().getChores() } }.isFailure)
    }

    @Test
    fun secretsAndTheServersOwnInfoAreNotKept() {
        assertFalse(ReplyCache.keeps("admin/api-keys"))
        assertFalse(ReplyCache.keeps(ReplyCache.SYSTEM_INFO))
        assertTrue(ReplyCache.keeps("chores"))
    }

    @Test
    fun keysDifferByAccountAndQuery() {
        val a = ReplyCache.key("a", "$server/api/objects/meal_plan", listOf("query[]" to "day>=2027-01-01"))
        assertNotEquals(a, ReplyCache.key("b", "$server/api/objects/meal_plan", listOf("query[]" to "day>=2027-01-01")))
        assertNotEquals(a, ReplyCache.key("a", "$server/api/objects/meal_plan", listOf("query[]" to "day>=2027-01-08")))
        assertEquals(a, ReplyCache.key("a", "$server/api/objects/meal_plan", listOf("query[]" to "day>=2027-01-01")))
    }

    @Test
    fun signingOutForgetsEverything() {
        ReplyCache.write("k", "[]")
        assertNotNull(ReplyCache.read("k"))
        ReplyCache.clear()
        assertNull(ReplyCache.read("k"))
    }

    // ------------------------------------------------------------------ chores done offline

    private fun done(base: String?) = PendingChange.ChoreDone("c", server, 1, "Marking done Trash", 1, "2027-01-01 08:00:00", baseLastTracked = base)

    @Test
    fun aChoreNobodyElseDidGoes() {
        assertNull(OfflineChanges.choreConflict(done("2026-12-28 07:00:00"), "2026-12-28 07:00:00"))
        assertNull(OfflineChanges.choreConflict(done(null), null))
    }

    @Test
    fun aChoreDoneOnAnotherDeviceMeanwhileIsntCountedTwice() {
        assertNotNull(OfflineChanges.choreConflict(done("2026-12-28 07:00:00"), "2027-01-01 07:30:00"))
        assertNotNull(OfflineChanges.choreConflict(done(null), "2027-01-01 07:30:00"))
    }

    @Test
    fun choresWaitingAreThisServersOnly() {
        val mine = done(null)
        val other = mine.copy(id = "d", choreId = 2, serverUrl = "https://other.example")
        assertEquals(setOf(1), OfflineChanges.choresWaiting(listOf(mine, other), server).keys)
    }
}
