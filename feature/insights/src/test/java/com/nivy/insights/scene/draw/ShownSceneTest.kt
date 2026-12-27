package com.nivy.insights.scene.draw

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.InsightsSample
import com.nivy.insights.scene.ScenePart
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.answered
import com.nivy.insights.scene.children
import com.nivy.insights.scene.first
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.ofParts
import com.nivy.insights.scene.part
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.insights.scene.scene
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** A scene as the page shows it, with the app's amounts shown and hidden. */
class ShownSceneTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `with amounts shown it's as it is`() {
        val chat = sampleChats().last()
        val given = givenBy(chat.last(), chat)

        chat.scene.asShown(given) shouldBe chat.scene
        given.shown("And with a 1,200 trip in March?") shouldBe "And with a 1,200 trip in March?"
    }

    @Test
    fun `an amount typed in a question is hidden in it, and in every answer after it, with a currency or without`() =
        runTest {
            // given: what the model repeats of the question, in its sentence, a title and a line's name
            val panel = part("p1", "Panel", """"title":"The 3,000 car",${children("k1")}""")
            val course = part(
                "k1",
                "Course",
                """"adds":"Left of 3,000","months":12,"tried":{"label":"At 3k","eachMonth":"{calc:250}"}""",
            )
            val later = answered(emptyList(), sentence = "3,000 is a lot with {saved.avg} saved a month")
            val chat = emptyList<SavedTurn>()
                .andAsked("Can I buy a 3,000 car in 12 months at 250?", answered(listOf("p1"), panel, course))
                .andAsked("And later?", later)
            AmountPrivacy.hidden = true

            // when
            val first = chat.take(1)
            val shown = first.scene.asShown(givenBy(first.last(), first))

            // then
            givenBy(first.last(), first).shown(checkNotNull(first.last().question)) shouldBe
                "Can I buy a **** car in 12 months at ****?"
            shown.ofParts.single().title shouldBe "The **** car"
            shown.first<ScenePart.Course>().run {
                adds shouldBe "Left of ****"
                tried?.label shouldBe "At ****"
                // the line itself stays, as the chart keeps its shape
                tried?.eachMonth shouldBe 250.0
            }
            chat.scene.asShown(givenBy(chat.last(), chat)).sentences shouldContainExactly
                listOf("**** is a lot with ****\u00A0EUR saved a month")
        }

    @Test
    fun `while only some amounts are hidden, so are percents, signs and how long the balance lasts`() = runTest {
        // given: a total below zero, as the reader leaves out a formula that is
        val payload = InsightsSample.Payload.run { copy(split = split?.copy(spent = 1_240.0, left = -80.0)) }
        val question = "Is 25% or 30 percentage points in 3 months right?"
        val sentence = "{split.left} is {calcPct:c.3.2026-11/income.2026-11}, or 25% " +
            "for {balance.monthsCovered} months and {purchases.2026-11} purchases"
        val reply = answered(emptyList(), sentence = sentence)
        val chat = emptyList<SavedTurn>().andAsked(question, reply, payload)
        val given = givenBy(chat.last(), chat)
        AmountPrivacy.hidden = true

        // then
        given.shown(question) shouldBe question
        chat.scene.asShown(given).sentences shouldContainExactly
            listOf("-****\u00A0EUR is 17.7%, or 25% for 4.7 months and 62 purchases")

        AmountGroup.entries.forEach { group ->
            // when
            AmountPrivacy.groups = setOf(group)

            // then
            withClue("hiding $group") {
                given.shown(question) shouldBe "Is **** or **** points in 3 months right?"
                chat.scene.asShown(given).sentences shouldContainExactly
                    listOf("****\u00A0EUR is ****, or **** for **** months and 62 purchases")
            }
        }
    }

    @Test
    fun `while only some amounts are hidden, so is how long the balance lasts as a figure, and a count stays`() =
        runTest {
            // given
            val lasts = """{"label":"Months","value":"{calcCount:balance.now/balance.monthlySpending}"}"""
            val purchases = """{"label":"Purchases","value":"{purchases.2026-11}"}"""
            val figures = part("x1", "Figures", """"items":[$lasts,$purchases]""")
            val panel = part("p1", "Panel", """"title":"The balance",${children("x1")}""")
            val chat = emptyList<SavedTurn>()
                .andAsked("How long would my money last?", answered(listOf("p1"), panel, figures))
            fun written() = chat.scene.asShown(givenBy(chat.last(), chat)).first<ScenePart.Figures>().items
                .map { it.value.written }
            AmountPrivacy.hidden = true

            // then
            written() shouldContainExactly listOf("4.7", "62")

            // when
            AmountPrivacy.groups = setOf(AmountGroup.BALANCES)

            // then
            written() shouldContainExactly listOf("****", "62")
        }

    @Test
    fun `an amount in a link's words is hidden too, one typed or one the phone wrote`() = runTest {
        // given
        val figure = part("x1", "Figures", """"items":[{"label":"Shopping","value":"{c.3.avg}"}]""")
        val opens = """"opens":{"event":{"name":"open","context":{"screen":"spending"}}}"""
        val link = part("l1", "Link", """"label":"The 3,000 and {c.3.avg}",$opens""")
        val panel = part("p1", "Panel", """"title":"Shopping",${children("x1", "l1")}""")
        val chat = emptyList<SavedTurn>()
            .andAsked("Can I spend 3,000?", answered(listOf("p1"), panel, figure, link))
        AmountPrivacy.hidden = true

        // when
        val shown = chat.scene.asShown(givenBy(chat.last(), chat)).ofParts.single().link

        // then
        chat.scene.ofParts.single().link?.label shouldBe "The 3,000 and 270.44\u00A0EUR"
        shown?.label shouldBe "The **** and ****\u00A0EUR"
    }

    @Test
    fun `a number that ends a question isn't read on into the next one`() = runTest {
        // given
        val chat = emptyList<SavedTurn>()
            .andAsked("What if I put aside 250", answered(emptyList()))
            .andAsked("500 more?", answered(emptyList(), sentence = "250 and 500 are less than {c.1.avg}"))
        AmountPrivacy.hidden = true

        // then
        chat.scene.asShown(givenBy(chat.last(), chat)).sentences shouldContainExactly
            listOf("**** and **** are less than ****\u00A0EUR")
    }

    @Test
    fun `a chat hides its amounts with a decimal comma as with a point, however they were typed`() = runTest {
        // given: a cap of 150, then a trip whose price the model spells as English does
        fun left(format: NumberDisplayFormat, typed: String, months: String, share: String) = runBlocking {
            AppNumberFormat.chosen = format
            val question = "And with a $typed trip in March, or 80,50 EUR less?"
            val chat = sampleChat(3).moved("shopping", 150.0).andAsked(question, replyAt("replies/november-4"))
            AmountPrivacy.hidden = true

            // then
            val given = givenBy(chat.last(), chat)
            withClue("in $format, asked of $typed") {
                given.shown(question) shouldBe "And with a **** trip in March, or **** EUR less?"
                chat.scene.asShown(given).sentences shouldContainExactly listOf(
                    "A **** trip in March would take $months months of what you'd save with shopping at ****\u00A0EUR",
                    "Keeping shopping at ****\u00A0EUR, below its ****\u00A0EUR average, " +
                        "would make up the trip's **** in 10 months",
                    "The trip's **** comes to $share of today's balance of ****\u00A0EUR",
                )
            }
        }
        listOf("1,200", "1.200", "1200", "1.2k").forEach { typed ->
            left(NumberDisplayFormat.POINT, typed, months = "1.6", share = "14.2%")
            left(NumberDisplayFormat.COMMA, typed, months = "1,6", share = "14,2%")
        }
    }

    @Test
    fun `where a slider was as the question was asked is hidden too, however small`() = runTest {
        // given: shopping moved to 80, then a question about it
        val moved = sampleChats()[2].moved("shopping", 80.0)
        val repeated = answered(emptyList(), sentence = "Shopping at 80 is under the {c.3.avg} of now")
        val chat = moved.andAsked("And then?", repeated)
        chat.scene.sentences shouldContainExactly listOf("Shopping at 80 is under the 270.44\u00A0EUR of now")
        AmountPrivacy.hidden = true

        // when
        val shown = chat.scene.asShown(givenBy(chat.last(), chat))

        // then
        shown.sentences shouldContainExactly listOf("Shopping at **** is under the ****\u00A0EUR of now")
    }

    @Test
    fun `a slider's amount is hidden as it's written, and stays where it is`() {
        // given
        val chat = sampleChats()[2]
        AmountPrivacy.hidden = true

        // when
        val slider = chat.scene.asShown(givenBy(chat.last(), chat)).first<ScenePart.Slider>()

        // then
        slider.value.written shouldBe "****\u00A0EUR"
        slider.value.value shouldBe 200.0
    }
}
