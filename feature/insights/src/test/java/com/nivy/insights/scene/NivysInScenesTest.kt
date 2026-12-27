package com.nivy.insights.scene

import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.FakeScreenPanels
import com.nivy.insights.InsightsSample
import com.nivy.insights.lentBy
import com.nivy.wallet.ui.insights.PanelsAsked
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** Nivy's own panels in an answer: those the model fills, and those a screen lends, kept as they were read. */
class NivysInScenesTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    // What the screen worked out, in order: the month and the kind it was asked for.
    private val worked = mutableListOf<String>()
    private val screen = FakeScreenPanels(PanelKind.Pace, PanelKind.Calendar, PanelKind.MonthBalance) { kind, input ->
        ("${kind.key} ${input.month}").also { worked += it }.takeIf { kind != PanelKind.MonthBalance }
    }
    private val lent = lentBy(screen)

    private fun nivys(id: String, panel: String) = part(id, "NivyPanel", """"panel":{$panel}""")

    // What reads the reply to a question after those [before], with the panels the screen lends.
    private suspend fun reading(before: List<SavedTurn> = emptyList()): SceneReading {
        val asked = PanelsAsked(InsightsSample.Period.first..InsightsSample.Today, startDayOfMonth = 1, "EUR")
        return readingOf(asked("What stands out?", before), before, lent = lent, ready = lent.ready(asked))
    }

    private suspend fun shown(held: List<String>, vararg parts: String): List<ScenePanel> {
        val turn = reading().read(answered(held, *parts), over = true).turn.shouldNotBeNull()
        return sceneOf(turn, listOf(turn)).panels
    }

    @Test
    fun `one the model fills is kept filled, whatever else it wrote in it`() = runTest {
        val panel = shown(
            listOf("n1"),
            nivys(
                "n1",
                """"kind":"savedBars","title":"Saved by month","finding":"You saved {saved.avg} a month",""" +
                    """"notes":["Since {2026-07}"],"highlight":"2026-11","series":["spending"],"rate":0.4""",
            ),
        ).single() as ScenePanel.Nivys

        panel.id shouldBe "n1"
        panel.panel.title shouldBe "Saved by month"
        panel.panel.finding shouldBe "You saved 635.72\u00A0EUR a month"
        panel.panel.notes shouldContainExactly listOf("Since July")
    }

    @Test
    fun `one a screen lends is worked out once, however often the reply is read`() = runTest {
        // given
        val reply = answered(
            listOf("n1", "n2"),
            nivys("n1", """"kind":"pace","month":"2026-11""""),
            nivys("n2", """"kind":"calendar""""),
        )
        val reading = reading()

        // when: it comes a character at a time
        (0..reply.length).forEach { reading.read(reply.take(it), over = false) }
        val turn = reading.read(reply, over = true).turn.shouldNotBeNull()

        // then
        worked shouldContainExactly listOf("pace 2026-11", "calendar null")
        val panels = sceneOf(turn, listOf(turn)).panels.map { (it as ScenePanel.Nivys).panel }
        panels.map { it.data } shouldContainExactly
            listOf(JsonPrimitive("pace 2026-11"), JsonPrimitive("calendar null"))
    }

    @Test
    fun `one that isn't offered, has nothing to show or doesn't pass is left out`() = runTest {
        shown(
            listOf("n1", "n2", "n3", "n4", "n5"),
            // one no screen lends, one with nothing to show, one the phone doesn't know, one with no finding
            nivys("n1", """"kind":"line""""),
            nivys("n2", """"kind":"monthBalance","month":"2026-11""""),
            nivys("n3", """"kind":"pie","title":"Spending","finding":"Rent was {c.1.avg}""""),
            nivys("n4", """"kind":"savedBars","title":"Saved by month""""),
            part("n5", "NivyPanel", """"panel":"pace""""),
        ).shouldBeEmpty()
    }

    @Test
    fun `the same one twice is there once, and so is a finding alone`() = runTest {
        val pace = """"kind":"pace","month":"2026-11""""
        val finding = """"kind":"finding","finding":"""
        shown(
            listOf("n1", "n2", "n3", "n4", "n5"),
            nivys("n1", pace),
            nivys("n2", pace),
            nivys("n3", """$finding"Rent was {c.1.avg} a month""""),
            nivys("n4", """$finding"Food was {c.2.avg} a month""""),
            nivys("n5", """"kind":"pace","month":"2026-12""""),
        ).map { it.id } shouldContainExactly listOf("n1", "n3", "n5")
    }

    @Test
    fun `one in a panel of the model's stands under it, and one that fails takes that panel with it`() = runTest {
        val rent = part("x1", "Figures", """"items":[{"label":"Rent","value":"{c.1.avg}"}]""")
        val pace = nivys("n1", """"kind":"pace","month":"2026-11"""")
        fun panel(id: String, vararg held: String) = part(id, "Panel", """"title":"Rent",${children(*held)}""")

        shown(listOf("p1"), panel("p1", "n1", "x1"), rent, pace).map { it.id } shouldContainExactly listOf("p1", "n1")
        shown(listOf("p1"), panel("p1", "n1"), pace).map { it.id } shouldContainExactly listOf("n1")
        shown(listOf("p1"), panel("p1", "n1", "x1"), rent, nivys("n1", """"kind":"line"""")).shouldBeEmpty()
        // and one the root holds too is there once
        shown(listOf("n1", "p1"), panel("p1", "n1", "x1"), rent, pace).map { it.id } shouldContainExactly
            listOf("n1", "p1")
    }

    @Test
    fun `one it can't draw an amount of a slider in is left out`() = runTest {
        // given
        val panel = nivys("n1", """"kind":"savedBars","title":"Saved","finding":"With {set.cap} less a month"""")
        val reply = answered(listOf("n1"), panel, set = """"cap":200""")

        // then
        val turn = reading().read(reply, over = true).turn.shouldNotBeNull()
        sceneOf(turn, listOf(turn)).panels.shouldBeEmpty()
    }

    @Test
    fun `one in an earlier answer that's changed stays as it was kept, but where it's written anew`() = runTest {
        // given
        val first = reading().read(
            answered(
                listOf("p1"),
                part("p1", "Panel", """"title":"Rent",${children("x1", "n1")}"""),
                part("x1", "Figures", """"items":[{"label":"Rent","value":"{c.1.avg}"}]"""),
                nivys("n1", """"kind":"pace","month":"2026-11""""),
            ),
            over = true,
        ).turn.shouldNotBeNull()
        val own = made("a2") + written("a2", root("s1"), said("s1", RentSaid, role = "answer"))
        suspend fun changed(part: String): List<ScenePanel> {
            val reply = own + written("a1", part)
            val turn = reading(listOf(first)).read(reply, over = true).turn.shouldNotBeNull()
            return sceneOf(turn, listOf(first, turn)).panels
        }
        worked.clear()

        // then: another part of its panel changed
        val figure = part("x1", "Figures", """"items":[{"label":"Food","value":"{c.2.avg}"}]""")
        changed(figure).map { it.scene to it.id } shouldContainExactly listOf(1 to "p1", 1 to "n1")
        worked.shouldBeEmpty()

        // and it itself
        val december = nivys("n1", """"kind":"pace","month":"2026-12"""")
        changed(december).filterIsInstance<ScenePanel.Nivys>().map { it.panel.data } shouldContainExactly
            listOf(JsonPrimitive("pace 2026-12"))
        worked shouldContainExactly listOf("pace 2026-12")
    }

    @Test
    fun `an answer that's kept shows them without the screen`() = runTest {
        // given
        val reply = answered(listOf("n1"), nivys("n1", """"kind":"pace","month":"2026-11""""))
        val turn = reading().read(reply, over = true).turn.shouldNotBeNull()
        worked.clear()

        // then
        val panel = sceneOf(turn, listOf(turn)).panels.single() as ScenePanel.Nivys
        panel.panel.data shouldBe JsonPrimitive("pace 2026-11")
        worked.shouldBeEmpty()
    }
}
