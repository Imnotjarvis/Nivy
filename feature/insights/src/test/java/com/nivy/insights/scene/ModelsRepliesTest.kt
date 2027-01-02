package com.nivy.insights.scene

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedStops
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.answer.eur
import com.nivy.insights.scene.ScenePart.Bridge
import com.nivy.insights.scene.ScenePart.Compare
import com.nivy.insights.scene.ScenePart.Course
import com.nivy.insights.scene.ScenePart.Flow
import com.nivy.insights.scene.ScenePart.Slider
import com.nivy.wallet.ui.component.Tone
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.util.Locale

/**
 * Replies models wrote to the questions here, over [com.nivy.insights.InsightsSample]'s totals, as they came,
 * with a bracket or a quote wrong in some: what the page shows of each, its figures worked out by hand.
 */
class ModelsRepliesTest {
    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    // The chat after each of the [questions], answered with the reply of the same place among [replies].
    private suspend fun chat(questions: List<String>, vararg replies: String): List<SavedTurn> =
        questions.zip(replies.asList()).fold(emptyList()) { chat, (question, reply) ->
            chat.andAsked(question, replyAt("replies/$reply"))
        }

    private fun Scene.says(vararg sentences: String) =
        sentences.map { it.replace(" EUR", "\u00A0EUR") }.let { this.sentences shouldContainExactly it }

    // The one of Nivy's own panels this scene shows.
    private fun Scene.nivys() = panels.filterIsInstance<ScenePanel.Nivys>().single().panel

    @Test
    fun `where a month's money went`() = runTest {
        val scene = chat(SampleQuestions, "november-1").scene

        // 750 of 2,042.66, and 1,507.50 of 2,400
        scene.says(
            "Rent took the most in November, 36.7% of the 2,042.66 EUR you spent",
            "Shopping came second, and was 144.00 EUR more than in October",
            "One shopping purchase on Nov 28 was 289.00 EUR, your biggest by choice since July",
        )
        val panel = scene.ofParts.single()
        panel.finding shouldBe "Rent, shopping and groceries together took 62.8% of income, and 14.9% was saved"
        val whole = scene.first<Flow>().whole
        whole.parts.map { it.label } shouldContainExactly listOf("Rent", "Shopping", "Groceries", "The rest", "Saved")
        whole.parts.map { it.tone } shouldContainExactly
            listOf(Tone.Picked, Tone.Plain, Tone.Plain, Tone.Plain, Tone.Kept)
        whole.parts.sumOf { it.value.value } shouldBe (2_400.0 plusOrMinus Little)
    }

    @Test
    fun `why it was more than the month before`() = runTest {
        val scene = chat(SampleQuestions, "november-1", "november-2").scene

        // 1,232.66 over 62 purchases and 919.56 over 59
        scene.says(
            "Shopping rose the most, and made up 46.0% of the rise in spending from October to November",
            "Your purchases by choice were bigger, 19.88 EUR each on average in November " +
                "against 15.59 EUR in October",
            "Bills and subscriptions played no part, at 810.00 EUR in both October and November",
            "Which categories are behind the rest of the rise isn't in these totals, " +
                "beyond rent, groceries and shopping",
        )
        scene.ofParts.single().note shouldBe "You made 3 more purchases by choice in November"
        scene.first<Bridge>().changes.map { it.value.written } shouldContainExactly
            listOf("144.00\u00A0EUR", "169.10\u00A0EUR")
    }

    @Test
    fun `what a cap comes to, and the answer's words follow its slider`() = runTest {
        val chat = chat(SampleQuestions, "november-1", "november-2", "november-3")

        chat.scene.says(
            "With shopping at 200.00 EUR a month, you'd save about 706.16 EUR a month, " +
                "against 635.72 EUR on average now",
            "Shopping took 270.44 EUR a month on average from August to November",
            "Your lowest full month of shopping was September, at 145.75 EUR",
        )

        // and at 250, 20.44 on top of 635.72
        chat.moved("shopping", 250.0).scene.sentences.first() shouldBe
            "With shopping at 250.00\u00A0EUR a month, you'd save about 656.16\u00A0EUR a month, " +
            "against 635.72\u00A0EUR on average now"
    }

