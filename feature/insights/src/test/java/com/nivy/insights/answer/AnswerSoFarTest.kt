package com.nivy.insights.answer

import com.nivy.data.insights.AnswerRole
import io.kotest.matchers.collections.shouldStartWith
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import org.junit.Test

/** What there is to read of an answer while it's written, a character at a time or cut anywhere. */
class AnswerSoFarTest {
    @Test
    fun `a sentence is there to read once it's closed, and so is a panel, with all in it`() {
        val first = """{"answer":[{"text":"Rent was {c.1.avg}","role":"answer"}"""
        answerSoFar(first.dropLast(1)).shouldBeNull()
        answerSoFar(first) shouldBe AnswerSoFar(answerOf(listOf(Sentence)).withoutPanels(), whole = false)

        // and a panel's own lists and figures close inside it
        val panel = Rows.toString()
        answerSoFar("""$first],"panels":[${panel.dropLast(1)}""") shouldBe
            AnswerSoFar(answerOf(listOf(Sentence)).withoutPanels(), whole = false)
        answerSoFar("""$first],"panels":[$panel""") shouldBe
            AnswerSoFar(answerOf(listOf(Sentence), listOf(Rows)), whole = false)
    }

    @Test
    fun `cut anywhere, an answer reads as its first sentences and panels, never fewer as more is written`() {
        // given: words that hold the marks JSON is made of
        val answer = answerOf(
            sentences = listOf(Sentence, sentence("""A \ and a "quote", {c.1.avg}, a ] and a }"""), sentence("[{")),
            panels = listOf(Rows, panel("finding", finding = "\\"), Rows),
        )
        val written = answer.toString()

        // then
        var before = 0
        (0..written.length).forEach { length ->
            val soFar = answerSoFar(written.take(length))
            val read = soFar?.json.parts("answer") + soFar?.json.parts("panels")
            (answer.parts("answer") + answer.parts("panels")) shouldStartWith read
            read.size shouldBeGreaterThanOrEqual before
            before = read.size
            (soFar?.whole == true) shouldBe (length == written.length)
        }
        answerSoFar(written) shouldBe AnswerSoFar(answer, whole = true)
    }

    @Test
    fun `what's around the answer is passed over, as a code fence is`() {
        val answer = answerOf(listOf(Sentence), listOf(Rows))
        listOf("```json\n$answer\n```", "Here it is:\n$answer", "$answer Rent } is ] fixed").forEach { text ->
            answerSoFar(text) shouldBe AnswerSoFar(answer, whole = true)
        }
    }

    @Test
    fun `there's nothing to read of what isn't JSON, or isn't an object`() {
        listOf(
            "",
            "{",
            "Spending was highest in November",
            """["Rent"]""",
            """{"answer":[}]""",
            """{"answer":[{"text"}]}""",
            "}{",
        ).forEach { answerSoFar(it).shouldBeNull() }
    }

    private fun JsonObject?.parts(list: String): List<JsonElement> = this?.get(list)?.jsonArray.orEmpty()

    private fun JsonObject.withoutPanels() = JsonObject(this - "panels")

    private companion object {
        val Sentence = sentence("Rent was {c.1.avg}", AnswerRole.Answer)
        val Rows = panel(
            "rows",
            title = "Rent",
            items = listOf(item("Rent", "{c.1.avg}"), item("A year", "{c.1.total}")),
        )
    }
}
