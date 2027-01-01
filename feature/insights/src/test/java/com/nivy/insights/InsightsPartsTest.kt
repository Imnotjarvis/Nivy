package com.nivy.insights

import com.nivy.ui.R
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

/** How words of an answer's are written after others, in the grey line under a question, and what a failure says. */
class InsightsPartsTest {
    @Test
    fun `after other words a slider's name starts small`() {
        mapOf(
            "Shopping a month" to "shopping a month",
            "Marching band" to "marching band",
            "Sunglasses a year" to "sunglasses a year",
            "A trip in March" to "a trip in March",
        ).forEach { (name, within) -> withClue(name) { name.withinWords() shouldBe within } }
    }

    @Test
    fun `a month's name, a weekday's, or one in capitals keeps its own`() {
        listOf(
            "November shopping",
            "November's shopping",
            "Nov shopping",
            "May 2027",
            "Saturday takeaway",
            "Saturdays out",
            "Sat takeaway",
            "TV a month",
        ).forEach { name -> withClue(name) { name.withinWords() shouldBe name } }
    }

    @Test
    fun `where OpenRouter couldn't answer, another model may, as one it doesn't know never does`() {
        InsightsFailure.Failed.words() shouldBe (R.string.insights_failed to R.string.insights_unreadable_text)
    }

    @Test
    fun `no words stay none`() {
        "".withinWords() shouldBe ""
    }
}