    @Test
    fun `a follow-up that writes only the part it changed changes the panel around it`() = runTest {
        // when: the cap taken to 150 in the answer before
        val before = chat(SampleQuestions, "november-1", "november-2", "november-3").moved("shopping", 150.0)
        val after = before.andAsked(SampleQuestions[3], replyAt("replies/november-4"))

        // then: 1,200 over 756.16, and over 120.44, by the slider in the panel above
        after.scene.says(
            "A 1,200 trip in March would take 1.6 months of what you'd save with shopping at 150.00 EUR",
            "Keeping shopping at 150.00 EUR, below its 270.44 EUR average, " +
                "would make up the trip's 1,200 in 10 months",
            "The trip's 1,200 comes to 14.2% of today's balance of 8,450.00 EUR",
        )
        val panel = after.scene.ofParts.single()
        panel.title shouldBe "Saved over a year"
        panel.note shouldBe "With income and all other spending at their averages from August to November"
        // a cost written with a minus is a cost all the same
        after.scene.first<Course>().once shouldBe Course.Once("Trip", month = 3, amount = -1_200.0)

        // and the slider goes no further than 270.44, where the second sentence would divide by nothing left
        after.scene.first<Slider>().stops shouldBe SavedStops(least = 0.0, most = 270.0, step = 10.0)
        after.moved("shopping", 200.0, scene = 1).scene.sentences[1] shouldBe
            "Keeping shopping at 200.00\u00A0EUR, below its 270.44\u00A0EUR average, " +
            "would make up the trip's 1,200 in 17 months"
    }

    @Test
    fun `a year in five streams and a panel of Nivy's own`() = runTest {
        val scene = chat(YearQuestions, "year-1").scene

        // 3,929.33 of 13,850
        scene.says(
            "You came out ahead: since July you've saved 3,929.33 EUR, 28.4% of your income",
            "You saved in every month, from 357.34 EUR in November to 997.43 EUR in September",
            "Spending went over your 1,800.00 EUR monthly budget in 2 of the 4 finished months",
            "The months before July aren't in these totals, so the whole year may look different",
        )
        val panel = scene.ofParts.single()
        panel.legend shouldBe "13,850.00\u00A0EUR"
        panel.finding shouldBe "Rent took the most, 32.5% of income"
        scene.first<Flow>().whole.parts.map { it.value.written } shouldContainExactly listOf(
            "4,500.00\u00A0EUR",
            "1,686.70\u00A0EUR",
            "1,261.75\u00A0EUR",
            "2,472.22\u00A0EUR",
            "3,929.33\u00A0EUR",
        )
        scene.nivys().kind shouldBe PanelKind.SavedBars.key
        scene.nivys().finding shouldBe "A finished month left you 635.72\u00A0EUR on average"
        scene.nivys().notes shouldContainExactly listOf("December is still running, and July is only partly counted")
    }

    @Test
    fun `what changed the most since a month`() = runTest {
        val scene = chat(YearQuestions, "year-1", "year-2").scene

        scene.sentences.last() shouldBe "December is still running, with 120.00\u00A0EUR spent on shopping so far"
        // the rest went from 364.36 to 535.16
        scene.ofParts.single().finding shouldBe
            "Smaller categories, together in The rest, rose 170.80\u00A0EUR, while rent stayed the same"
        scene.first<Compare>().rows.take(3) shouldContainExactly listOf(
            Compare.Row("Shopping", was = 281.0, now = 425.0, picked = true),
            Compare.Row("Groceries", was = 334.2, now = 332.5, picked = false),
            Compare.Row("Rent", was = 750.0, now = 750.0, picked = false),
        )
    }

    @Test
    fun `a year whose spending splits again, under a panel of Nivy's own`() = runTest {
        val scene = chat(YearQuestions, "year-in-parts").scene

        scene.panels[0].shouldBeInstanceOf<ScenePanel.Nivys>().panel.kind shouldBe PanelKind.PairedBars.key
        // 8,450 over 1,808.26, what the last 3 finished months cost on average
        scene.nivys().notes shouldContainExactly
            listOf("Your balance today is 8,450.00\u00A0EUR, covering 4.7 months of recent spending")
        // 1,686.70 less 1,577.42, and 9,920.67 less 9,464.52
        scene.ofParts.single().note shouldBe
            "Across the period, Groceries went over budget by 109.28\u00A0EUR and All spending by 456.15\u00A0EUR"
        val (spending, saved) = scene.first<Flow>().whole.parts
        spending.parts.map { it.label } shouldContainExactly listOf("Rent", "Groceries", "Shopping", "The rest")
        saved.tone shouldBe Tone.Kept
    }

