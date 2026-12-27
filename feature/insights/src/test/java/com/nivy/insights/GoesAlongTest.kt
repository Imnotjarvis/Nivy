package com.nivy.insights

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.data.insights.AskedChat
import com.nivy.data.insights.AskedOverOthers
import com.nivy.data.insights.AskedQuestion
import com.nivy.data.insights.PanelKind
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.answer.sentences
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.answered
import com.nivy.insights.scene.asked
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.sampleChat
import com.nivy.insights.scene.surfacesOf
import com.nivy.insights.scene.totalsId
import com.nivy.insights.scene.writtenAgain
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test

/** What of a chat goes with its next question. */
class GoesAlongTest {
    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    private val chat: List<SavedTurn> = runBlocking { sampleChat(3) }
    private val totals = InsightsSample.Payload.totalsId()

    @Test
    fun `of an empty chat nothing goes`() {
        GoesAlong(emptyList(), totals).run {
            answered.shouldBeEmpty()
            overOthers.shouldBeEmpty()
            set.shouldBeEmpty()
            asking(asked("Is 300 enough?"), "{}", setOf(PanelKind.Bars)) shouldBe
                AskedChat("{}", setOf(PanelKind.Bars), AskedQuestion("Is 300 enough?"))
        }
    }

    @Test
    fun `each question over the same totals goes with where the sliders were then, and its answer as it was written`() {
        // given: the third's cap moved to 120, and a fourth asked with it
        val moved = chat.moved("shopping", 120.0)
        val cap = listOf(SavedSet("shopping", "Shopping a month", 120.0))
        val all = moved + chat[1].copy(askedAt = 4, question = "And then?", set = cap)

        // when
        val sent = GoesAlong(all, totals).asking(asked(null, all), "{}", emptySet())

        // then
        val surfaces = surfacesOf(all, totals)
        sent.asked shouldBe AskedQuestion(null)
        sent.before.map { it.asked } shouldBe
            SampleQuestions.take(3).map { AskedQuestion(it) } + AskedQuestion("And then?", cap)
        sent.before.map { it.reply } shouldBe surfaces.keys.map { writtenAgain(it, surfaces) }
        sent.overOthers.shouldBeEmpty()
    }

    @Test
    fun `where the sliders are is the last answer's alone`() {
        val cap = listOf(SavedSet("shopping", "Shopping a month", 200.0))
        GoesAlong(chat, totals).set shouldBe cap
        GoesAlong(chat + chat[0].copy(askedAt = 4), totals).set.shouldBeEmpty()
        slidersIn(chat) shouldBe cap
    }

    @Test
    fun `those over other totals go in the words of their answers, where the page has their sliders`() {
        // given: the third asked over other totals, its cap moved
        val other = chat[2].copy(totals = chat[2].totals?.copy(id = "another"), period = "October")
        val all = (chat.take(2) + other).moved("shopping", 120.0)
        val goesAlong = GoesAlong(all, totals)

        // then
        goesAlong.answered shouldBe all.take(2)
        goesAlong.overOthers shouldBe all.drop(2)
        val sent = goesAlong.asking(asked("And in October?", all), "{}", emptySet())
        sent.before.map { it.asked.question } shouldBe SampleQuestions.take(2)
        sent.overOthers shouldBe listOf(AskedOverOthers(SampleQuestions[2], "October", all[2].sentences))
        // over the other totals it's the other way round
        GoesAlong(all, "another").run { answered shouldBe all.drop(2) }
    }

    @Test
    fun `every number that goes has a dot, whichever format the app writes them in`() {
        // given: an amount, a share, a count worked out, the months the balance lasts and a number typed as Europe
        // does, over other totals; and a cap moved
        val sentence = "Of 1.200, {calc:c.1.avg*12} is {savedShare.2026-11}, {calcCount:1200/c.1.avg} times, " +
            "or 1,200 for {balance.monthsCovered} months"
        NumberDisplayFormat.entries.forEach { format ->
            AppNumberFormat.chosen = format
            val all = runBlocking {
                val reply = answered(emptyList(), sentence = sentence)
                val others = emptyList<SavedTurn>().andAsked("Is 1.200 enough?", reply)
                    .map { it.copy(askedAt = 0, totals = it.totals?.copy(id = "another")) }
                (others + chat).moved("shopping", 120.0)
            }

            // when
            val sent = GoesAlong(all, totals).asking(asked("And then?", all), "{}", emptySet())

            // then
            withClue("in $format") {
                sent.overOthers.single().sentences shouldBe listOf(
                    "Of 1.200, 9,000.00\u00A0EUR is 14.9%, 1.6 times, or 1,200 for 4.7 months",
                )
                sent.asked.set.map { it.amount } shouldBe listOf(120.0)
                sent.before.map { it.reply } shouldBe surfacesOf(chat, totals).let { surfaces ->
                    surfaces.keys.map { writtenAgain(it, surfaces) }
                }
            }
        }
    }

    @Test
    fun `only the chat's last 20 go, whichever totals they're over`() {
        // given: 22, those of every other place over other totals
        val other = chat[0].totals?.copy(id = "another")
        val many = List(22) { chat[0].copy(askedAt = it + 1L) }
        val mixed = many.mapIndexed { index, turn -> if (index % 2 == 0) turn.copy(totals = other) else turn }

        // then
        GoesAlong(many, totals).run {
            answered shouldBe many.takeLast(AskedChat.MostBefore)
            overOthers.shouldBeEmpty()
            asking(asked(null, many), "{}", emptySet()).before.size shouldBe 20
        }
        GoesAlong(mixed, totals).run {
            (answered + overOthers).sortedBy { it.askedAt } shouldBe mixed.takeLast(AskedChat.MostBefore)
            answered.size shouldBe 10
            asking(asked(null, mixed), "{}", emptySet()).overOthers.size shouldBe 10
        }
    }
}
