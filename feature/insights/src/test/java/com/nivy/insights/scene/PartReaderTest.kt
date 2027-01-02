package com.nivy.insights.scene

import com.nivy.data.insights.SavedTurn
import com.nivy.insights.InsightsSample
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
import com.nivy.wallet.ui.component.Tone
import io.kotest.matchers.booleans.shouldBeFalse
import io.kotest.matchers.booleans.shouldBeTrue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Test
import java.time.YearMonth
import java.util.Locale

/**
 * Each part a panel shows, when it's whole and when it isn't: then its panel goes, never the answer. November
 * cost 2,042.66, 750 on rent, 425 on shopping and 332.50 on groceries, October 1,729.56, 281 of it on shopping.
 */
class PartReaderTest {
    @Before
    fun setUp() {
        // Amounts and shares as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    // What the panel that holds [part], "x1", shows, with the [others] it needs beside it: null when it's left out.
    private suspend fun read(part: String, vararg others: String): ScenePart? {
        val panel = part("p1", "Panel", """"title":"A panel",${children("x1")}""")
        val scene = shown(answered(listOf("p1"), panel, part, *others)).shouldNotBeNull()
        // whatever becomes of the panel, the answer stands
        scene.sentences shouldContainExactly listOf(RentShown)
        return scene.ofParts.singleOrNull()?.parts?.single()
    }

    private suspend fun figures(vararg items: String): ScenePart? =
        read(part("x1", "Figures", """"items":[${items.joinToString(",")}]"""))

    private suspend fun flow(whole: String, vararg parts: String): ScenePart? =
        read(part("x1", "Flow", """"whole":{"label":"Spent","value":"$whole"},"parts":[${parts.joinToString(",")}]"""))

    private suspend fun bridge(vararg changes: String, to: String = "{spending.2026-11}"): ScenePart? = read(
        part(
            "x1",
            "Bridge",
            """"from":${item("October", "{spending.2026-10}")},"changes":[${changes.joinToString(",")}],""" +
                """"to":${item("November", to)}""",
        ),
    )

    private suspend fun course(properties: String): ScenePart? = read(part("x1", "Course", properties))

    private suspend fun hundred(vararg parts: String, whole: String = "{spending.2026-11}"): ScenePart? =
        read(part("x1", "Hundred", """"whole":"$whole","parts":[${parts.joinToString(",")}]"""))

    private suspend fun compare(vararg rows: String, before: String = "{2026-10}"): ScenePart? = read(
        part("x1", "Compare", """"before":"$before","after":"{2026-11}","rows":[${rows.joinToString(",")}]"""),
    )

    @Test
    fun `figures are one to three, of any measure, a note that doesn't pass dropped alone`() = runTest {
        figures(
            item("Saved", "{saved.2026-11}", """"note":"{savedShare.2026-11} of its income""""),
            item("Share", " {savedShare.2026-11} ", """"note":"You should save more""""),
            item("Purchases", "{purchases.2026-11}", """"note":"999 of them""""),
        ) shouldBe Figures(
            listOf(
                Figures.Item("Saved", eur(357.34, "357.34"), "14.9% of its income"),
                Figures.Item("Share", share((2_400 - 2_042.66) / 2_400, "14.9%"), note = null),
                Figures.Item("Purchases", count(62.0, "62"), note = null),
            ),
        )

        val rent = item("Rent", "{c.1.avg}")
        figures().shouldBeNull()
        figures(rent, rent, rent, rent).shouldBeNull()
        read(part("x1", "Figures")).shouldBeNull()
        read(part("x1", "Figures", """"items":["{c.1.avg}"]""")).shouldBeNull()
    }

    @Test
    fun `a value the phone can't work out leaves its part out, never empty or taken for zero`() = runTest {
        val rent = item("Rent", "{c.1.avg}")
        listOf(
            // no such id, a name, words around it, typed by the model, by nothing left, no value at all
            "{c.9.avg}", "{2026-11}", "{c.1.avg} a month", "750", "{calc:c.1.avg/(c.1.avg-c.1.avg)}", "", "{}",
            // and a number the person never gave, or half a placeholder
            "{calc:c.1.avg-150}", "{c.1.avg", "c.1.avg",
        ).forEach { value ->
            figures(rent, item("What it was", value)).shouldBeNull()
        }
        figures(rent, """{"label":"What it was"}""").shouldBeNull()
        figures(rent, """{"label":"What it was","value":750}""").shouldBeNull()
        // one the person gave is theirs to use
        figures(rent, item("What it would be", "{calc:c.1.avg-300}")).shouldNotBeNull()
    }

    @Test
    fun `a name that's missing or doesn't pass leaves its part out`() = runTest {
        listOf("", "  ", "Rent of 750", "You should cut this", "{c.9.name}").forEach { label ->
            figures(item(label, "{c.1.avg}")).shouldBeNull()
        }
        figures("""{"value":"{c.1.avg}"}""").shouldBeNull()
        // a date of the totals is one, and so is a number the person gave
        figures(item("{2026-11}", "{c.1.avg}"), item("With 300 less", "{calc:c.1.avg-300}")).shouldNotBeNull()
    }

    @Test
    fun `a flow is whole when what each splits into comes to it, to the cent`() = runTest {
        val rest = "{calc:spending.2026-11-c.1.2026-11-c.3.2026-11}"
        val flow = flow(
            "{spending.2026-11}",
            item("Rent", "{c.1.2026-11}"),
            item("Shopping", "{c.3.2026-11}", """"tone":"picked""""),
            item("The rest", rest, """"from":"Nothing by this name""""),
        ).shouldBeInstanceOf<Flow>()
        flow.whole.parts.map { it.label to it.tone } shouldContainExactly
            listOf("Rent" to Tone.Plain, "Shopping" to Tone.Picked, "The rest" to Tone.Plain)
        // spending isn't money that came in
        flow.whole.income.shouldBeFalse()

        // a part missing, one too many, one below zero, and a whole of nothing
        flow("{spending.2026-11}", item("Rent", "{c.1.2026-11}"), item("Shopping", "{c.3.2026-11}")).shouldBeNull()
        flow(
            "{spending.2026-11}",
            item("Rent", "{c.1.2026-11}"),
            item("Shopping", "{c.3.2026-11}"),
            item("The rest", rest),
            item("Groceries", "{c.2.2026-11}"),
        ).shouldBeNull()
        flow(
            "{c.1.avg}",
            item("Spending", "{spending.2026-11}"),
            item("Less", "{calc:c.1.avg-spending.2026-11}"),
        ).shouldBeNull()
        flow("{calc:c.1.avg-c.1.avg}", item("A", "{calc:c.1.avg-c.1.avg}"), item("B", "{calc:c.1.avg-c.1.avg}"))
            .shouldBeNull()
        flow("{spending.2026-11}", item("All of it", "{spending.2026-11}")).shouldBeNull()
        flow("{purchases.2026-11}", item("A", "{purchases.2026-11}"), item("B", "{calc:c.1.avg-c.1.avg}"))
            .shouldBeNull()
    }

    @Test
    fun `a flow's part that splits comes to what it splits into, and only two are drawn`() = runTest {
        // given: spending is 810 fixed and 1,232.66 by choice, 425 of it shopping, 289 of that on one thing
        val parts = arrayOf(
            item("Fixed", "{fixed.2026-11}"),
            item("By choice", "{chosen.2026-11}"),
            item("Shopping", "{c.3.2026-11}", """"from":"By choice""""),
            item("Other", "{calc:chosen.2026-11-c.3.2026-11}", """"from":"By choice""""),
            item("One thing", "{habits.biggest}", """"from":"Shopping""""),
            item("More of it", "{calc:c.3.2026-11-habits.biggest}", """"from":"Shopping""""),
        )

        // then
        val (fixed, chosen) = flow("{spending.2026-11}", *parts).shouldBeInstanceOf<Flow>().whole.parts
        fixed.parts shouldBe emptyList()
        chosen.parts.map { it.label } shouldContainExactly listOf("Shopping", "Other")
        chosen.parts[0].parts shouldBe emptyList()

        // and one that doesn't come to it leaves it out, however deep it is
        flow("{spending.2026-11}", *parts.copyOf(5).requireNoNulls()).shouldBeNull()
        flow("{spending.2026-11}", *parts.copyOf(3).requireNoNulls()).shouldBeNull()
    }

    @Test
    fun `parts of a flow that split into each other, or into themselves, leave it out`() = runTest {
        val spent = item("Spent on it", "{spending.2026-11}")
        val nothing = item("Nothing", "{calc:c.1.avg-c.1.avg}")
        flow("{spending.2026-11}", spent, nothing, item("Rent", "{c.1.avg}", """"from":"Rent"""")).shouldBeNull()
        flow(
            "{spending.2026-11}",
            spent,
            nothing,
            item("Rent", "{c.1.avg}", """"from":"Home""""),
            item("Home", "{c.1.avg}", """"from":"Rent""""),
        ).shouldBeNull()
        // and so does a split of a name two parts have, as it could be either's
        flow(
            "{spending.2026-11}",
            item("Rent", "{c.1.2026-11}"),
            item("Rent", "{calc:spending.2026-11-c.1.2026-11}"),
            item("Home", "{c.1.2026-11}", """"from":"Rent""""),
        ).shouldBeNull()
    }

    @Test
    fun `a bridge's changes come to the whole difference, those of nothing dropped`() = runTest {
        val shopping = item("Shopping", "{calc:c.3.2026-11-c.3.2026-10}")
        val rent = item("Rent", "{calc:c.1.2026-11-c.1.2026-10}")
        val rest = item("The rest", "{calc:spending.2026-11-spending.2026-10-c.3.2026-11+c.3.2026-10}")

        val bridge = bridge(shopping, rent, rest).shouldBeInstanceOf<Bridge>()
        bridge.changes.map { it.label } shouldContainExactly listOf("Shopping", "The rest")
        bridge.to.value shouldBe eur(2_042.66, "2,042.66")

        // one missing, one alone, five of them, and nothing that changed
        bridge(shopping, rent).shouldBeNull()
        bridge(item("Spending", "{calc:spending.2026-11-spending.2026-10}")).shouldBeNull()
        bridge(shopping, rent, rest, rent, rent).shouldBeNull()
        bridge(rent, rent, to = "{spending.2026-10}").shouldBeNull()
        read(part("x1", "Bridge", """"changes":[$shopping,$rest]""")).shouldBeNull()
    }

    @Test
    fun `what adds up has a line at least, over 3 to 24 months from the next one`() = runTest {
        val now = """"now":{"label":"As now","eachMonth":"{saved.avg}"}"""
        val tried = """"tried":{"label":"With 300 more","eachMonth":"{calc:saved.avg+300}"}"""
        suspend fun months(property: String) = (course(""""adds":"Saved",$now$property""") as? Course)?.months

        course(""""adds":"Saved",$now,$tried,"months":6""") shouldBe Course(
            adds = "Saved",
            first = NextMonth,
            months = 6,
            now = Course.Line("As now", 635.72),
            tried = Course.Line("With 300 more", 935.72),
            once = null,
        )
        months("") shouldBe 12
        months(""","months":"6"""") shouldBe 6
        months(""","months":1""") shouldBe 3
        months(""","months":60""") shouldBe 24

        // no line, no word for it, and one of the two lines that can't be worked out
        course(""""adds":"Saved"""").shouldBeNull()
        course(now).shouldBeNull()
        course(""""adds":"Saved",$now,"tried":{"label":"With less","eachMonth":"{calc:saved.avg+150}"}""")
            .shouldBeNull()
        course(""""adds":"Saved",$now,"tried":"{saved.avg}"""").shouldBeNull()
        // a null is a property left out
        course(""""adds":"Saved",$now,"tried":null,"once":null""").shouldNotBeNull()
    }

    @Test
    fun `what happens once is a cost, but where it's said to be a gain, in one of the months drawn`() = runTest {
        suspend fun once(month: String, amount: String = "{calc:1200}", way: String = "") = course(
            """"adds":"Saved","months":6,"now":{"label":"As now","eachMonth":"{saved.avg}"},""" +
                """"once":{"label":"Trip","month":"$month","amount":"$amount"$way}""",
        )

        (once("2027-01") as? Course)?.once shouldBe Course.Once("Trip", 1, -1_200.0)
        (once("2027-06", way = ""","way":"cost"""") as? Course)?.once shouldBe Course.Once("Trip", 6, -1_200.0)
        (once("2027-06", way = ""","way":"gain"""") as? Course)?.once shouldBe Course.Once("Trip", 6, 1_200.0)

        // this month's is now, before the first
        (once("2026-12") as? Course)?.once shouldBe Course.Once("Trip", 0, -1_200.0)

        // last month, one after the last, one that's none, and an amount the person never gave
        once("2026-11").shouldBeNull()
        once("2027-07").shouldBeNull()
        once("March").shouldBeNull()
        once("2027-03", amount = "{calc:900}").shouldBeNull()
    }

    @Test
    fun `what adds up starts after the month that's running, whichever day months start on`() = runTest {
        // given: Dec 17, before a month that starts on the 25th
        val payload = InsightsSample.Payload.copy(monthStartDay = 25)
        val course = part(
            "x1",
            "Course",
            """"adds":"Saved","tried":{"label":"With a trip","eachMonth":"{saved.avg}"},""" +
                """"once":{"label":"Trip","month":"2026-12","amount":"{calc:300}"}""",
        )

        // when
        val turns = emptyList<SavedTurn>()
            .andAsked("And a trip of 300 next month?", answered(listOf("x1"), course), payload)

        // then: also as it's worked out again from what's kept
        val kept = Json.decodeFromString<SavedTurn>(Json.encodeToString(turns.single()))
        listOf(turns, listOf(kept)).forEach { chat ->
            chat.scene.first<Course>().first shouldBe YearMonth.of(2026, 12)
            chat.scene.first<Course>().once?.month shouldBe 1
        }
    }

    @Test
    fun `parts come to their whole but for a cent of rounding, and what's left under none by that is none`() = runTest {
        // given: three categories that are all there is, a month's average of each rounded up on its own, theirs down
        fun over(amount: Double) = listOf(0.0, 0.01, 0.01, 0.01, 0.0, 0.0).map { amount + it }
        val each = listOf(100.0, 200.0, 300.0).map(::over)
        val payload = InsightsSample.Payload.run {
            copy(
                spending = buckets.indices.map { month -> each.sumOf { it[month] } },
                categories = categories.zip(each) { category, values -> category.copy(values = values) },
            )
        }
        val named = listOf(item("Rent", "{c.1.avg}"), item("Food", "{c.2.avg}"), item("Shopping", "{c.3.avg}"))
        val rest = item("The rest", "{calc:spending.avg-c.1.avg-c.2.avg-c.3.avg}")
        suspend fun read(component: String, whole: String, parts: List<String>) =
            emptyList<SavedTurn>().andAsked(
                question = "Where does a month's money go?",
                reply = answered(listOf("x1"), part("x1", component, """"whole":$whole,"parts":$parts""")),
                payload = payload,
            ).scene.ofParts.single().parts.single()

        // then: 600.02 in all, and 600.03 by its parts
        val amounts = listOf(eur(100.01, "100.01"), eur(200.01, "200.01"), eur(300.01, "300.01"))
        listOf(named to amounts, named + rest to amounts + eur(0.0, "0.00")).forEach { (parts, shown) ->
            read("Flow", """{"label":"Spent","value":"{spending.avg}"}""", parts)
                .shouldBeInstanceOf<Flow>().whole.parts.map { it.value } shouldContainExactly shown
            read("Hundred", """"{spending.avg}"""", parts)
                .shouldBeInstanceOf<Hundred>().parts.map { it.value } shouldContainExactly shown
        }
    }

    @Test
    fun `parts of a hundred come to no more than their whole`() = runTest {
        val rent = item("Rent", "{c.1.2026-11}", """"tone":"picked"""")
        val rest = item("The rest", "{calc:spending.2026-11-c.1.2026-11}")
        hundred(rent, rest).shouldBeInstanceOf<Hundred>().parts.map { it.tone } shouldContainExactly
            listOf(Tone.Picked, Tone.Plain)
        // what they leave is left
        hundred(rent, item("Shopping", "{c.3.2026-11}")).shouldNotBeNull()

        hundred(rent, rest, item("Shopping", "{c.3.2026-11}")).shouldBeNull()
        hundred(rent).shouldBeNull()
        hundred(rent, rent, rent, rent, rent, rent).shouldBeNull()
        hundred(rent, item("Less", "{calc:c.3.2026-10-c.3.2026-11}")).shouldBeNull()
        hundred(rent, rest, whole = "{calc:c.1.avg-c.1.avg}").shouldBeNull()
    }

    @Test
    fun `amounts are compared over two named times, one of them above nothing`() = runTest {
        val shopping = """{"label":"Shopping","was":"{c.3.2026-10}","now":"{c.3.2026-11}","tone":"picked"}"""
        val rent = """{"label":"Rent","was":"{c.1.2026-10}","now":"{c.1.2026-11}"}"""
        val nothing = """{"label":"None","was":"{calc:c.1.avg-c.1.avg}","now":"{calc:c.1.avg-c.1.avg}"}"""
        val less = """{"label":"Less","was":"{c.3.2026-11}","now":"{calc:c.3.2026-10-c.3.2026-11}"}"""

        compare(shopping, rent) shouldBe Compare(
            before = "October",
            after = "November",
            rows = listOf(
                Compare.Row("Shopping", was = 281.0, now = 425.0, picked = true),
                Compare.Row("Rent", was = 750.0, now = 750.0, picked = false),
            ),
        )
        compare(shopping, nothing).shouldNotBeNull()

        compare(nothing, nothing).shouldBeNull()
        compare(shopping).shouldBeNull()
        compare(shopping, less).shouldBeNull()
        compare(shopping, """{"label":"Rent","was":"{c.1.2026-10}"}""").shouldBeNull()
        compare(shopping, rent, rent, rent, rent, rent, rent).shouldBeNull()
        compare(shopping, rent, before = "").shouldBeNull()
        // an amount is no time, and a name of one is, whichever id it has
        compare(shopping, rent, before = "{spending.2026-10}").shouldBeNull()
        compare(shopping, rent, before = "{calc:c.1.avg}").shouldBeNull()
        compare(shopping, rent, before = "{change.from}").shouldNotBeNull()
        compare(shopping, rent, before = "In {2026-10}").shouldNotBeNull()
    }

    @Test
    fun `a choice has 2 or 3 views, each figures or a chart, and every one of them whole`() = runTest {
        val rent = part("v1", "Figures", """"items":[${item("Rent", "{c.1.avg}")}]""")
        val food = part("v2", "Figures", """"items":[${item("Groceries", "{c.2.avg}")}]""")
        val wrong = part("v2", "Figures", """"items":[${item("Groceries", "{c.9.avg}")}]""")
        fun choice(vararg views: String, value: String = "") = part(
            "x1",
            "Choice",
            """"options":[${views.joinToString(",") { """{"label":"By $it","child":"$it"}""" }}]$value""",
        ).replace("By v1", "Rent").replace("By v2", "Food").replace("By x1", "Itself")

        // bound to nothing, it's kept at a place of its own
        val choice = read(choice("v1", "v2"), rent, food).shouldBeInstanceOf<Choice>()
        choice.path shouldBe "view/x1"
        choice.shown shouldBe 0
        choice.options.map { it.label } shouldContainExactly listOf("Rent", "Food")
        // it starts where the model says, and never at a view it hasn't
        read(choice("v1", "v2", value = ""","value":1"""), rent, food).shouldBeInstanceOf<Choice>().shown shouldBe 1
        read(choice("v1", "v2", value = ""","value":7"""), rent, food).shouldBeInstanceOf<Choice>().shown shouldBe 1

        // a view that can't be worked out, though it doesn't show; one that never came; one view; itself; a slider
        read(choice("v1", "v2"), rent, wrong).shouldBeNull()
        read(choice("v1", "v2"), rent).shouldBeNull()
        read(choice("v1"), rent).shouldBeNull()
        read(choice("v1", "x1"), rent).shouldBeNull()
        read(choice("v1", "v2"), rent, part("v2", "Slider", """"label":"Rent","most":"{c.1.avg}"""")).shouldBeNull()
    }

    @Test
    fun `a component the phone doesn't know leaves its panel out`() = runTest {
        read(part("x1", "PieChart", """"value":"{c.1.avg}"""")).shouldBeNull()
        read(part("x1", "Sentence", """"text":"Rent was {c.1.avg}"""")).shouldBeNull()
        read(part("x1", "Panel", """"title":"Another",${children("x2")}"""), part("x2", "Figures")).shouldBeNull()
        read(part("x1", "figures", """"items":[${item("Rent", "{c.1.avg}")}]""")).shouldBeNull()
    }

    @Test
    fun `money that came in is told from the rest by its id`() = runTest {
        suspend fun income(value: String) = flow(value, item("Half", half(value)), item("The other", half(value)))
            .shouldBeInstanceOf<Flow>().whole.income

        income("{income.2026-11}").shouldBeTrue()
        income("{ figures.income.total }").shouldBeTrue()
        income("{balance.now}").shouldBeFalse()
        income("{calc:income.2026-11+income.2026-10}").shouldBeFalse()
    }

    // Half of [value], a placeholder.
    private fun half(value: String): String {
        val inside = value.trim('{', '}', ' ').removePrefix("calc:")
        return "{calc:($inside)/2}"
    }

    // An amount of a part by its [label], with its other [properties] in JSON.
    private fun item(label: String, value: String, properties: String = ""): String =
        listOf(""""label":"$label"""", """"value":"$value"""", properties).filter { it.isNotEmpty() }
            .joinToString(",", "{", "}")
}
