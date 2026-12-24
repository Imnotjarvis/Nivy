package com.nivy.insights.scene

import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedStops
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.answer.count
import com.nivy.insights.answer.eur
import com.nivy.insights.answer.share
import com.nivy.insights.scene.ScenePart.Bridge
import com.nivy.insights.scene.ScenePart.Choice
import com.nivy.insights.scene.ScenePart.Compare
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.scene.ScenePart.Figures
import com.nivy.insights.scene.ScenePart.Flow
import com.nivy.insights.scene.ScenePart.Hundred
import com.nivy.insights.scene.ScenePart.Slider
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * The sample chat of four turns, a question after the other, as the page shows each: its figures worked out by
 * hand from [com.nivy.insights.InsightsSample]'s, whose averages are over August to November, to the cent, as they're
 * sent. Shopping's are 230, 145.75, 281 and 425: 1,081.75 in all, 270.44 a month. What was saved is 2,542.89 in all,
 * 635.72 a month.
 */
class SampleChatTest {
    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `where a month's money went is drawn from its income to what it split into, two deep`() = runTest {
        // when
        val scene = sampleChat(1).scene

        // then: 750 and 425 of 2,400, and the 357.34 that stayed
        scene.sentences shouldContainExactly listOf(
            "Rent and shopping took 49.0% of November's income",
            "357.34\u00A0EUR of it stayed, 14.9%",
        )
        val panel = scene.ofParts.single()
        panel.title shouldBe "Where November's income went"
        panel.finding shouldBe "Shopping took 17.7% of it"
        panel.legend.shouldBeNull()
        panel.note.shouldBeNull()
        val whole = (panel.parts.single() as Flow).whole
        whole.copy(parts = emptyList()) shouldBe Flow.Stream("Income", eur(2_400.0, "2,400.00"), income = true)
        whole.parts.map { it.line() } shouldContainExactly
            listOf("Spent 2,042.66\u00A0EUR Plain", "Saved 357.34\u00A0EUR Kept")
        // the rest is 2,042.66 less 750, 425 and 332.50
        whole.parts[0].parts.map { it.line() } shouldContainExactly listOf(
            "Rent 750.00\u00A0EUR Plain",
            "Shopping 425.00\u00A0EUR Picked",
            "Groceries 332.50\u00A0EUR Plain",
            "The rest 535.16\u00A0EUR Plain",
        )
        (whole.parts + whole.parts[0].parts).none { it.income } shouldBe true
        panel.link.shouldNotBeNull().label shouldBe "November's shopping"
        scene.set.shouldBeEmpty()
    }

    @Test
    fun `why a month cost more is drawn as what took one month to the next, over two figures`() = runTest {
        // when
        val scene = sampleChat(2).scene

        // then: 2,042.66 less 1,729.56, of which shopping rose from 281 to 425
        scene.sentences shouldContainExactly listOf(
            "November cost 313.10\u00A0EUR more than October, all of it spending by choice",
            "Shopping alone was 46.0% of the rise",
        )
        val panel = scene.ofParts.single()
        panel.title shouldBe "What lifted November"
        val bridge = scene.first<Bridge>()
        bridge.from shouldBe Bridge.Amount("October", eur(1_729.56, "1,729.56"))
        bridge.to shouldBe Bridge.Amount("November", eur(2_042.66, "2,042.66"))
        bridge.changes.map { it.label to it.picked } shouldContainExactly
            listOf("Shopping" to true, "The rest" to false, "Groceries" to false)
        bridge.changes.map { it.value.written } shouldContainExactly
            listOf("144.00\u00A0EUR", "170.80\u00A0EUR", "-1.70\u00A0EUR")
        scene.first<Figures>().items shouldContainExactly listOf(
            Figures.Item("Purchases", count(62.0, "62"), "59 in October"),
            Figures.Item("Typical one", eur(16.5, "16.50"), "14.20\u00A0EUR in October"),
        )
    }

    @Test
    fun `what a cap would do is drawn over a year, with a slider of it as far as it's sure to go`() = runTest {
        // when
        val scene = sampleChat(3).scene

        // then: 270.44 less 200 on top of 635.72
        scene.sentences shouldContainExactly listOf(
            "You'd save 70.44\u00A0EUR more a month, 706.16\u00A0EUR in all",
            "Shopping came to 270.44\u00A0EUR a month on average",
        )
        val course = scene.first<Course>()
        course.adds shouldBe "Saved"
        course.first shouldBe NextMonth
        course.months shouldBe 12
        course.once.shouldBeNull()
        course.now.shouldNotBeNull().label shouldBe "As now"
        course.now.shouldNotBeNull().eachMonth shouldBe (635.72 plusOrMinus Little)
        course.tried.shouldNotBeNull().label shouldBe "Shopping at 200.00\u00A0EUR"
        course.tried.shouldNotBeNull().eachMonth shouldBe (706.16 plusOrMinus Little)
        // 43 stops of 10, up to the last under November's 425
        scene.first<Slider>() shouldBe Slider(
            path = "set/shopping",
            label = "Shopping a month",
            value = eur(200.0, "200.00"),
            stops = SavedStops(least = 0.0, most = 420.0, step = 10.0),
        )
        scene.set shouldContainExactly listOf(SavedSet("shopping", "Shopping a month", 200.0))
    }

