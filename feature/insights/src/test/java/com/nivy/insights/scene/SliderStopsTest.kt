package com.nivy.insights.scene

import com.nivy.data.insights.SavedStops
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.scene.ScenePart.Figures
import com.nivy.insights.scene.ScenePart.Slider
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * Where a slider may stop: from 0 to the most the model gives, in steps that leave it 60 or fewer, and only as
 * far as all that's on the page can be worked out with it. Shopping was 270.44 a month, November's 425.
 */
class SliderStopsTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private val panel = part("p1", "Panel", """"title":"With a cap",${children("x1", "v1")}""")

    private fun slider(most: String, name: String = "cap", id: String = "v1") =
        part(id, "Slider", """"label":"Shopping a month","most":"$most","value":{"path":"/set/$name"}""")

    // Figures that show [value], which follows the slider.
    private fun figures(value: String, id: String = "x1") =
        part(id, "Figures", """"items":[{"label":"What it comes to","value":"$value"}]""")

    // What's shown of a panel with [value] and a slider that starts at [start] and goes to [most].
    private suspend fun shown(value: String, most: String, start: String, sentence: String = RentSaid): Scene {
        val parts = arrayOf(panel, figures(value), slider(most))
        return shown(answered(listOf("p1"), *parts, set = """"cap":$start""", sentence = sentence)).shouldNotBeNull()
    }

    private suspend fun shown(reply: String): Scene? = shown(reply, "And with 60, 61, 190, 210, 300 or 1,200?")

    private suspend fun stops(value: String, most: String, start: String, sentence: String = RentSaid): SavedStops? =
        shown(value, most, start, sentence).ofParts.single().parts.filterIsInstance<Slider>().singleOrNull()?.stops

    @Test
    fun `the steps are as wide as they have to be for 60 stops, and the last is under the most`() = runTest {
        suspend fun upTo(most: String, start: String = "10") = stops("{set.cap}", most, start)

        upTo("{calc:60}") shouldBe SavedStops(0.0, 60.0, 1.0)
        upTo("{calc:61}") shouldBe SavedStops(0.0, 60.0, 5.0)
        upTo("{calc:300}") shouldBe SavedStops(0.0, 300.0, 5.0)
        // November's shopping, 425, its income, 2,400, and all that was spent, 9,920.67
        upTo("{c.3.2026-11}") shouldBe SavedStops(0.0, 420.0, 10.0)
        upTo("{calc:1200}") shouldBe SavedStops(0.0, 1_200.0, 25.0)
        upTo("{income.2026-11}") shouldBe SavedStops(0.0, 2_400.0, 50.0)
        upTo("{spending.total}") shouldBe SavedStops(0.0, 9_750.0, 250.0)
        // 300 and 1,200 times that: 2,976,201 and 11,904,804
        upTo("{calc:spending.total*300}") shouldBe SavedStops(0.0, 2_950_000.0, 50_000.0)
        upTo("{calc:spending.total*1200}") shouldBe SavedStops(0.0, 11_500_000.0, 500_000.0)
    }

    @Test
    fun `it goes as far as it starts, when the most is less`() = runTest {
        stops("{set.cap}", most = "{calc:300}", start = "500") shouldBe SavedStops(0.0, 500.0, 10.0)
        stops("{set.cap}", most = "{calc:300}", start = "505") shouldBe SavedStops(0.0, 510.0, 10.0)
    }

    @Test
    fun `it starts where the model says, between two stops too`() = runTest {
        // given
        val scene = shown("{set.cap}", most = "{c.3.2026-11}", start = "255")

        // then
        scene.first<Slider>().value.value shouldBe 255.0
        scene.first<Slider>().stops shouldBe SavedStops(0.0, 420.0, 10.0)
        scene.first<Figures>().items.single().value.written shouldBe "255.00\u00A0EUR"
    }

    @Test
    fun `it stops short of where a formula would divide by nothing`() = runTest {
        // 300 over it is no number at 0
        stops("{calcCount:300/set.cap}", most = "{c.3.2026-11}", start = "200") shouldBe SavedStops(10.0, 420.0, 10.0)
        // nor over 300 less it at 300: the side it starts on is the one it stays on
        stops("{calcCount:300/(300-set.cap)}", most = "{c.3.2026-11}", start = "200") shouldBe
            SavedStops(0.0, 290.0, 10.0)
        stops("{calcCount:300/(300-set.cap)}", most = "{c.3.2026-11}", start = "400") shouldBe
            SavedStops(310.0, 420.0, 10.0)
    }

    @Test
    fun `it stops short of where a sentence would come out below zero`() = runTest {
        // 270.44 less it
        stops(
            "{set.cap}",
            most = "{c.3.2026-11}",
            start = "200",
            sentence = "You'd save {calc:c.3.avg-set.cap} more a month",
        ) shouldBe SavedStops(0.0, 270.0, 10.0)
    }

    @Test
    fun `it stops short of where a part of its panel wouldn't be whole`() = runTest {
        // given: what's left of November's shopping, a part that can't be below zero
        val hundred = part(
            "x1",
            "Hundred",
            """"whole":"{c.3.2026-11}","parts":[{"label":"The cap","value":"{set.cap}"},""" +
                """{"label":"Left","value":"{calc:c.3.avg-set.cap}"}]""",
        )
        val reply = answered(listOf("p1"), panel, hundred, slider("{c.3.2026-11}"), set = """"cap":200""")

        // then
        shown(reply).shouldNotBeNull().first<Slider>().stops shouldBe SavedStops(0.0, 270.0, 10.0)
    }

    @Test
    fun `it stops short of where a finding, a note or another panel would come or go`() = runTest {
        suspend fun withWords(words: String, vararg more: String, held: List<String> = listOf("p1")) = shown(
            answered(
                held,
                part("p1", "Panel", """"title":"With a cap",$words${children("x1", "v1")}"""),
                figures("{set.cap}"),
                slider("{c.3.2026-11}"),
                *more,
                set = """"cap":200""",
            ),
        ).shouldNotBeNull().first<Slider>().stops

        withWords(""""finding":"300 lasts {calcCount:300/set.cap} months",""").least shouldBe 10.0
        withWords(""""note":"300 lasts {calcCount:300/set.cap} months",""").least shouldBe 10.0
        withWords("", figures("{calcCount:300/set.cap}", id = "x2"), held = listOf("p1", "x2")).least shouldBe 10.0
        // one that isn't there where it starts isn't waited for
        withWords(""""finding":"Rent was 750",""").least shouldBe 0.0
    }

    @Test
    fun `it stops short of where its panel's words, or a count, would go below zero`() = runTest {
        // given: 270.44 less it, and how many times that goes in 1,200
        val less = "{calc:c.3.avg-set.cap}"
        val times = "{calcCount:1200/(c.3.avg-set.cap)}"
        suspend fun most(words: String = "", value: String = "{set.cap}", note: String = "", start: Int = 200) = shown(
            answered(
                listOf("p1"),
                part("p1", "Panel", """"title":"With a cap",$words${children("x1", "v1")}"""),
                part("x1", "Figures", """"items":[{"label":"What it comes to","value":"$value"$note}]"""),
                slider("{c.3.2026-11}"),
                set = """"cap":$start""",
            ),
        ).shouldNotBeNull().first<Slider>().stops

        // then
        val under = SavedStops(0.0, 270.0, 10.0)
        most(""""finding":"You'd save $less more a month",""") shouldBe under
        most(""""note":"You'd save $less more a month",""") shouldBe under
        most(""""legend":"$less less",""") shouldBe under
        most(note = ""","note":"$less less"""") shouldBe under
        most(value = times) shouldBe under
        // below zero where it starts, it stays there
        most(""""finding":"You'd save $less more a month",""", start = 300) shouldBe SavedStops(280.0, 420.0, 10.0)
        // but an amount may go below zero, and words that aren't there say nothing
        most(value = less) shouldBe SavedStops(0.0, 420.0, 10.0)
        most(""""finding":"You'd save $less more in 99 months",""") shouldBe SavedStops(0.0, 420.0, 10.0)
    }

    @Test
    fun `two sliders that a count is worked out by never take their panel away`() = runTest {
        // given: 1,200 over what one has more than the other, in steps of 10 and of 5
        val reply = answered(
            listOf("p1"),
            part("p1", "Panel", """"title":"Two of them",${children("x1", "v1", "v2")}"""),
            figures("{calcCount:1200/(set.cap-set.trip)}"),
            slider("{c.3.2026-11}"),
            slider("{calc:300}", name = "trip", id = "v2"),
            set = """"cap":200,"trip":55""",
        )

        // when
        val turns = emptyList<SavedTurn>().andAsked("What about 300 and 1,200?", reply)

        // then
        val (cap, trip) = turns.scene.ofParts.single().parts.filterIsInstance<Slider>().map { it.stops }
        cap shouldBe SavedStops(60.0, 420.0, 10.0)
        trip shouldBe SavedStops(0.0, 55.0, 5.0)
    }

    @Test
    fun `with one stop left there's no slider, and its panel stays as it starts`() = runTest {
        // given: an amount over nothing a stop up, in the panel, and a stop down, in the sentence
        val scene = shown(
            "{calcCount:300/(210-set.cap)}",
            most = "{c.3.2026-11}",
            start = "200",
            sentence = "It lasts {calcCount:300/(set.cap-190)} months",
        )

        // then
        scene.sentences.single() shouldBe "It lasts 30 months"
        scene.ofParts.single().title shouldBe "With a cap"
        scene.ofParts.single().parts.single() shouldBe scene.first<Figures>()
        scene.first<Figures>().items.single().value.written shouldBe "30"
        scene.set.shouldBeEmpty()
    }

    @Test
    fun `a slider with no amount, no name or no end is left out, and its panel stays`() = runTest {
        val rent = figures("{c.1.avg}")
        suspend fun kept(slider: String, set: String = """"cap":200""") =
            shown(answered(listOf("p1"), panel, rent, slider, set = set)).shouldNotBeNull().ofParts.single().parts.size

        kept(slider("{c.3.2026-11}")) shouldBe 2
        kept(slider("{c.3.2026-11}"), set = "") shouldBe 1
        kept(slider("{c.3.2026-11}"), set = """"other":200""") shouldBe 1
        kept(slider("{c.3.2026-11}"), set = """"cap":-20""") shouldBe 1
        kept(slider("{c.9.avg}")) shouldBe 1
        kept(slider("{purchases.2026-11}")) shouldBe 1
        kept(slider("425")) shouldBe 1
        kept(slider("{calc:c.1.avg-c.1.avg}"), set = """"cap":0""") shouldBe 1
        kept(part("v1", "Slider", """"most":"{c.3.2026-11}","value":{"path":"/set/cap"}""")) shouldBe 1
        kept(part("v1", "Slider", """"label":"A month","most":"{c.3.2026-11}","value":200""")) shouldBe 1
        // but what follows an amount that was never given can't be drawn
        shown(answered(listOf("p1"), panel, figures("{set.cap}"), slider("{c.3.2026-11}"))).shouldNotBeNull()
            .panels.shouldBeEmpty()
    }

    @Test
    fun `two sliders stop where neither takes the other off the page`() = runTest {
        // given: 425 less both, in one sentence, one at 100 and one at 50
        val sentence = "What's left is {calc:c.3.2026-11-set.cap-set.trip}"
        val reply = answered(
            listOf("p1"),
            part("p1", "Panel", """"title":"Two of them",${children("x1", "v1", "v2")}"""),
            figures("{set.cap}"),
            slider("{calc:300}"),
            slider("{calc:300}", name = "trip", id = "v2"),
            set = """"cap":100,"trip":50""",
            sentence = sentence,
        )

        // when
        val turns = emptyList<SavedTurn>().andAsked("What about 300?", reply)

        // then: the first goes as far as it's sure to with the second where it starts, and the second with the
        // first anywhere it goes
        val sliders = turns.scene.ofParts.single().parts.filterIsInstance<Slider>()
        sliders.map { it.stops.most } shouldContainExactly listOf(300.0, 125.0)
        sliders.forEach { it.stops.least shouldBe 0.0 }
        sliders[0].stops.all.forEach { cap ->
            sliders[1].stops.all.forEach { trip ->
                val left = turns.moved("cap", cap).moved("trip", trip).scene
                left.sentences.size shouldBe 1
                left.panels.size shouldBe 1
            }
        }
    }

    @Test
    fun `at every stop, all of the answer is there`() = runTest {
        // given: the sample's cap, and the trip that follows it
        val chat = sampleChat(4)
        val slider = chat.scene.first<Slider>()

        // then
        slider.stops.all.size shouldBe 43
        slider.stops.all.forEach { stop ->
            val moved = chat.moved("shopping", stop, scene = 1).scene
            moved.sentences.size shouldBe chat.scene.sentences.size
            moved.first<Course>().tried.shouldNotBeNull()
            moved.first<Slider>().value.value shouldBe stop
        }
    }
}
