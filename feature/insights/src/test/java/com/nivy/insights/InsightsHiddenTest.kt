package com.nivy.insights

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.AnswerRole
import com.nivy.data.insights.SavedPanel
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.answer.item
import com.nivy.insights.answer.nivys
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.readPanels
import com.nivy.insights.answer.replyOf
import com.nivy.insights.answer.sentence
import com.nivy.insights.answer.turnOf
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import org.junit.Test

/**
 * Insights' page while the app hides amounts: none of an answer's can be read, in its words or in a panel
 * of any kind the model fills, nor on What's sent, and an answer asked meanwhile is kept with all of them.
 */
class InsightsHiddenTest : HiddenAmountsTest() {
    @Test
    fun `an answer kept from before hides its amounts in its words and its panels`() {
        // the slider's split, and progress
        leftOf(InsightsSample.Answer) shouldBe emptySet()
        said shouldContain "Setting aside ****\u00A0EUR leaves ****\u00A0EUR of spending money a month"
        // what's left is below zero at the 40% asked
        said shouldContainAll listOf("****\u00A0EUR", "-****\u00A0EUR", "40% set aside")

        leftOf(InsightsSample.SpendingAnswer) shouldBe emptySet()
        said shouldContain "Spending was highest in November, at ****\u00A0EUR"

        leftOf(InsightsSample.MonthsAnswer) shouldBe emptySet()
        said shouldContain "avg ****\u00A0EUR"
    }

    @Test
    fun `a panel of every kind the model fills hides its amounts, also the ones past those a page draws`() {
        listOf(InsightsSample.Answer, InsightsSample.SpendingAnswer, InsightsSample.MonthsAnswer).forEach { answer ->
            amountsLeftOn { Alone(answer.nivys) } shouldBe emptySet()
        }
    }

