package com.nivy.insights.scene

import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldStartWith
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Test

/** What there is to read of a reply, by its parts: whole, as it's written, and with its brackets wrong. */
class ReplyTest {
    private val rent = said("s1", "Rent was {c.1.avg} a month", role = "answer")
    private val food = said("s2", "Groceries were {c.2.avg}")
    private val shares = part("h1", "Hundred", """"whole":"{x}","parts":[{"label":"Rent","value":"{c.1.avg}"}]""")

    private fun parsed(part: String): JsonObject = Json.parseToJsonElement(part).jsonObject

    private fun lines(vararg messages: String): String = messages.joinToString("\n")

    // The parts there are to read of [text], whichever surface they're for.
    private fun partsIn(text: String): List<JsonObject> = replyIn(text).parts.map { it.part }

    @Test
    fun `the parts, the data and the surfaces of whole messages are read, in the order they came`() {
        val reply = replyIn(lines(made("a2"), setTo("a2", """"cap":200"""), written("a2", rent, shares)))

        reply.made shouldContainExactly listOf("a2")
        reply.named shouldContainExactly listOf("a2")
        reply.data shouldContainExactly listOf(Reply.Data("a2", "set/cap", 200.0))
        reply.parts shouldContainExactly
            listOf(Reply.Part("a2", parsed(rent)), Reply.Part("a2", parsed(shares)))
        reply.cut.shouldBeFalse()
    }

    @Test
    fun `a closing brace too many is passed over, wherever it is`() {
        val whole = partsIn(written("a1", rent, food))
        listOf(
            written("a1", rent, food) + "}",
            written("a1", "$rent}", food),
            written("a1", "$rent}}}", food),
            written("a1", rent, food).replace("]}}", "]}}}"),
            "}" + written("a1", rent, food),
        ).forEach { partsIn(it) shouldBe whole }
    }

