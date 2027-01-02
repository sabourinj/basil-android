package com.basil.grocyscanner

import com.basil.grocyscanner.domain.model.DueDateGemini
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** The date prompt's "Ask Gemini": the question, and reading its answer. */
class DueDateGeminiTest {
    private val today = LocalDate.of(2026, 6, 1)

    @Test fun readsTheDate() = assertEquals(LocalDate.of(2027, 3, 15), DueDateGemini.parse("""{"found": true, "date": "2027-03-15"}""", today))
    @Test fun readsAFencedAnswer() =
        assertEquals(LocalDate.of(2027, 3, 15), DueDateGemini.parse("```json\n{\"found\": true, \"date\": \"2027-03-15\"}\n```", today))
    @Test fun notFound() = assertNull(DueDateGemini.parse("""{"found": false, "date": ""}""", today))
    @Test fun notADate() = assertNull(DueDateGemini.parse("""{"found": true, "date": "March 15"}""", today))
    @Test fun notJson() = assertNull(DueDateGemini.parse("I can't see a date", today))
    @Test fun implausibleDate() = assertNull(DueDateGemini.parse("""{"found": true, "date": "2019-03-15"}""", today))
    @Test fun farFuture() = assertNull(DueDateGemini.parse("""{"found": true, "date": "2099-03-15"}""", today))

    @Test fun promptGivesTodayAndAsksForIso() {
        val prompt = DueDateGemini.buildPrompt(today)
        assertTrue("2026-06-01" in prompt)
        assertTrue("YYYY-MM-DD" in prompt)
    }
}