    @Test
    fun `the split without a share asked, and a finding with a title, hide theirs`() {
        // given: November went over, and what's left is less for it
        val afterOver = InsightsSample.Payload.copy(split = InsightsSample.SplitAfterOver)
        val panels = read(
            panel("split", title = "{split.salary} split", finding = "Bills take {split.bills}"),
            panel("finding", title = "{2026-11} at {spending.2026-11}", finding = "Up {savedShare.2026-11}"),
            payload = afterOver,
        )

        // when
        val left = amountsLeftOn { Alone(panels) }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "****\u00A0EUR split",
            "Bills take ****\u00A0EUR",
            "Counting ****\u00A0EUR over in\u00A0Nov",
            "November at ****\u00A0EUR",
        )
    }

    @Test
    fun `bars leave the line under their labels empty, and shares stay under theirs`() {
        // given
        val spent = listOf(item("Rent", "{c.1.2026-11}"), item("Shopping", "{c.3.2026-11}"))
        val saved = listOf(item("October", "{savedShare.2026-10}"), item("November", "{savedShare.2026-11}"))

        // then
        amountsLeftOn {
            Alone(read(panel("bars", title = "{2026-11}", finding = "Rent took {c.1.2026-11}", items = spent)))
        } shouldBe emptySet()
        said shouldContainAll listOf("Rent", "Shopping", "", "Rent took ****\u00A0EUR")
        said shouldNotContain "****\u00A0EUR"

        amountsLeftOn {
            Alone(read(panel("bars", title = "Saved", finding = "{2026-11} saved less", items = saved)))
        } shouldBe emptySet()
        said shouldContainAll listOf("October", "27.9%", "November", "14.9%")
    }

    @Test
    fun `the answers here have a panel of every kind the model fills`() {
        val answers = listOf(InsightsSample.Answer, InsightsSample.SpendingAnswer, InsightsSample.MonthsAnswer)
        answers.flatMap { it.nivys }.map { it.kind }.toSet() shouldBe ModelsKinds.map { it.key }.toSet()
    }

    @Test
    fun `an answer still being written hides its amounts`() {
        val soFar = InsightsSample.answerSoFar(sentences = 3)
        amountsLeftOn { Page(InsightsShows.Answer(soFar, AnswerProgress.Writing)) } shouldBe emptySet()
        said shouldContain "Groceries and shopping take ****\u00A0EUR a month on average"
    }

    @Test
    fun `an answer read while amounts are hidden has them all once they show`() {
        // given
        val shown = InsightsSample.SpendingAnswer
        AmountPrivacy.hidden = true

        // when
        val read = InsightsSample.SpendingAnswer
        tapThrough({ AmountPrivacy.hidden = false }) { Page(InsightsShows.Answer(read)) }

        // then
        read shouldBe shown
        said shouldContainAll listOf(
            "Spending was highest in November, at 2,042.66\u00A0EUR",
            "Fixed spending stayed at 810.00\u00A0EUR",
            "425.00\u00A0EUR",
        )
    }

    @Test
    fun `a question hides its amounts over its answer, also where that repeats them, and not as it's typed`() {
        // given: the page writes 5,450.00 itself, and the model the rest
        val answer = turnOf(
            replyOf(
                sentences = listOf(
                    sentence("Saving 5,000 takes {calcCount:5000/saved.avg} months", AnswerRole.Answer),
                    sentence("A 5k EUR goal leaves {calc:balance.now-3000}"),
                ),
                panels = listOf(panel("finding", finding = "5,000 is {calcPct:5000/income.total} of your income")),
            ),
            question = "How long until I've saved 5,000 EUR, 40% of it by March, and spent 3,000?",
        ).shouldNotBeNull()

        // when
        val left = amountsLeftOn { Page(InsightsShows.Answer(answer), question = "And 4,000 EUR?") }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "How long until I've saved **** EUR, 40% of it by March, and spent ****?",
            "Saving **** takes 7.9 months",
            "A **** EUR goal leaves ****\u00A0EUR",
            "**** is 36.1% of your income",
        )
        words shouldContain "And 4,000 EUR?"
    }

    @Test
    fun `a chat hides what was typed in it, where its sliders were and what it cost, and so does What's sent`() {
        // given: a cap of 200 moved to 120, then a trip of 1,200 asked about
        val chat = runBlocking {
            sampleChat(3).moved("shopping", 120.0).andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
        }

        // when
        val left = amountsLeftOn { Chat(chat, cost = 0.003) }

        // then
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "What if I keep shopping at **** a month?",
            "And with a **** trip in March?",
            "Last 12 months, shopping a month at ****\u00A0EUR",
            "This chat\n****\u00A0USD",
        )

        // and so does what's sent of it
        amountsLeftOn { Chat(chat, showingSent = true) } shouldBe emptySet()
        said shouldContainAll listOf(
            SentAsTheyAre,
            "What if I keep shopping at **** a month?",
            "Shopping a month at ****\u00A0EUR",
        )
    }

    @Test
    fun `what's sent hides its amounts and says they're sent as they are`() {
        // given
        val payload = InsightsSample.Payload.copy(
            shifts = InsightsSample.SixFullMonths,
            split = InsightsSample.SplitAfterOver,
        )

        // then
        amountsLeftOn { Page(sent = payload) } shouldBe emptySet()
        said shouldContainAll listOf(SentAsTheyAre, "****\u00A0EUR", "41.2%", "Nov 28, Shopping")
    }

    @Test
    fun `what's sent says nothing of hidden amounts while they show`() {
        tapThrough { Page(sent = InsightsSample.Payload) }
        said shouldNotContain SentAsTheyAre
        said shouldContain "8,450.00\u00A0EUR"
    }

    // The amounts that can still be read on the page with [answer].
    private fun leftOf(answer: SavedTurn): Set<String> = amountsLeftOn { Page(InsightsShows.Answer(answer)) }

    @Composable
    private fun Page(
        shows: InsightsShows = InsightsShows.NothingAsked,
        question: String = "",
        sent: InsightsPayload? = null,
    ) = NivyPreview(timeProvider = Time) {
        InsightsUi(
            state = pageState(
                shows = shows,
                question = question,
                payload = sent ?: InsightsSample.Payload,
                showingSent = sent != null,
            ),
            lent = lentBy(),
            onEvent = {},
        )
    }

    @Composable
    private fun Chat(chat: List<SavedTurn>, cost: Double? = null, showingSent: Boolean = false) =
        NivyPreview(timeProvider = Time) {
            InsightsUi(chatState(chat, cost = cost, showingSent = showingSent), lent = lentBy(), onEvent = {})
        }

    // The panels a model writes, [json], as an answer over [payload] keeps them.
    private fun read(vararg json: JsonObject, payload: InsightsPayload = InsightsSample.Payload): List<SavedPanel> {
        val panels = readPanels(json.toList(), payload, question = null, offeredKinds(payload))
        panels.size shouldBe json.size
        return panels
    }

    // The [panels] of an answer one under the other, without the rest of the page, which hides what's in their
    // words before it draws them.
    @Composable
    private fun Alone(panels: List<SavedPanel>) = NivyPreview(timeProvider = Time) {
        val currency = InsightsSample.Payload.currency
        val shown = panels.map { panel ->
            if (AmountPrivacy.hidden) panel.reworded { it.amountsHidden(currency) } else panel
        }
        Column { AnswerPanels(shown, currency, lentBy()) }
    }

    private companion object {
        const val SentAsTheyAre = "Amounts are hidden here, and sent as they are"
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}
