package com.nivy.insights.scene

import com.nivy.data.insights.SavedLink
import com.nivy.data.model.CategoryId
import com.nivy.insights.InsightsSample
import com.nivy.insights.answer.byYear
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.util.Locale
import java.util.UUID

/** What a link of an answer opens: a category's expenses, or everyone's, over a bucket or the whole period. */
class SceneLinksTest {
    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    private val shopping = UUID.fromString("00000000-0000-0000-0000-000000000003")

    // The sample's payload, with shopping a category of the app's.
    private val payload = InsightsSample.Payload.run {
        copy(categories = categories.map { if (it.id == "c.3") it.copy(category = CategoryId(shopping)) else it })
    }

    private fun link(context: String, label: String = "Shopping") =
        part("l1", "Link", """"label":"$label","opens":{"event":{"name":"open","context":{$context}}}""")

    private fun opened(context: String): SavedLink? =
        payload.opened(Json.parseToJsonElement(link(context)).jsonObject, period = "Last 12 months")

    @Test
    fun `a category's link opens its expenses in the bucket it gives`() {
        val november = SavedLink(
            title = "Shopping",
            period = "November",
            from = LocalDate.of(2026, 11, 1),
            to = LocalDate.of(2026, 11, 30),
            category = shopping.toString(),
        )
        opened(""""screen":"category","id":"c.3","bucket":"2026-11"""") shouldBe november
        // as models write them now and then
        opened(""""screen":"category","id":"{c.3}","bucket":"{2026-11}"""") shouldBe november
        opened(""""screen":"category","id":"c.3","month":"2026-11"""") shouldBe november
    }

    @Test
    fun `with no bucket it opens the whole period, and never a day to come`() {
        val period = opened(""""screen":"category","id":"c.3"""").shouldNotBeNull()
        period.period shouldBe "Last 12 months"
        period.from shouldBe LocalDate.of(2026, 7, 10)
        period.to shouldBe InsightsSample.Today

        val december = opened(""""screen":"category","id":"c.3","bucket":"2026-12"""").shouldNotBeNull()
        december.from shouldBe LocalDate.of(2026, 12, 1)
        december.to shouldBe InsightsSample.Today
    }

    @Test
    fun `all spending's link opens everyone's expenses, its name left to the page`() {
        opened(""""screen":"spending","bucket":"2026-10"""") shouldBe SavedLink(
            title = "",
            period = "October",
            from = LocalDate.of(2026, 10, 1),
            to = LocalDate.of(2026, 10, 31),
            category = null,
            everyCategory = true,
        )
    }

    @Test
    fun `a link to nothing the totals have opens nothing`() {
        opened(""""screen":"accounts"""").shouldBeNull()
        opened("").shouldBeNull()
        opened(""""screen":"category"""").shouldBeNull()
        opened(""""screen":"category","id":"c.9","bucket":"2026-11"""").shouldBeNull()
        opened(""""screen":"category","id":"c.3","bucket":"2025-11"""").shouldBeNull()
        opened(""""screen":"spending","bucket":"November"""").shouldBeNull()
        payload.opened(Json.parseToJsonElement(part("l1", "Link")).jsonObject, "Last 12 months").shouldBeNull()
    }

    @Test
    fun `where nothing was spent there's nothing to open`() {
        // given: shopping only in October, and nothing at all in September
        val october = payload.buckets.indexOfFirst { it.key == "2026-10" }
        val september = payload.buckets.indexOfFirst { it.key == "2026-09" }
        val some = payload.copy(
            spending = payload.spending.mapIndexed { index, spent -> if (index == september) 0.0 else spent },
            categories = payload.categories.map { category ->
                category.copy(
                    values = category.values.mapIndexed { index, spent ->
                        if (category.id == "c.3" && index == october) spent else 0.0
                    },
                )
            },
        )
        fun opens(context: String) =
            some.opened(Json.parseToJsonElement(link(context)).jsonObject, period = "Last 12 months") != null

        // then
        opens(""""screen":"category","id":"c.3","bucket":"2026-10"""") shouldBe true
        opens(""""screen":"category","id":"c.3","bucket":"2026-11"""") shouldBe false
        opens(""""screen":"category","id":"c.3"""") shouldBe true
        opens(""""screen":"category","id":"c.1"""") shouldBe false
        opens(""""screen":"spending","bucket":"2026-09"""") shouldBe false
        opens(""""screen":"spending","bucket":"2026-10"""") shouldBe true
    }

    @Test
    fun `a bucket is read as a number too, and one there that isn't one is no link to the whole period`() {
        // given: totals by year, whose keys are numbers
        val years = byYear(2)
        fun opened(bucket: String) = years.opened(
            Json.parseToJsonElement(link(""""screen":"spending",$bucket""")).jsonObject,
            period = "Last 2 years",
        )
        val all = opened(""""bucket":null""").shouldNotBeNull()

        // then
        opened(""""bucket":2025""").shouldNotBeNull() shouldBe opened(""""bucket":"2025"""")
        opened(""""bucket":2025""")?.to shouldBe LocalDate.of(2025, 12, 31)
        opened(""""month":2025""") shouldBe opened(""""bucket":2025""")
        listOf("2024", "true", """["2025"]""", """{"key":"2025"}""").forEach { none ->
            opened(""""bucket":$none""").shouldBeNull()
            opened(""""month":$none""").shouldBeNull()
        }
        // none given is the whole period, however it's said
        all.from shouldBe LocalDate.of(2025, 1, 1)
        opened(""""bucket":""""") shouldBe all
    }

    @Test
    fun `a link is at its panel's foot, wherever the model put it, and one that opens nothing isn't there`() = runTest {
        val figure = part("x1", "Figures", """"items":[{"label":"Shopping","value":"{c.3.avg}"}]""")
        val panel = part("p1", "Panel", """"title":"Shopping",${children("l1", "x1")}""")
        suspend fun shown(link: String): ScenePanel.OfParts {
            val turn = readingOf(asked("Is 300 enough?"), payload = payload)
                .read(answered(listOf("p1"), panel, figure, link), over = true).turn.shouldNotBeNull()
            return sceneOf(turn, listOf(turn)).ofParts.single()
        }

        val november = """"screen":"category","id":"c.3","bucket":"2026-11""""
        shown(link(november, label = "{2026-11}'s shopping")).run {
            parts.size shouldBe 1
            link shouldBe SceneLink("November's shopping", opened(november).shouldNotBeNull())
        }
        // to nothing, and with words that don't pass
        shown(link(""""screen":"home"""")).run { parts.size to link } shouldBe (1 to null)
        shown(link(november, label = "All 24 of them")).run { parts.size to link } shouldBe (1 to null)
    }
}