    @Test
    fun `a panel of Nivy's own that a model put in one of its own stands alone`() = runTest {
        val scene = chat(YearQuestions, "year-panel-in-a-panel").scene

        // it holds nothing else, so its title and words are the ones shown
        scene.panels.map { it.id } shouldContainExactly listOf("b1", "p2")
        scene.nivys().kind shouldBe PanelKind.SavedBars.key
        // 169.10 of the 313.10 rise wasn't shopping
        scene.nivys().finding shouldBe
            "Spending went up by 313.10\u00A0EUR from October to November, " +
            "all but 54.0% of it felt in what was saved"
        scene.first<Bridge>().changes.map { it.label to it.value.written } shouldContainExactly listOf(
            "Shopping" to "144.00\u00A0EUR",
            "Groceries" to "-1.70\u00A0EUR",
            "Everything else" to "170.80\u00A0EUR",
        )
    }

    @Test
    fun `whether a purchase can be afforded`() = runTest {
        val scene = chat(LaptopQuestions, "laptop-1").scene

        // 7,634.01 less 1,500, 1,500 less 586.84, and 1,500 over 635.72
        scene.says(
            "Yes, from your balance: a 1,500 laptop would leave 6,134.01 EUR on Dec 31, once planned payments are out",
            "This month's spending money wouldn't cover the laptop: 586.84 EUR is left, 913.16 EUR short of its price",
            "At the 635.72 EUR you save in an average month, the laptop takes 2.4 months of saving to earn back",
        )
        val whole = scene.first<Flow>().whole
        whole.value shouldBe eur(8_450.0, "8,450.00")
        whole.income.shouldBeFalse()
        whole.parts.map { it.value.written } shouldContainExactly
            listOf("1,500.00\u00A0EUR", "815.99\u00A0EUR", "6,134.01\u00A0EUR")
    }

    @Test
    fun `what more put aside would do, with its slider in the note too`() = runTest {
        val chat = chat(LaptopQuestions, "laptop-1", "laptop-2")

        // 586.84 less 150, 1,160 less 150, and 150 of 1,160
        chat.scene.says(
            "Putting 150 more aside every month would pay for the 1,500 laptop in 10 months",
            "This month has room for 150 more: 586.84 EUR of spending money is left, and 436.84 EUR would remain",
            "A month like November wouldn't have room: you spent 1,232.66 EUR by choice, " +
                "against 1,010.00 EUR of spending money with 150 more aside",
        )
        chat.scene.ofParts.single().note shouldBe "150.00\u00A0EUR is 12.9% of this month's spending money"
        chat.scene.first<Course>().months shouldBe 10
        chat.scene.set shouldContainExactly listOf(SavedSet("extra", "More aside a month", 150.0))
        // and at 580, the last stop under the 586.84 left
        chat.moved("extra", 580.0).scene.ofParts.single().note shouldBe
            "580.00\u00A0EUR is 50.0% of this month's spending money"
    }

    @Test
    fun `a price with a slider that a flow, a finding and what adds up all follow`() = runTest {
        val chat = chat(LaptopQuestions, "laptop-tried")
        val (after, ahead) = chat.scene.ofParts

        // 6,950 over 1,808.26
        after.finding shouldBe "After 1,500.00\u00A0EUR, the balance covers 3.8 months of spending"
        chat.scene.first<Course>().once shouldBe Course.Once("Laptop", month = 1, amount = -1_500.0)
        ahead.note shouldBe "Based on the 4 finished months' average, from August to November"

        // and at 2,500: 5,950 over 1,808.26, and 7,634.01 less 2,500
        val dearer = chat.moved("laptop", 2_500.0).scene
        dearer.ofParts[0].finding shouldBe "After 2,500.00\u00A0EUR, the balance covers 3.3 months of spending"
        dearer.first<Flow>().whole.parts.last().value.written shouldBe "5,134.01\u00A0EUR"
        dearer.first<Course>().once?.amount shouldBe -2_500.0
        // it stops where what's left over would go below nothing
        dearer.first<Slider>().stops shouldBe SavedStops(least = 0.0, most = 7_500.0, step = 250.0)
    }