    @Test
    fun `a slider takes what follows it with it, and nothing else`() = runTest {
        // given
        val chat = sampleChat(3)

        // when
        val scene = chat.moved("shopping", 120.0).scene

        // then: 270.44 less 120 on top of 635.72, while its words say 200, as they were asked
        val course = scene.first<Course>()
        course.tried.shouldNotBeNull().label shouldBe "Shopping at 120.00\u00A0EUR"
        course.tried.shouldNotBeNull().eachMonth shouldBe (786.16 plusOrMinus Little)
        course.now shouldBe chat.scene.first<Course>().now
        scene.sentences shouldBe chat.scene.sentences
        scene.set shouldContainExactly listOf(SavedSet("shopping", "Shopping a month", 120.0))
    }

    @Test
    fun `a follow-up shows the panel it changed under its words, its slider where the person left it`() = runTest {
        // given: the cap taken down to 120
        val chat = sampleChat(3).moved("shopping", 120.0)

        // when
        val after = chat.andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))

        // then: 150.44 over 12 months less 1,200, and 270.44 less 100
        after.last().set shouldContainExactly listOf(SavedSet("shopping", "Shopping a month", 120.0))
        val scene = after.scene
        scene.sentences shouldContainExactly listOf(
            "The cap pays for the trip in a year and leaves 605.28\u00A0EUR",
            "Shopping can go up to 170.44\u00A0EUR a month and still cover it",
        )
        val panel = scene.ofParts.single()
        panel.title shouldBe "The cap and the trip"
        panel.scene shouldBe 1
        val course = scene.first<Course>()
        course.once shouldBe Course.Once("Trip", month = 3, amount = -1_200.0)
        course.tried.shouldNotBeNull().eachMonth shouldBe (786.16 plusOrMinus Little)
        scene.first<Slider>().value shouldBe eur(120.0, "120.00")
        // and the answer it was in stays as it was
        sceneOf(after[2], after) shouldBe chat.scene
    }

    @Test
    fun `the same follow-up with the cap where it started`() = runTest {
        // when
        val scene = sampleChat(4).scene

        // then: 70.44 over 12 months
        scene.sentences shouldContainExactly listOf(
            "The cap doesn't cover the trip, it saves 845.28\u00A0EUR in a year",
            "A cap of 170.44\u00A0EUR a month would pay for it in a year",
        )
        scene.first<Slider>().value.value shouldBe 200.0
    }

    @Test
    fun `two views of the same figures are both whole, whichever shows`() = runTest {
        // given
        val turns = emptyList<SavedTurn>()
            .andAsked("What did November go on?", replyAt("chat/two-views"))

        // when
        val choice = turns.scene.first<Choice>()

        // then
        turns.scene.sentences shouldContainExactly listOf("Rent took 36.7% of what November cost")
        choice.path shouldBe "view/what"
        choice.shown shouldBe 0
        choice.options.map { it.label } shouldContainExactly listOf("Shares", "Since October")
        val hundred = choice.options[0].part as Hundred
        hundred.whole shouldBe eur(2_042.66, "2,042.66")
        hundred.parts.map { it.label to it.value.written } shouldContainExactly listOf(
            "Rent" to "750.00\u00A0EUR",
            "Shopping" to "425.00\u00A0EUR",
            "Groceries" to "332.50\u00A0EUR",
            "The rest" to "535.16\u00A0EUR",
        )
        // October's rest is 1,729.56 less 750, 334.20 and 281
        val compare = choice.options[1].part as Compare
        compare.before to compare.after shouldBe ("October" to "November")
        compare.rows[1] shouldBe Compare.Row("Shopping", was = 281.0, now = 425.0, picked = true)
        compare.rows[3].was shouldBe (364.36 plusOrMinus Little)
        compare.rows[3].now shouldBe (535.16 plusOrMinus Little)

        // and the other one shows once it's chosen
        val turned = turns.dropLast(1) + turns.last().with(0, "view/what", 1.0)
        turned.scene.first<Choice>().shown shouldBe 1
    }

    @Test
    fun `a share is written as the app writes one`() = runTest {
        // given
        val figure = part("x1", "Figures", """"items":[{"label":"Saved","value":"{savedShare.2026-11}"}]""")

        // then: 357.34 of 2,400
        val item = shown(answered(listOf("x1"), figure)).shouldNotBeNull().first<Figures>().items.single()
        item.value shouldBe share((2_400 - 2_042.66) / 2_400, "14.9%")
        item.note.shouldBeNull()
    }

    // A stream in a line: what it is, how much, and how it stands out.
    private fun Flow.Stream.line() = "$label ${value.written} $tone"
}

private const val Little = 0.001
