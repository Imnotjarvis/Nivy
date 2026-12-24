package com.nivy.insights

import androidx.compose.runtime.Composable
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.usecase.insights.MonthsOver
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.insights.scene.totalsId
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.YearMonth

/** What What's sent says of the months it counts, and of the chat that goes with the next question. */
class WhatsSentTest : PageTapTest() {
    private val chat: List<SavedTurn> = runBlocking { sampleChat(3) }

    @Test
    fun `one month that went over is named, and several from the first to the last`() {
        // given
        val november = YearMonth.of(2026, 11)
        val one = MonthsOver(amount = 100.0, first = november, last = november, name = "November")
        val several = one.copy(first = YearMonth.of(2026, 6), name = "June to November")

        // then
        inWords { overTitle(one) } shouldBe "Over in November"
        inWords { overTitle(several) } shouldBe "Over from June to November"
    }

    @Test
    fun `without a chat nothing is said of one`() {
        groups(emptyList()).shouldBeEmpty()
    }

    @Test
    fun `the earlier questions that go with the next are listed, oldest first, then where the sliders are`() {
        groups(chat.moved("shopping", 120.0)) shouldContainExactly listOf(
            SentGroup(
                title = "This chat",
                lines = listOf(WithAnswers),
                rows = SampleQuestions.take(3).map { SentRow(it, "Last 12 months", wraps = true) },
            ),
            SentGroup(
                title = "Sliders",
                lines = listOf("Where they are in the last answer"),
                rows = listOf(SentRow("Shopping a month", "120.00\u00A0EUR", wraps = true)),
            ),
        )
    }

    @Test
    fun `a question says where the sliders were that went with it, and an overview what it is`() {
        // given
        val asked = runBlocking {
            chat.moved("shopping", 120.0)
                .andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
                .andAsked(null, replyAt("chat/2-why-more"))
        }

        // then
        val questions = groups(asked).first()
        questions.rows[3] shouldBe
            SentRow(SampleQuestions[3], "Last 12 months", "Shopping a month at 120.00\u00A0EUR", wraps = true)
        questions.rows[4].title shouldBe "Overview"
    }

    @Test
    fun `those over other totals are among the rest in their order, marked, and the sheet says how they go`() {
        // given: the second question was of November alone
        val other = chat[1].copy(totals = chat[1].totals?.copy(id = "another"), period = "November")
        val mixed = listOf(chat[0], other, chat[2])

        // then
        val questions = groups(mixed).first()
        questions.lines shouldContainExactly
            listOf(WithAnswers, "Over other totals, only the words of the answer go")
        questions.rows.map { Triple(it.title, it.value, it.note) } shouldContainExactly listOf(
            Triple(SampleQuestions[0], "Last 12 months", null),
            Triple(SampleQuestions[1], "November", "Over other totals"),
            Triple(SampleQuestions[2], "Last 12 months", null),
        )
    }

    @Test
    fun `of a long chat only the questions that do go are listed`() {
        val many = List(22) { chat[0].copy(askedAt = it + 1L, question = "Question ${'a' + it}") }
        groups(many).single().rows.map { it.title } shouldContainExactly many.drop(2).map { it.question }
    }

    @Test
    fun `the sheet has the chat before the period's groups, and nothing of a question whose answer broke off`() {
        // given
        val broken = chatState(chat, AnswerProgress.Stopped)

        // when
        tapThrough {
            NivyPreview(timeProvider = Time) {
                InsightsUi(broken.copy(showingSent = true), lent = lentBy(), onEvent = {})
            }
        }

        // then: once on the page, and once more on the sheet for the two that go
        SampleQuestions.take(3).map { question -> words.count { it == question } } shouldContainExactly listOf(2, 2, 1)
        words shouldContain WithAnswers
        (words.indexOf(WithAnswers) < words.indexOf("Spending by month")) shouldBe true
        words.count { it == "Sliders" } shouldBe 0
    }

    // The groups on a [chat] that What's sent has, for the sample's totals.
    private fun groups(chat: List<SavedTurn>): List<SentGroup> {
        var groups = emptyList<SentGroup>()
        inWords {
            groups = chatGroups(GoesAlong(chat, InsightsSample.Payload.totalsId()))
            ""
        }
        return groups
    }

    private fun inWords(text: @Composable () -> String): String =
        wordsOn(Time, paparazzi.context, text)

    private companion object {
        const val WithAnswers = "Earlier questions go too, each with its answer"
        val Time = FixedTimeProvider(InsightsSample.Now)
    }
}