    @Test
    fun `an amount set in both answers moves with the slider on the page`() = runTest {
        val chat = chat(FoodQuestions, "food-1", "food-2", "food-3")

        // 635.72 and 100 more, 321.55 less 100, and 300 less that
        chat.scene.says(
            "Cutting groceries by 100.00 EUR a month would raise your average saving to 735.72 EUR",
            "Average groceries would be 221.55 EUR, 78.45 EUR below your 300.00 EUR monthly budget",
        )
        // the answer before had 50, and this one sets it anew
        sceneOf(chat[1], chat).set.single().amount shouldBe 50.0
        chat.scene.set shouldContainExactly listOf(SavedSet("cut", "Grocery cut a month", 100.0))
        // below 21.55 the groceries would be over the budget, not below it
        chat.scene.first<Slider>().stops shouldBe SavedStops(least = 30.0, most = 320.0, step = 10.0)
        chat.moved("cut", 40.0, scene = 1).scene.says(
            "Cutting groceries by 40.00 EUR a month would raise your average saving to 675.72 EUR",
            "Average groceries would be 281.55 EUR, 18.45 EUR below your 300.00 EUR monthly budget",
        )
    }

    @Test
    fun `an id under the name of its list is the id`() = runTest {
        val scene = chat(FoodQuestions, "food-list-named").scene

        scene.sentences.last() shouldBe "You went over the groceries budget in 3 of the 4 finished months"
        // 334.20 less 298.10
        scene.nivys().finding shouldBe
            "The gap between the lowest and highest full months was only 36.10\u00A0EUR"
    }

    @Test
    fun `a brace too many loses nothing, and of a panel written twice the last stands`() = runTest {
        val scene = chat(FoodQuestions, "food-brace-too-many").scene

        scene.sentences.first() shouldBe
            "Not out of hand by what you planned: Groceries came to 1,686.70\u00A0EUR over the period " +
            "against 1,577.42\u00A0EUR in the budget, 109.28\u00A0EUR over"
        scene.panels.single().shouldBeInstanceOf<ScenePanel.Nivys>().panel.kind shouldBe PanelKind.BudgetTrack.key
    }

    @Test
    fun `a quote missing in a panel leaves out that panel alone`() = runTest {
        // when
        val reading = readingOf(asked(FoodQuestions[0]))
        val read = reading.read(replyAt("replies/food-quote-missing"), over = true)

        // then
        val turn = read.turn.shouldNotBeNull()
        val scene = sceneOf(turn, listOf(turn))
        scene.sentences.size shouldBe 3
        scene.sentences[1] shouldBe
            "You went over the groceries budget in 3 of 4 finished months, by 109.28\u00A0EUR overall"
        scene.panels.shouldBeEmpty()
        read.whole.shouldBeFalse()
    }

    @Test
    fun `a goal with no line for how things are`() = runTest {
        val question = "I want a 2,400 bike, how long if I put away 200 a month?"
        val scene = chat(listOf(question), "bike").scene

        // 2,400 over 200, and over 835.72
        scene.says(
            "You'd have enough for the 2,400 bike in 12 months by putting away 200 a month",
            "Adding 200 to your average saving of 635.72 EUR a month would mean 2.9 months for the bike",
        )
        val course = scene.first<Course>()
        course.now.shouldBeNull()
        course.tried shouldBe Course.Line("Bike fund", 200.0)
    }
}

private val YearQuestions = listOf("How did this year go?", "Which of my spending changed the most since October?")
private val LaptopQuestions =
    listOf("Can I afford a 1,500 laptop?", "What if I put 150 more aside every month for it?")
private val FoodQuestions =
    listOf("Is my food spending getting out of hand?", "What if I cut it by 50 a month?", "Make it 100")

private const val Little = 0.001
