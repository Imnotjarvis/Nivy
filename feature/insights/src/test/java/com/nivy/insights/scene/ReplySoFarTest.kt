package com.nivy.insights.scene

import com.nivy.data.insights.SavedStops
import com.nivy.data.insights.SavedTurn
import io.kotest.assertions.withClue
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * What the page shows of an answer while it's written, cut at every character of it: what will be there once
 * it's whole, more of it each time, and never half of a sentence, or of a panel, or of a change to one.
 */
class ReplySoFarTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    // Goes through the [reply] to a [question] asked after those [before], a character more at a time.
    private suspend fun written(question: String, reply: String, before: List<SavedTurn> = emptyList()) {
        val asked = asked(question, before)
        val whole = readingOf(asked, before).read(reply, over = true).turn.shouldNotBeNull().shownAfter(before)
        val reading = readingOf(asked, before)
        var shown = Scene(emptyList(), emptyList())
        (0..reply.length).forEach { length ->
            withClue("after $length characters, ${reply.take(length).takeLast(40)}") {
                val read = reading.read(reply.take(length), over = false)
                val scene = read.turn?.shownAfter(before) ?: Scene(emptyList(), emptyList())
                // it's all in the whole answer, as it is there, in the same order
                whole.sentences.filter { it in scene.sentences } shouldBe scene.sentences
                whole.panels.filter { it in scene.panels } shouldBe scene.panels
                // and what was there still is
                scene.sentences.filter { it in shown.sentences } shouldBe shown.sentences
                scene.panels.filter { it in shown.panels } shouldBe shown.panels
                shown = scene
            }
        }
        // all that's left to come is what it changed of earlier answers
        shown.sentences shouldBe whole.sentences
        shown.panels shouldBe whole.panels.filter { it.scene == 0 }
        val read = reading.read(reply, over = true)
        read.turn?.shownAfter(before) shouldBe whole
        read.whole.shouldBeTrue()
    }

    // What this turn shows, but for how far its sliders go, which is less the more follows them.
    private fun SavedTurn.shownAfter(before: List<SavedTurn>): Scene {
        val scene = sceneOf(this, before + this)
        return scene.copy(
            panels = scene.panels.map { panel ->
                when (panel) {
                    is ScenePanel.Nivys -> panel
                    is ScenePanel.OfParts -> panel.copy(
                        parts = panel.parts.map { part ->
                            if (part is ScenePart.Slider) part.copy(stops = SavedStops(0.0, 0.0, 1.0)) else part
                        },
                    )
                }
            },
        )
    }

    @Test
    fun `a first answer`() = runTest {
        written(SampleQuestions[0], replyAt("chat/1-where-it-went"))
    }

    @Test
    fun `an answer with two views`() = runTest {
        written("What did November go on?", replyAt("chat/two-views"))
    }

    @Test
    fun `an answer with a slider`() = runTest {
        written(SampleQuestions[2], replyAt("chat/3-a-cap"), sampleChat(2))
    }

    @Test
    fun `a follow-up that changes the panel before it, its slider moved`() = runTest {
        written(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"), sampleChat(3).moved("shopping", 120.0))
    }

    @Test
    fun `an answer with two panels a slider moves`() = runTest {
        written("Can I afford a 1,500 laptop?", replyAt("replies/laptop-tried"))
    }

    @Test
    fun `an answer with a panel of Nivy's own`() = runTest {
        written("How did this year go?", replyAt("replies/year-1"))
    }

    @Test
    fun `an answer with a quote missing`() = runTest {
        val question = "Is my food spending getting out of hand?"
        val reply = replyAt("replies/food-quote-missing")
        val reading = readingOf(asked(question))
        (0..reply.length).forEach { length ->
            val turn = reading.read(reply.take(length), over = false).turn
            if (turn != null) sceneOf(turn, listOf(turn)).panels.shouldBeEmpty()
        }
        reading.read(reply, over = true).turn.shouldNotBeNull()
    }

    @Test
    fun `an amount of nobody's waits for its slider, never read as where the one before it was`() = runTest {
        // given: 135, half of an average, where the slider before was at 200
        val before = sampleChat(3)
        val panel = part("p1", "Panel", """"title":"With half",${children("x1", "v1")}""")
        val figure = part("x1", "Figures", """"items":[{"label":"Shopping","value":"{set.shopping}"}]""")
        val most = """"most":"{c.3.2026-11}""""
        val slider = part("v1", "Slider", """"label":"A month",$most,"value":{"path":"/set/shopping"}""")
        val sentence = "With shopping at {set.shopping}, rent is {c.1.avg}"
        val reply = answered(listOf("p1"), panel, figure, slider, set = """"shopping":135""", sentence = sentence)

        // then
        written("What if I halve it?", reply, before)
        val come = reply.indexOf(slider) + slider.length
        val reading = readingOf(asked("What if I halve it?", before), before)
        reading.read(reply.take(come - 1), over = false).turn.shouldBeNull()
        reading.read(reply.take(come), over = false).turn.shouldNotBeNull()
    }

    @Test
    fun `an answer over many lines, in a fence`() = runTest {
        val spread = replyAt("chat/1-where-it-went").replace("{\"", "{\n  \"").replace("},", "},\n")
        written(SampleQuestions[0], "Here it is:\n```json\n$spread\n```")
    }

    @Test
    fun `what's read so far is the same read a character at a time or at once`() = runTest {
        // given
        val before = sampleChat(3)
        val asked = asked(SampleQuestions[3], before)
        val reply = replyAt("chat/4-a-trip")
        val reading = readingOf(asked, before)

        // then
        (0..reply.length).forEach { length ->
            val soFar = reading.read(reply.take(length), over = false)
            if (length % Often == 0) soFar shouldBe readingOf(asked, before).read(reply.take(length), over = false)
        }
    }

    @Test
    fun `nothing is shown until a sentence is whole`() = runTest {
        // given
        val reply = answered(emptyList())
        val end = reply.indexOf(RentSaid) + RentSaid.length
        val reading = readingOf(asked("Is 300 enough?"))

        // then: its words are all there, but for the quote and the brace after them
        reading.read(reply.take(end), over = true).turn.shouldBeNull()
        reading.read(reply.take(end + 1), over = true).turn.shouldBeNull()
        reading.read(reply.take(end + 2), over = true).turn.shouldNotBeNull().shownAfter(emptyList()).sentences shouldBe
            listOf(RentShown)
    }

    private companion object {
        const val Often = 50
    }
}