    @Test
    fun `a brace missing loses only what it's of`() {
        // the sentence never closed goes, what's after it doesn't
        partsIn(written("a1", rent.dropLast(1), food)) shouldContainExactly listOf(parsed(food))
        // a figure's own brace takes its part with it, and the next one stays
        partsIn(written("a1", shares.replace(""".avg}"}""", """.avg}""""), food)) shouldContainExactly
            listOf(parsed(food))
        // and a message's own takes nothing
        partsIn(made("a1").dropLast(1) + "\n" + written("a1", rent).dropLast(2)) shouldContainExactly
            listOf(parsed(rent))
    }

    @Test
    fun `a quote missing loses only the part it's in`() {
        // after a name, after a value, and at the start of one
        partsIn(written("a1", rent.replace("\"text\"", "\"text"), food)) shouldContainExactly listOf(parsed(food))
        partsIn(written("a1", rent.replace(" a month\"", " a month"), food)) shouldContainExactly listOf(parsed(food))
        partsIn(written("a1", food.replace("\"Groceries", "Groceries"), rent) + "\n" + written("a1", shares))
            .last() shouldBe parsed(shares)
    }

    @Test
    fun `a string ends with its line`() {
        val text = written("a1", rent.replace(" a month\"", " a\nmonth\""), food) + "\n" + written("a1", shares)
        partsIn(text).last() shouldBe parsed(shares)
    }

    @Test
    fun `a fence and words around the messages are passed over`() {
        val messages = made("a1") + "\n" + written("a1", rent, food)
        val whole = replyIn(messages)

        replyIn("```json\n$messages\n```") shouldBe whole
        replyIn("Here's the answer you asked for:\n\n$messages\n\nI hope it helps, \"truly\" [1].") shouldBe whole
    }

    @Test
    fun `messages over many lines, or in one list, are read the same`() {
        val messages = listOf(made("a1"), setTo("a1", """"cap":200"""), written("a1", rent, food))
        val whole = replyIn(messages.joinToString("\n"))
        val pretty = Json { prettyPrint = true }
        val spread = messages.map { pretty.encodeToString(JsonObject.serializer(), parsed(it)) }

        replyIn(spread.joinToString("\n")) shouldBe whole
        replyIn(messages.joinToString(",", "[", "]")) shouldBe whole
        replyIn(messages.joinToString("")) shouldBe whole
    }

    @Test
    fun `what's in a string is never taken for a bracket or a property`() {
        val odd = said("s1", """A \"quote\", a \\, {c.1.avg}, a ] and a }, \"id\": a [ and a {""")
        partsIn(written("a1", odd, food)) shouldContainExactly listOf(parsed(odd), parsed(food))
    }

    @Test
    fun `an object with an id or a component alone is no part, and one inside a part isn't its own`() {
        val held = """{"id":"g1","component":"Figures","items":[{"id":"c.1"},{"component":"Rent"}]}"""
        partsIn(written("a1", """{"id":"a"}""", """{"component":"Panel"}""", held)) shouldContainExactly
            listOf(parsed(held))
        partsIn(written("a1", """{"id":7,"component":"Panel"}""", """{"id":"","component":"Panel"}""")).shouldBeEmpty()
    }

    @Test
    fun `data is read at every path a number is at, however its path is written`() {
        fun dataOf(model: String) = replyIn("""{"updateDataModel":{"surfaceId":"a1",$model}}""").data
            .map { it.path to it.value }

        dataOf(""""path":"/set","value":{"cap":200,"trip":12.5}""") shouldContainExactly
            listOf("set/cap" to 200.0, "set/trip" to 12.5)
        dataOf(""""path":"/set/cap","value":200""") shouldContainExactly listOf("set/cap" to 200.0)
        dataOf(""""path":"set/cap/","value":"200"""") shouldContainExactly listOf("set/cap" to 200.0)
        dataOf(""""path":"/","value":{"set":{"cap":200},"view":{"by":1}}""") shouldContainExactly
            listOf("set/cap" to 200.0, "view/by" to 1.0)
        dataOf(""""value":{"set":{"cap":200}}""") shouldContainExactly listOf("set/cap" to 200.0)
        dataOf(""""path":"/set","value":{"cap":"a lot","trip":null,"on":true,"all":[1,2]}""").shouldBeEmpty()
        dataOf(""""path":"/set"""").shouldBeEmpty()
        dataOf(""""path":"","value":200""").shouldBeEmpty()
    }

    @Test
    fun `a part is for the surface named last before it, and the last of an id stands`() {
        val anew = said("s1", "Rent was {c.1.2026-11}", role = "answer")
        val reply = replyIn(lines(written("a3", rent, food), written("a1", shares), written("a3", anew)))

        reply.partsOf("a3", own = "a3") shouldBe mapOf("s1" to parsed(anew), "s2" to parsed(food))
        reply.partsOf("a1", own = "a3") shouldBe mapOf("h1" to parsed(shares))
        reply.partsOf("a2", own = "a3") shouldBe emptyMap()
    }

    @Test
    fun `parts with no surface named before them are the answer's own`() {
        val reply = replyIn("$rent\n${written("a3", food)}")

        reply.partsOf("a3", own = "a3").keys shouldBe setOf("s1", "s2")
        reply.partsOf("a1", own = "a3") shouldBe emptyMap()

        // and with none named at all, all of them are
        val none = replyIn("$rent\n$food")
        none.own(setOf("a1")).shouldBeNull()
        none.partsOf(null, own = null).keys shouldBe setOf("s1", "s2")
    }

    @Test
    fun `the answer's own surface is the first made, else one the request hadn't, else the one with a root`() {
        val asked = setOf("a1", "a2")
        // a panel of an earlier answer changed first, then the answer
        replyIn(written("a1", shares) + made("a3") + written("a3", root("s1"))).own(asked) shouldBe "a3"
        // one made under the name of an earlier answer is the answer all the same
        replyIn(made("a1") + written("a1", root("s1"), rent)).own(asked) shouldBe "a1"
        // none made
        replyIn(written("a1", shares) + written("a7", rent)).own(asked) shouldBe "a7"
        replyIn(written("a2", shares) + written("a1", root("s1"), rent)).own(asked) shouldBe "a1"
        replyIn(written("a2", shares)).own(asked).shouldBeNull()
    }

    @Test
    fun `it's cut while something's open, or a string is`() {
        val text = written("a1", rent)
        (1 until text.length).forEach { replyIn(text.take(it)).cut.shouldBeTrue() }
        replyIn(text).cut.shouldBeFalse()
        replyIn("").cut.shouldBeFalse()
    }

    @Test
    fun `cut anywhere, a reply reads as its first parts, never fewer as more is written`() {
        val text = lines(made("a1"), setTo("a1", """"cap":200"""), written("a1", rent, food, shares))
        val whole = replyIn(text)
        var before = 0
        (0..text.length).forEach { length ->
            val soFar = replyIn(text.take(length))
            whole.parts shouldStartWith soFar.parts
            whole.data shouldStartWith soFar.data
            soFar.parts.size shouldBeGreaterThanOrEqual before
            before = soFar.parts.size
        }
        before shouldBe 3
    }

    @Test
    fun `text that's no reply has nothing to read, whatever is in it`() {
        listOf(
            "", " ", "Rent was the most.", "{", "}", "[", "]", "\"", "\\", "\"\\", "{}}}]]", "]}[{", "{{{{", "[[\"a",
            ":::", "{:}", "{\"id\"", "{\"id\":", "{\"id\":\"a\",\"component\":", "\"id\":\"a\",\"component\":\"Panel\"",
            "{\"id\":\"a\",\"component\":\"Panel\",}", "{\"id\":\"a\" \"component\":\"Panel\"}", "\u0000{\"\uD83D",
        ).forEach { text ->
            val reply = replyIn(text)
            reply.parts.shouldBeEmpty()
            reply.data.shouldBeEmpty()
            reply.own(emptySet()).shouldBeNull()
        }
    }
}
