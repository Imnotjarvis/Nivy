package com.nivy.insights.scene

import com.nivy.data.insights.SavedSet
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What of an answer is on the page: its sentences by their rules, and its panels as far as they're whole. */
class SceneReaderTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    // Figures by [id] that show a category's average, [of] one of the three there are, or one there isn't.
    private fun average(id: String, of: Int = 1) =
        part(id, "Figures", """"items":[{"label":"A month","value":"{c.$of.avg}"}]""")

    private fun panel(id: String, vararg held: String, words: String = """"title":"A panel $id"""") =
        part(id, "Panel", listOf(words, children(*held)).filter { it.isNotEmpty() }.joinToString(","))

    private suspend fun panelsOf(held: List<String>, vararg parts: String) =
        shown(answered(held, *parts)).shouldNotBeNull().also { it.sentences shouldContainExactly listOf(RentShown) }
            .ofParts

    // The sentences shown of these, each a role and its text, to a [question].
    private suspend fun said(vararg texts: Pair<String, String>, question: String? = "Is 300 enough?"): List<String>? {
        val ids = texts.indices.map { "s$it" }
        val parts = texts.mapIndexed { index, (role, text) -> said(ids[index], text, role) }
        return shown(written("a1", root(*ids.toTypedArray()), *parts.toTypedArray()), question)?.sentences
    }

    @Test
    fun `the answer leads, then the rest in order, 5 at most`() = runTest {
        said(
            "reason" to "Rent was {c.1.avg}",
            "missing" to "What you earn isn't in these totals",
            "answer" to "Food was {c.2.avg}",
            "answer" to "Shopping was {c.3.avg}",
            "reason" to "It's {2026-12}",
            "reason" to "It was {2026-11}",
        ) shouldBe listOf(
            "Food was 321.55\u00A0EUR",
            "Rent was 750.00\u00A0EUR",
            "What you earn isn't in these totals",
            "Shopping was 270.44\u00A0EUR",
            "It's December",
        )
        // with no answer in it, what's missing leads
        said("reason" to "Rent was {c.1.avg}", "missing" to "What you earn isn't in these totals") shouldBe
            listOf("What you earn isn't in these totals", "Rent was 750.00\u00A0EUR")
    }

    @Test
    fun `a sentence with a number nobody gave, or that rests on nothing, isn't shown, and the rest are`() = runTest {
        said(
            "answer" to "300 is less than rent, {c.1.avg}",
            "reason" to "Rent was 750 a month",
            "reason" to "You spend a lot",
            "reason" to "Rent was {c.9.avg}",
            "reason" to "You saved {calc:spending.2026-10-spending.2026-11} more",
            "reason" to "Food was {c.2.avg}",
        ) shouldBe listOf("300 is less than rent, 750.00\u00A0EUR", "Food was 321.55\u00A0EUR")
        said("answer" to "Rent was 750 a month").shouldBeNull()
    }

    @Test
    fun `advice is for who asked something, in a sentence alone`() = runTest {
        val advice = "You should spend less than {c.3.avg}"
        said("answer" to advice) shouldBe listOf("You should spend less than 270.44\u00A0EUR")
        said("answer" to advice, "reason" to "Rent was {c.1.avg}", question = null) shouldBe
            listOf("Rent was 750.00\u00A0EUR")

        // in a panel it goes, whoever asked
        val words = """"title":"You should cut this","legend":"Consider it","finding":"$advice","note":"Try to""""
        val panel = panelsOf(listOf("p1"), panel("p1", "x1", words = words), average("x1")).single()
        panel.title shouldBe ""
        listOf(panel.legend, panel.finding, panel.note) shouldBe listOf(null, null, null)
    }

    @Test
    fun `a panel's words are each dropped alone when they don't pass, and its title is empty`() = runTest {
        val words = """"title":"Rent of 750","legend":"{c.1.total}",""" +
            """"finding":"It was {c.9.avg}","note":"In {2026-11}""""
        val panel = panelsOf(listOf("p1"), panel("p1", "x1", words = words), average("x1")).single()

        panel.title shouldBe ""
        panel.legend shouldBe "4,500.00\u00A0EUR"
        panel.finding.shouldBeNull()
        panel.note shouldBe "In November"
    }

    @Test
    fun `a panel holds one to three parts, in its order, each once`() = runTest {
        panelsOf(listOf("p1"), panel("p1", "x3", "x1", "x3"), average("x1"), average("x3", of = 3)).single()
            .parts.map { (it as ScenePart.Figures).items.single().value.written } shouldContainExactly
            listOf("270.44\u00A0EUR", "750.00\u00A0EUR")

        val four = arrayOf(average("x1"), average("x2"), average("x3"), average("x4"))
        panelsOf(listOf("p1"), panel("p1", "x1", "x2", "x3"), *four).single().parts.size shouldBe 3
        panelsOf(listOf("p1"), panel("p1", "x1", "x2", "x3", "x4"), *four).shouldBeEmpty()
        panelsOf(listOf("p1"), panel("p1")).shouldBeEmpty()
    }

    @Test
    fun `a panel with a part that isn't whole, or that never came, goes whole, and the others stay`() = runTest {
        panelsOf(
            listOf("p1", "p2", "p3", "p4"),
            panel("p1", "x1", "x9"),
            panel("p2", "x1", "x2"),
            panel("p3", "x1"),
            average("x1"),
            average("x2", of = 9),
        ).map { it.id } shouldContainExactly listOf("p3")
    }

    @Test
    fun `where a slider is reads as its amount only with one there, or as the person's own`() = runTest {
        // given: an amount in the sentence and in a panel, 812.34 and nobody's
        val figure = part("x1", "Figures", """"items":[{"label":"The rest","value":"{set.rest}"}]""")
        val slider = part("v1", "Slider", """"label":"The rest","most":"{c.1.avg}","value":{"path":"/set/rest"}""")
        suspend fun shown(set: String, held: Array<String>, vararg parts: String, went: List<SavedSet> = emptyList()) =
            readingOf(asked("Is 300 enough?").copy(set = went)).read(
                answered(
                    listOf("p1"),
                    panel("p1", *held),
                    *parts,
                    set = """"rest":$set""",
                    sentence = "The rest was {set.rest}",
                ),
                over = true,
            ).turn?.let { sceneOf(it, listOf(it)) }

        // then: with no slider there's nothing to say
        shown("812.34", arrayOf("x1"), figure).shouldBeNull()
        // nor where the slider was as it was asked, which the answer would tell as the new amount
        val went = listOf(SavedSet("rest", "The rest", 120.0))
        shown("812.34", arrayOf("x1"), figure, went = went).shouldBeNull()
        // but where it's set to that, or the answer doesn't set it
        listOf("120", """120,"other":5""").forEach { set ->
            shown(set, arrayOf("x1"), figure, went = went).shouldNotBeNull().run {
                sentences shouldBe listOf("The rest was 120.00\u00A0EUR")
                first<ScenePart.Figures>().items.single().value.written shouldBe "120.00\u00A0EUR"
            }
        }
        shown("812.34", arrayOf("x1", "v1"), figure, slider)?.sentences shouldBe listOf("The rest was 812.34\u00A0EUR")
        shown("300", arrayOf("x1"), figure)?.sentences shouldBe listOf("The rest was 300.00\u00A0EUR")
        // and a slider of another amount is none of its
        val other = slider.replace("/set/rest", "/set/other")
        shown("812.34", arrayOf("x1", "v1"), figure, other).shouldBeNull()
    }

    @Test
    fun `an amount of nobody's is kept as none, and one that a slider of an earlier answer sets counts`() = runTest {
        // given
        val nobodys = answered(emptyList(), set = """"rest":812.34,"typed":300""")
        val said = "With shopping at {set.shopping}, rent is {c.1.avg}"
        val again = nobodys.replace("a1", "a4").replace(""""rest":812.34,"typed":300""", """"shopping":135""")
            .replace(RentSaid, said) + "\n" + setTo("a3", """"shopping":135""")

        // when
        val turn = readingOf(asked("Is 300 enough?")).read(nobodys, over = true).turn.shouldNotBeNull()
        val chat = sampleChat(3)
        val after = chat.andAsked("What if I halve it?", again)

        // then
        turn.scenes.single().run { listOf(start, data) } shouldBe
            List(2) { mapOf("set/rest" to 812.34, "set/typed" to 300.0) }
        after.scene.sentences shouldBe listOf("With shopping at 135.00\u00A0EUR, rent is 750.00\u00A0EUR")
        after.scene.first<ScenePart.Slider>().value.value shouldBe 135.0
        // and until that slider is known to change, there's nothing to say
        readingOf(asked("What if I halve it?", chat), chat).read(again, over = false).turn.shouldBeNull()
    }

    @Test
    fun `an amount of nobody's is none once the change that has its slider can't be drawn`() = runTest {
        // given: shopping at 200, and a trip in a month past those the earlier chart draws
        val chat = sampleChat(3)
        val question = "What if I halve it, with a 1,200 trip in March 2028?"
        val said = "With shopping at {set.shopping} a month, rent is {c.1.avg}"
        val trip = """"once":{"label":"Trip","month":"2028-03","amount":"{calc:1200}"}"""
        val eachMonth = """"label":"With it","eachMonth":"{calc:saved.avg+c.3.avg-set.shopping}""""
        val course = part("k1", "Course", """"adds":"Saved","months":12,"tried":{$eachMonth},$trip""")
        fun reply(vararg sets: String, sentence: String = said, change: String = course) = listOf(
            made("a4"),
            *sets,
            written("a4", root("s1"), said("s1", sentence, role = "answer")),
            written("a3", change),
        ).joinToString("\n")
        val (own, its) = listOf("a4", "a3").map { setTo(it, """"shopping":100""") }

        suspend fun read(reply: String) = readingOf(asked(question, chat), chat).read(reply, over = true)

        // then: it's no answer, which is asked for again, set in its own, in the earlier one or in both
        listOf(reply(own), reply(its), reply(own, its)).forEach { reply ->
            read(reply).run {
                turn.shouldBeNull()
                wrote.shouldBeTrue()
            }
        }
        // set in an answer with no such slider too, where nothing of it changes
        read(reply(setTo("a1", """"shopping":100"""))).turn.shouldBeNull()
        // but what doesn't tell it stays, and it's told where that change is drawn, or where the slider stays
        read(reply(own, its, sentence = RentSaid)).turn.shouldNotBeNull().scenes.size shouldBe 1
        listOf(reply(own, its, change = course.replace("2028", "2027")) to "100.00", reply() to "200.00")
            .forEach { (reply, amount) ->
                chat.andAsked(question, reply).scene.sentences shouldBe
                    listOf("With shopping at $amount\u00A0EUR a month, rent is 750.00\u00A0EUR")
            }
    }

    // A slider of [name] by [id], which goes up to [most].
    private fun slider(most: String = "{c.3.2026-11}", name: String = "cap", id: String = "v1") =
        part(id, "Slider", """"label":"Shopping a month","most":"$most","value":{"path":"/set/$name"}""")

    // What's shown of an answer that rests on a cap of 155, which nobody typed, beside one that rests on nothing of it.
    private suspend fun capped(held: List<String>, vararg parts: String, set: String = """"cap":155"""): Scene {
        val said = said("s2", "With shopping at {set.cap} a month you'd save {calc:c.3.2026-11-set.cap}")
        val reply = listOf(made("a1"), setTo("a1", set)) +
            written("a1", root("s1", "s2", *held.toTypedArray()), said("s1", RentSaid, role = "answer"), said, *parts)
        return shown(reply.joinToString("\n"), "How could I save more?").shouldNotBeNull()
    }

    @Test
    fun `an amount the model chose for a slider goes from the words when that slider isn't on the page`() = runTest {
        val toldOf = listOf(RentShown, "With shopping at 155.00\u00A0EUR a month you'd save 270.00\u00A0EUR")
        capped(listOf("p1"), panel("p1", "x1", "v1"), average("x1"), slider()).sentences shouldBe toldOf

        // its panel is left out, for a one-off in a month past those it covers
        val trip = """"once":{"label":"Trip","month":"2030-01","amount":"{c.1.avg}"}"""
        val course = part("x1", "Course", """"adds":"Saved","tried":{"label":"It","eachMonth":"{set.cap}"},$trip""")
        capped(listOf("p1"), panel("p1", "x1", "v1"), course, slider()).run {
            sentences shouldBe listOf(RentShown)
            panels.shouldBeEmpty()
        }
        // the most it goes to can't be worked out, and its panel is drawn without it
        capped(listOf("p1"), panel("p1", "x1", "v1"), average("x1"), slider(most = "425")).run {
            sentences shouldBe listOf(RentShown)
            ofParts.single().parts.size shouldBe 1
        }
        // no panel holds it
        capped(listOf("p1"), panel("p1", "x1"), average("x1"), slider()).sentences shouldBe listOf(RentShown)
    }

    @Test
    fun `an amount without its slider takes what shows it off the page, and the slider beside that`() = runTest {
        // given: a cap no panel holds, a panel that shows it, with a slider of a trip, and another that shows the trip
        fun figure(id: String, of: String) = part(id, "Figures", """"items":[{"label":"It","value":"{set.$of}"}]""")
        val scene = capped(
            listOf("p1", "p2", "p3"),
            panel("p1", "x1", "v2"),
            panel("p2", "x2"),
            panel("p3", "x3"),
            figure("x1", "cap"),
            figure("x2", "trip"),
            average("x3"),
            slider(),
            slider(name = "trip", id = "v2"),
            set = """"cap":155,"trip":95""",
        )

        // then
        scene.sentences shouldBe listOf(RentShown)
        scene.panels.map { it.id } shouldContainExactly listOf("p3")
    }

    @Test
    fun `a bare number after a percent is told as one`() = runTest {
        // given: a slider at 50 between the two questions
        val saved = "Setting aside 30% takes {calc:split.salary*0.3} a month, {calcPct:0.3} of it"
        val before = sampleChat(3).moved("shopping", 50.0).map { it.copy(question = "What if I set aside 20%?") }

        // when
        val after = before.andAsked("And 30?", answered(emptyList(), sentence = saved).replace("a1", "a4"))

        // then
        after.last().set.single().amount shouldBe 50.0
        after.scene.sentences shouldBe listOf("Setting aside 30% takes 720.00\u00A0EUR a month, 30.0% of it")
    }

    @Test
    fun `at most 4 panels are shown, the first that are whole`() = runTest {
        val ids = (1..6).map { "p$it" }
        val panels = ids.map { panel(it, if (it == "p2") "x9" else "x1") }
        panelsOf(ids, *panels.toTypedArray(), average("x1")).map { it.id } shouldContainExactly
            listOf("p1", "p3", "p4", "p5")
    }

    @Test
    fun `a chart straight in the root gets a panel with no title, and what isn't one gets none`() = runTest {
        val panels = panelsOf(
            listOf("x1", "x9", "l1", "root", "odd"),
            average("x1"),
            part("l1", "Link", """"label":"Rent""""),
            part("odd", "Carousel", children("x1")),
        )
        panels.single().id shouldBe "x1"
        panels.single().title shouldBe ""
        panels.single().parts.size shouldBe 1
    }

    @Test
    fun `parts that hold themselves, or each other, end where they start`() = runTest {
        panelsOf(listOf("p1"), panel("p1", "p1")).shouldBeEmpty()
        panelsOf(listOf("p1", "p2"), panel("p1", "p2"), panel("p2", "p1")).shouldBeEmpty()
        panelsOf(listOf("p1", "p3"), panel("p1", "p2"), panel("p2", "p1"), panel("p3", "x1"), average("x1"))
            .map { it.id } shouldContainExactly listOf("p3")
        val choice = part("c1", "Choice", """"options":[{"label":"A","child":"c1"},{"label":"B","child":"c1"}]""")
        panelsOf(listOf("p1", "c1"), panel("p1", "c1"), choice).shouldBeEmpty()

        // a root that holds itself is still one, and is whole
        val reply = written("a1", root("root", "s1", "root"), said("s1", RentSaid, role = "answer"))
        val read = readingOf(asked("Is 300 enough?")).read(reply, over = true)
        read.whole.shouldBeTrue()
        read.turn?.scenes?.size shouldBe 1
    }

    @Test
    fun `the root is the part that's called so, whatever its id is`() = runTest {
        val answer = part("answer", "Answer", children("s1"))
        shown(written("a1", answer, said("s1", RentSaid, role = "answer")))?.sentences shouldBe listOf(RentShown)
        // and there's nothing to show without one
        shown(written("a1", part("root", "Panel", children("s1")), said("s1", RentSaid))).shouldBeNull()
        shown(written("a1", said("s1", RentSaid, role = "answer"))).shouldBeNull()
    }

    @Test
    fun `with nothing to show, a reply says whether there was a sentence in it`() = runTest {
        suspend fun read(reply: String) = readingOf(asked("Is 300 enough?")).read(reply, over = true)

        // one that doesn't pass
        val failed = read(written("a1", root("s1"), said("s1", "Rent was 750 a month", role = "answer")))
        failed.turn.shouldBeNull()
        failed.wrote.shouldBeTrue()
        // none at all, or one that never came
        listOf("", "Rent was the most.", made("a1"), written("a1", root("p1"), panel("p1", "x1"), average("x1")))
            .forEach { reply ->
                read(reply).turn.shouldBeNull()
                read(reply).wrote.shouldBeFalse()
            }
        read(written("a1", root("s1"))).run { listOf(wrote, whole) } shouldBe listOf(false, false)
    }

    @Test
    fun `it's whole once every part it names has come`() = runTest {
        suspend fun whole(reply: String) = readingOf(asked("Is 300 enough?")).read(reply, over = true).whole

        whole(answered(listOf("p1"), panel("p1", "x1"), average("x1"))).shouldBeTrue()
        whole(answered(listOf("p1"), panel("p1", "x1"))).shouldBeFalse()
        whole(answered(listOf("p1"))).shouldBeFalse()
        whole(answered(listOf("p1"), panel("p1", "x1"), average("x1")) + "\n{").shouldBeFalse()
        whole(made("a1")).shouldBeFalse()
    }
}
