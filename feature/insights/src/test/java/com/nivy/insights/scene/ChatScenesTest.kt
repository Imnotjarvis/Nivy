package com.nivy.insights.scene

import com.nivy.data.insights.SavedChat
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.InsightsSample
import com.nivy.insights.scene.ScenePart.Choice
import com.nivy.insights.scene.ScenePart.Slider
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeSameInstanceAs
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** A chat as it's kept: drawn again from that alone, and its sliders and choices set by the person. */
class ChatScenesTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    private fun List<SavedTurn>.keptAndRead(): List<SavedTurn> =
        Json.decodeFromString<SavedChat>(Json.encodeToString(SavedChat.serializer(), SavedChat(this))).turns

    @Test
    fun `a chat kept and read back draws the same, its sliders at every stop too`() = runTest {
        // given
        val chat = sampleChat(4)

        // when
        val kept = chat.keptAndRead()

        // then
        kept shouldBe chat
        kept.forEachIndexed { index, turn -> sceneOf(turn, kept) shouldBe sceneOf(chat[index], chat) }
        chat.scene.first<Slider>().stops.all.forEach { stop ->
            val moved = chat.moved("shopping", stop, scene = 1)
            moved.keptAndRead().scene shouldBe moved.scene
            kept.moved("shopping", stop, scene = 1).scene shouldBe moved.scene
        }
    }

    @Test
    fun `replies models wrote are drawn the same once they're kept`() = runTest {
        mapOf(
            "november-1" to SampleQuestions[0],
            "november-3" to SampleQuestions[2],
            "laptop-tried" to "Can I afford a 1,500 laptop?",
            "food-brace-too-many" to "Is my food spending getting out of hand?",
            "year-in-parts" to "How did this year go?",
            "year-panel-in-a-panel" to "How did this year go?",
        ).forEach { (reply, question) ->
            val chat = emptyList<SavedTurn>().andAsked(question, replyAt("replies/$reply"))
            chat.keptAndRead().scene shouldBe chat.scene
        }
    }

    @Test
    fun `a turn keeps the figures its answer uses, and no others`() = runTest {
        // given
        val figure = part("x1", "Figures", """"items":[{"label":"Less","value":"{calc:c.2.avg-300}"}]""")

        // when
        val turn = emptyList<SavedTurn>().andAsked("Is 300 enough?", answered(listOf("x1"), figure)).single()

        // then
        val totals = turn.totals.shouldNotBeNull()
        totals.figures.keys shouldBe setOf("c.1.avg", "c.2.avg")
        totals.figures.getValue("c.2.avg").value shouldBe 321.55
        totals.id shouldBe InsightsSample.Payload.totalsId()
        totals.currency shouldBe "EUR"
        totals.today shouldBe InsightsSample.Today
        totals.grouping shouldBe "month"
    }

    @Test
    fun `totals have the same id when they're sent the same, and another for any change in them`() {
        val payload = InsightsSample.Payload
        payload.totalsId() shouldBe payload.copy().totalsId()
        payload.totalsId().length shouldBe 64
        payload.copy(currency = "BGN").totalsId() shouldNotBe payload.totalsId()
        payload.copy(today = payload.today.plusDays(1)).totalsId() shouldNotBe payload.totalsId()
    }

    @Test
    fun `an answer that was never read has nothing to show`() {
        val turn = asked("Is 300 enough?")
        sceneOf(turn, listOf(turn)) shouldBe Scene(emptyList(), emptyList())
        sceneOf(turn, listOf(turn)).set.shouldBeEmpty()
    }

    @Test
    fun `a slider goes to its stops alone`() = runTest {
        // given: one from 0 to 420 by 10, at 200
        val turn = sampleChat(3).last()

        // then
        turn.with(0, "set/shopping", 0.0).scenes[0].data shouldBe mapOf("set/shopping" to 0.0)
        turn.with(0, "set/shopping", 420.0).scenes[0].data shouldBe mapOf("set/shopping" to 420.0)
        // as a finger's place comes, rounded
        turn.with(0, "set/shopping", 119.99999f.toDouble()).scenes[0].data shouldBe mapOf("set/shopping" to 120.0)
        // where it started stays as it was
        turn.with(0, "set/shopping", 120.0).scenes[0].start shouldBe mapOf("set/shopping" to 200.0)

        // and nothing changes for any other place, slider or scene
        listOf(-10.0, 5.0, 425.0, 430.0, 1e9, Double.NaN, Double.POSITIVE_INFINITY).forEach { value ->
            turn.with(0, "set/shopping", value) shouldBeSameInstanceAs turn
        }
        turn.with(0, "set/trip", 120.0) shouldBeSameInstanceAs turn
        turn.with(1, "set/shopping", 120.0) shouldBeSameInstanceAs turn
        turn.with(-1, "set/shopping", 120.0) shouldBeSameInstanceAs turn
    }

    @Test
    fun `a slider that starts between two stops goes to those around it`() = runTest {
        // given
        val slider = part("v1", "Slider", """"label":"A cap","most":"{c.3.2026-11}","value":{"path":"/set/cap"}""")
        val panel = part("p1", "Panel", """"title":"A cap",${children("x1", "v1")}""")
        val figure = part("x1", "Figures", """"items":[{"label":"It","value":"{set.cap}"}]""")
        val reply = answered(listOf("p1"), panel, figure, slider, set = """"cap":255""")
        val turn = emptyList<SavedTurn>().andAsked("Is 300 enough?", reply).single()

        // then
        turn.with(0, "set/cap", 250.0).scenes[0].data shouldBe mapOf("set/cap" to 250.0)
        turn.with(0, "set/cap", 260.0).scenes[0].data shouldBe mapOf("set/cap" to 260.0)
    }

    @Test
    fun `a choice shows one of its views alone`() = runTest {
        // given
        val turn = emptyList<SavedTurn>().andAsked("What did November go on?", replyAt("chat/two-views")).single()
        fun shown(turn: SavedTurn) = sceneOf(turn, listOf(turn)).first<Choice>().shown

        // then
        shown(turn.with(0, "view/what", 1.0)) shouldBe 1
        shown(turn.with(0, "view/what", 1.0).with(0, "view/what", 0.0)) shouldBe 0
        turn.with(0, "view/what", 2.0) shouldBeSameInstanceAs turn
        turn.with(0, "view/other", 1.0) shouldBeSameInstanceAs turn
    }
}
