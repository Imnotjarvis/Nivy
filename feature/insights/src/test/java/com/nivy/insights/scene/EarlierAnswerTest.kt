package com.nivy.insights.scene

import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.InsightsSample
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.scene.ScenePart.Figures
import com.nivy.insights.scene.ScenePart.Slider
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.maps.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * A follow-up over the same totals, which can change the panels of the answers before it: "a1" is the first of
 * them, its own the one after the last. Shopping was 270.44 a month, 635.72 was saved.
 */
class EarlierAnswerTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun figure(id: String, value: String) =
        part(id, "Figures", """"items":[{"label":"What it comes to","value":"$value"}]""")

    private fun titled(id: String, title: String, vararg held: String) =
        part(id, "Panel", """"title":"$title",${children(*held)}""")

    private fun slider(name: String, most: String = "{c.3.2026-11}") =
        part("v1", "Slider", """"label":"Shopping","most":"$most","value":{"path":"/set/$name"}""")

    // An answer on a [surface] of one [sentence], and what else its root [held], with the [parts] of it.
    private fun own(
        surface: String,
        held: List<String> = emptyList(),
        vararg parts: String,
        sentence: String = RentSaid,
    ): String =
        made(surface) + "\n" +
            written(surface, root("s1", *held.toTypedArray()), said("s1", sentence, role = "answer"), *parts)

    // A chat of one answer, with a cap to slide from 200, and a panel that has nothing to do with it.
    private suspend fun first(): List<SavedTurn> = emptyList<SavedTurn>().andAsked(
        "What if I kept shopping at 200?",
        answered(
            listOf("p1", "p2"),
            titled("p1", "With a cap", "x1", "v1"),
            figure("x1", "{calc:c.3.avg-set.cap}"),
            slider("cap"),
            titled("p2", "Rent", "x2"),
            figure("x2", "{c.1.avg}"),
            set = """"cap":200""",
        ),
    )

    private fun Scene.titles() = ofParts.map { it.title }

    private fun Scene.value() = first<Figures>().items.single().value.written

    @Test
    fun `only the panels a follow-up changed are shown with it, by what they hold too`() = runTest {
        val chat = first()

        // a panel written anew, a part of one, and one it didn't have
        chat.andAsked("And?", own("a2") + written("a1", titled("p2", "What rent was", "x2"))).scene.titles() shouldBe
            listOf("What rent was")
        chat.andAsked("And?", own("a2") + written("a1", figure("x2", "{c.1.total}"))).scene.run {
            titles() shouldBe listOf("Rent")
            value() shouldBe "4,500.00\u00A0EUR"
        }
        val more = written("a1", root("s1", "p1", "p2", "p3"), titled("p3", "More", "x3"), figure("x3", "{c.2.avg}"))
        chat.andAsked("And?", own("a2") + more).scene.titles() shouldBe listOf("More")

        // and in the answer's own order, after the answer's own, 4 at most in all
        val held = listOf("p1", "p2", "p3")
        val three = held.map { titled(it, "New", "y1") } + figure("y1", "{c.2.avg}")
        val both = written("a1", titled("p2", "Rent again", "x2"), titled("p1", "Cap again", "x1", "v1"))
        chat.andAsked("And?", own("a2", held, *three.toTypedArray()) + both).scene.run {
            titles() shouldBe listOf("New", "New", "New", "Cap again")
            panels.map { it.scene } shouldBe listOf(0, 0, 0, 1)
        }
    }

    @Test
    fun `the answer it changed stays as it was`() = runTest {
        // given
        val chat = first()

        // when
        val after = chat.andAsked("And?", own("a2") + written("a1", titled("p1", "Changed", "x1", "v1")))

        // then
        after.first() shouldBe chat.first()
        sceneOf(after.first(), after).titles() shouldBe listOf("With a cap", "Rent")
    }

    @Test
    fun `a change of nothing that's shown isn't one`() = runTest {
        listOf(
            // a sentence, a part nothing holds, one that can't be worked out, and data nothing is bound to
            written("a1", said("s1", "Rent was {c.1.total}", role = "answer")),
            written("a1", figure("x9", "{c.1.avg}")),
            written("a1", figure("x2", "{c.9.avg}")),
            setTo("a1", """"other":5"""),
            // the same data again
            setTo("a1", """"cap":200"""),
            // an answer that isn't in the request
            written("a7", titled("p2", "What rent was", "x2"), figure("x2", "{c.1.avg}")),
        ).forEach { change ->
            val turn = first().andAsked("And?", own("a2") + change).last()
            turn.scenes.size shouldBe 1
            sceneOf(turn, listOf(turn)).panels.shouldBeEmpty()
        }
    }

    @Test
    fun `a slider stays where the person left it, but where the follow-up sets it anew`() = runTest {
        // given
        val chat = first().moved("cap", 120.0)
        val change = written("a1", titled("p1", "Changed", "x1", "v1"))

        // then: 270.44 less 120, the same though the model writes where it started again
        chat.andAsked("And?", own("a2") + change).scene.value() shouldBe "150.44\u00A0EUR"
        chat.andAsked("And?", own("a2") + setTo("a1", """"cap":200""") + change).scene.value() shouldBe
            "150.44\u00A0EUR"
        // and 100 where it's set to that, which alone is a change too
        chat.andAsked("Make it 100", own("a2") + setTo("a1", """"cap":100""") + change).scene.value() shouldBe
            "170.44\u00A0EUR"
        val alone = chat.andAsked("Make it 100", own("a2") + setTo("a1", """"cap":100"""))
        alone.scene.titles() shouldBe listOf("With a cap")
        alone.scene.value() shouldBe "170.44\u00A0EUR"
        alone.scene.set shouldContainExactly listOf(SavedSet("cap", "Shopping", 100.0))
    }

    @Test
    fun `a slider the earlier answer didn't have is added to it`() = runTest {
        // when
        val change = setTo("a1", """"rent":300""") +
            written(
                "a1",
                titled("p2", "Rent", "x2", "v2"),
                figure("x2", "{calc:c.1.avg-set.rent}"),
                part("v2", "Slider", """"label":"Rent","most":"{c.1.avg}","value":{"path":"/set/rent"}"""),
            )
        val scene = first().andAsked("And 300 less rent?", own("a2") + change).scene

        // then
        scene.titles() shouldBe listOf("Rent")
        scene.value() shouldBe "450.00\u00A0EUR"
        scene.first<Slider>().stops.most shouldBe 750.0
    }

    @Test
    fun `an answer changed twice goes on from where the last change and the person left it`() = runTest {
        // given: a trip added to the sample's cap of 120, and then the cap taken to 150
        val chat = sampleChat(3).moved("shopping", 120.0)
            .andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
            .moved("shopping", 150.0, scene = 1)

        // when: the answer to the fifth question names the third's panel alone
        val after = chat.andAsked("Over 6 months?", own("a5") + written("a3", titled("p1", "Half a year", "k1", "v1")))

        // then: the trip is still in it, and the cap where it was left
        after.last().scenes.map { it.answers } shouldContainExactly listOf(5L, 3L)
        after.scene.titles() shouldBe listOf("Half a year")
        after.scene.first<Course>().once?.label shouldBe "Trip"
        after.scene.first<Slider>().value.value shouldBe 150.0
        // while the two before it have theirs
        sceneOf(after[2], after).first<Slider>().value.value shouldBe 120.0
        sceneOf(after[3], after).first<Slider>().value.value shouldBe 150.0
    }

    @Test
    fun `the answer's own words follow the slider of the panel it changed`() = runTest {
        // given
        val sentence = "It'd be {calc:c.3.avg-set.cap} less a month"
        val chat = first().moved("cap", 120.0)
        val after = chat.andAsked(
            "And?",
            own("a2", sentence = sentence) + written("a1", titled("p1", "Changed", "x1", "v1")),
        )

        // then
        after.scene.sentences shouldBe listOf("It'd be 150.44\u00A0EUR less a month")
        after.moved("cap", 100.0, scene = 1).scene.sentences shouldBe listOf("It'd be 170.44\u00A0EUR less a month")
        // and it goes no further than they do
        after.scene.first<Slider>().stops.most shouldBe 270.0
    }

    @Test
    fun `with the slider on no panel of its own, the answer's words stay where it was as it was asked`() = runTest {
        // given
        val chat = first().moved("cap", 120.0)
        val after = chat.andAsked("And?", own("a2", sentence = "With {set.cap}, it'd be {calc:c.3.avg-set.cap} less"))

        // then
        after.scene.sentences shouldBe listOf("With 120.00\u00A0EUR, it'd be 150.44\u00A0EUR less")
        // also once the one before has moved on
        val moved = listOf(after[0].with(0, "set/cap", 50.0), after[1])
        moved.scene.sentences shouldBe after.scene.sentences
        // one that never was is no number
        readingOf(asked("And?", chat), chat).read(own("a2", sentence = "With {set.trip}"), over = true).run {
            turn shouldBe null
            wrote shouldBe true
        }
    }

    @Test
    fun `two answers with a slider of the same name each have their own`() = runTest {
        // given: one of its own at 100 beside the one before at 120, in panels of the same id
        val chat = first().moved("cap", 120.0)
        val reply = made("a2") + setTo("a2", """"cap":100""") +
            written(
                "a2",
                root("s1", "p1"),
                said("s1", "With {set.cap}, it'd be less", role = "answer"),
                titled("p1", "Another", "x1", "v1"),
                figure("x1", "{set.cap}"),
                slider("cap"),
            ) + written("a1", titled("p1", "Changed", "x1", "v1"))
        val after = chat.andAsked("With 100?", reply)

        // when
        val moved = after.moved("cap", 50.0, scene = 0).moved("cap", 200.0, scene = 1).scene

        // then
        moved.sentences shouldBe listOf("With 50.00\u00A0EUR, it'd be less")
        moved.panels.map { it.scene to it.id } shouldBe listOf(0 to "p1", 1 to "p1")
        moved.ofParts.map { it.parts.filterIsInstance<Slider>().single().value.value } shouldBe listOf(50.0, 200.0)
        // and the next question goes with one of them, the first on the page
        moved.set shouldContainExactly listOf(SavedSet("cap", "Shopping", 50.0))
    }

    @Test
    fun `a cap set anew is told only with its slider on the page, which is there again once its panel is`() = runTest {
        // given: 155, which nobody typed, set where the cap is, whose panel can't be drawn, and the other one changed
        val chat = first()
        val broken = setTo("a1", """"cap":155""") + written("a1", figure("x1", "{c.9.avg}"), figure("x2", "{c.2.avg}"))
        val said = own("a2", sentence = "With {set.cap}, rent is {c.1.avg}")

        // then
        readingOf(asked("And lower?", chat), chat).read(said + broken, over = true).turn shouldBe null

        // when: without it, and then that panel written again
        val after = chat.andAsked("And lower?", own("a2") + broken)
        val again = after.andAsked("And?", said.replace("a2", "a3") + written("a1", figure("x1", "{set.cap}")))

        // then
        after.scene.titles() shouldBe listOf("Rent")
        again.scene.titles() shouldBe listOf("With a cap")
        again.scene.sentences shouldBe listOf("With 155.00\u00A0EUR, rent is 750.00\u00A0EUR")
        again.scene.first<Slider>().value.value shouldBe 155.0
    }

    @Test
    fun `an answer with no slider of its own on the page tells its amount only where the earlier one's is at it`() =
        runTest {
            // given: one that has none, and one whose panel can't be drawn, the earlier one's slider at 200
            val chat = first()
            val sentence = "With {set.cap}, rent is {c.1.avg}"
            val without = own("a2", sentence = sentence) + setTo("a2", """"cap":155""")
            val panel = titled("p1", "Another", "x1", "v1")
            val lost = own("a2", listOf("p1"), panel, figure("x1", "{c.9.avg}"), slider("cap"), sentence = sentence) +
                setTo("a2", """"cap":155""")
            val changed = written("a1", titled("p1", "Changed", "x1", "v1"))
            val other = written("a1", titled("p2", "What rent was", "x2"))

            listOf(without, lost).forEach { own ->
                // then: neither beside that slider nor beside what it isn't in
                listOf(changed, other).forEach { change ->
                    readingOf(asked("And lower?", chat), chat).read(own + change, over = true).turn shouldBe null
                }
                // but where it's at 155 as well
                chat.andAsked("And lower?", own + setTo("a1", """"cap":155""") + changed).scene.sentences shouldBe
                    listOf("With 155.00\u00A0EUR, rent is 750.00\u00A0EUR")
            }
        }

    @Test
    fun `an amount that lost its slider stays untold as follow-ups change the rest of that answer`() = runTest {
        // given: 155, which nobody typed, in a panel that can't be drawn, so that only the rent's is on the page
        val cap = arrayOf(titled("p1", "With a cap", "x1", "v1"), slider("cap"))
        val rent = arrayOf(titled("p2", "Rent", "x2"), figure("x2", "{c.1.avg}"))
        val held = listOf("p1", "p2")
        val first = answered(held, *cap, figure("x1", "{c.9.avg}"), *rent, set = """"cap":155""")
        val chat = emptyList<SavedTurn>().andAsked("How could I save more?", first)
        val sentence = "With {set.cap}, rent is {c.1.avg}"
        val renamed = written("a1", titled("p2", "What rent was", "x2"))

        // then: not in the words, also where it's set to the same again, nor in the panel
        listOf(renamed, renamed + setTo("a1", """"cap":155""")).forEach { change ->
            readingOf(asked("And?", chat), chat).read(own("a2", sentence = sentence) + change, over = true)
                .turn shouldBe null
        }
        chat.andAsked("And?", own("a2") + written("a1", figure("x2", "{set.cap}"))).scene.panels.shouldBeEmpty()
        // and not after one more
        val after = chat.andAsked("And?", own("a2") + renamed)
        readingOf(asked("And?", after), after).read(own("a3", sentence = sentence) + renamed, over = true)
            .turn shouldBe null

        // while a later answer's of that name is told where it is
        val own = own("a2", listOf("p1"), *cap, figure("x1", "{set.cap}")) + setTo("a2", """"cap":100""")
        chat.andAsked("With a cap?", own).andAsked("And?", own("a3", sentence = sentence)).scene.sentences shouldBe
            listOf("With 100.00\u00A0EUR, rent is 750.00\u00A0EUR")
    }

    @Test
    fun `numbers of every question before count as typed, and so do the sliders that went with them`() = runTest {
        // given: 350 asked first, a cap left at 130 with the second
        val chat = emptyList<SavedTurn>().andAsked("Is 350 a lot?", answered(emptyList()))
        val set = listOf(SavedSet("cap", "Shopping", 130.0))
        val reply = own("a2", sentence = "350 is {calc:350-130} more than 130, and 450 isn't here")
        suspend fun said(reply: String) = readingOf(asked("And?", chat, set), chat).read(reply, over = true).turn
            ?.let { sceneOf(it, chat + it).sentences }

        said(reply) shouldBe null
        said(reply.replace(", and 450 isn't here", "")) shouldBe listOf("350 is 220.00\u00A0EUR more than 130")
    }

    @Test
    fun `an answer over other totals can't be changed, and the rest are numbered without it`() = runTest {
        // given: the first over other totals, the second over these
        val other = InsightsSample.Payload.copy(currency = "BGN")
        val rent = answered(listOf("p1"), titled("p1", "Rent", "x1"), figure("x1", "{c.1.avg}"))
        val food = answered(listOf("p1"), titled("p1", "Food", "x1"), figure("x1", "{c.2.avg}"))
        val chat = emptyList<SavedTurn>().andAsked("Is 350 a lot?", rent, other).andAsked("And 300?", food)
        val change = written("a1", figure("x1", "{c.3.avg}"))

        // when: the second is the request's first
        val after = chat.andAsked("And shopping?", own("a2") + change)

        // then
        after.last().scenes.map { it.answers } shouldContainExactly listOf(3L, 2L)
        after.scene.titles() shouldBe listOf("Food")
        after.scene.value() shouldBe "270.44\u00A0EUR"
        surfacesOf(chat, InsightsSample.Payload.totalsId()) shouldContainExactly mapOf("a1" to chat[1])
    }

    @Test
    fun `a change shows once the reply is over, whole`() = runTest {
        // given
        val chat = first()
        val reply = own("a2") + "\n" + written("a1", figure("x1", "{set.cap}"), titled("p1", "Changed", "x1", "v1"))
        val reading = readingOf(asked("And?", chat), chat)

        // then
        reading.read(reply, over = false).run {
            turn.shouldNotBeNull().scenes.size shouldBe 1
            whole shouldBe true
        }
        reading.read(reply, over = true).turn.shouldNotBeNull().scenes.size shouldBe 2
        // a part of it that never came is one that's missing
        val missing = own("a2") + written("a1", titled("p1", "Changed", "x1", "x7"))
        reading.read(missing, over = true).run {
            turn.shouldNotBeNull().scenes.size shouldBe 1
            whole shouldBe false
        }
    }
}
