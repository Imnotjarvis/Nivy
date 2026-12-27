package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedTurn
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.insights.AccountCounts
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.MissingRates
import com.nivy.insights.answer.nivys
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.readPanels
import com.nivy.insights.scene.SampleQuestions
import com.nivy.insights.scene.andAsked
import com.nivy.insights.scene.moved
import com.nivy.insights.scene.replyAt
import com.nivy.insights.scene.sampleChat
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.UndoMessage
import com.nivy.wallet.ui.theme.components.PageFoot
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Insights' page on Dec 17, 2026, the last 12 months chosen: before anything is asked, waiting for
 * the answer to a question, unable to reach OpenRouter and with no answer this time, the question
 * back in its box in both, an answer two sentences in, one that broke off, the answer to a question with
 * Nivy's own panels, the salary split with its slider on the 40% asked and what's saved against it. Then
 * the chat: the sample's four questions from the first on, with what they cost; the fourth as it opens, asked
 * with the slider of the third at 120 EUR; a second question's answer as it's written; and a third that never
 * got one, under the first two. The message that the chat was cleared, over the box, and over the keyboard.
 *
 * Panels alone: those of the answers about spending and about the months, one of each other kind Nivy
 * draws; over the 13 months the last 12 touch, last December cut and March below zero, spending by category,
 * and December added up day by day; and the salary split's with its slider on today's 10%, on 25%, on its
 * top, 50%, and on 40% after November went over.
 *
 * And What's sent over the page, also with a chat that goes along, its last slider and a question asked over
 * November alone, with every account in the balance, amounts with no exchange rate and a budget with
 * accounts picked, and, over days chosen from Jul 10 with 6 full months tracked before December, with
 * the changes over the months and what November went over.
 *
 * In light and dark, in both color modes, drawn at twice the size of a dp on a phone as wide as a Pixel 6
 * Pro, as Settings is; what's longer than a phone in a frame as tall as it is; all above a navigation bar of
 * three buttons.
 */
@RunWith(TestParameterInjector::class)
class InsightsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot nothing asked yet`() = page(pageState())

    @Test
    fun `snapshot waiting for the answer to a question`() = page(
        pageState(InsightsShows.Answer(InsightsSample.asked(InsightsSample.Question), AnswerProgress.Waiting)),
    )

    @Test
    fun `snapshot OpenRouter out of reach`() = page(
        pageState(InsightsShows.Failed(InsightsFailure.Unreachable), question = InsightsSample.Question),
    )

    @Test
    fun `snapshot no answer this time`() = page(
        pageState(InsightsShows.Failed(InsightsFailure.NothingPassed), question = InsightsSample.Question),
    )

    @Test
    fun `snapshot an answer as it's written`() = page(
        pageState(InsightsShows.Answer(InsightsSample.answerSoFar(sentences = 2), AnswerProgress.Writing)),
    )

    @Test
    fun `snapshot an answer that broke off`() = page(
        pageState(
            shows = InsightsShows.Answer(InsightsSample.answerSoFar(sentences = 2), AnswerProgress.Stopped),
            question = InsightsSample.Question,
        ),
    )

    @Test
    fun `snapshot the answer to a question`() = page(
        pageState(InsightsShows.Answer(InsightsSample.Answer)),
        height = AnswerPage,
    )

    @Test
    fun `snapshot a chat of four questions`() = page(chatState(chat(4), cost = 0.003), height = ChatPage, scrolled = 0)

    @Test
    fun `snapshot a chat that goes on from a slider`() = page(chatState(chatFromSlider(), cost = 0.012))

    @Test
    fun `snapshot a second question under the first`() = page(
        pageState(
            shows = InsightsShows.Answer(
                InsightsSample.answerSoFar(sentences = 1).run { copy(askedAt = askedAt + 240_000) },
                AnswerProgress.Writing,
            ),
            before = chat(1),
            cost = 0.001,
        ),
        scrolled = 1_100,
    )

    @Test
    fun `snapshot a third question that got no answer`() = page(
        pageState(
            shows = InsightsShows.Failed(InsightsFailure.TimedOut),
            before = chat(2),
            question = SampleQuestions[2],
            cost = 0.002,
        ),
    )

    @Test
    fun `snapshot the chat cleared`() = page(pageState(), cleared = true)

    @Test
    fun `snapshot the chat cleared with the keyboard open`() = page(pageState(), cleared = true, keyboard = Keyboard)

    @Test
    fun `snapshot panels of the answer about spending`() = alone(height = SpendingPanels) {
        AnswerPanels(InsightsSample.SpendingAnswer.nivys, InsightsSample.Payload.currency, lentBy())
    }

    @Test
    fun `snapshot panels of the answer about the months`() = alone(height = MonthsPanels) {
        AnswerPanels(InsightsSample.MonthsAnswer.nivys, InsightsSample.Payload.currency, lentBy())
    }

    @Test
    fun `snapshot panels over 13 months`() = alone(height = YearPanels) {
        AnswerPanels(YearSample.Panels, YearSample.Payload.currency, lentBy())
    }

    @Test
    fun `snapshot the split's slider at today's share`() = splitSlider(share = 0.1, height = SliderAtToday)

    @Test
    fun `snapshot the split's slider at 25 percent`() = splitSlider(share = 0.25, height = SliderPanel)

    @Test
    fun `snapshot the split's slider at its top`() = splitSlider(share = 0.5, height = SliderPanel)

    @Test
    fun `snapshot the split's slider after a month over`() = splitSlider(
        share = 0.4,
        height = SliderAfterOver,
        payload = InsightsSample.Payload.copy(split = InsightsSample.SplitAfterOver),
    )

    @Test
    fun `snapshot what's sent`() = page(pageState(showingSent = true), height = WhatsSentPage)

    @Test
    fun `snapshot what's sent with a chat`() = page(
        chatState(
            // The second question was of November alone.
            chat(3).mapIndexed { i, turn ->
                if (i != 1) turn else turn.copy(totals = turn.totals?.copy(id = "another"), period = "November")
            },
            showingSent = true,
        ),
        height = ChatSentPage,
    )

    @Test
    fun `snapshot what's sent with amounts left out`() = page(
        pageState(showingSent = true, payload = LeftOut),
        height = LeftOutPage,
    )

    @Test
    fun `snapshot what's sent with six full months to compare`() = page(
        pageState(showingSent = true, payload = SixFullMonths, period = FromJuly10),
        height = SixFullMonthsPage,
    )

    // The page, [scrolled] so many pixels where it isn't at its last question; with the chat just [cleared], the
    // message that says so over it, as the app's root has it; and with its [keyboard] open.
    private fun page(
        state: InsightsState,
        height: Int = phoneAt2x().screenHeight,
        scrolled: Int = AtLastQuestion,
        cleared: Boolean = false,
        keyboard: Dp = 0.dp,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(height = NavigationBar, keyboard = keyboard) {
                NivyPreview(
                    theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                    timeProvider = FixedTime,
                ) {
                    val foot = remember { PageFoot() }
                    InsightsUi(
                        state = state,
                        lent = lentBy(),
                        onEvent = {},
                        foot = foot,
                        scroll = rememberScrollState(scrolled),
                    )
                    UndoMessage(
                        done = Undoable.ClearedChat.takeIf { cleared },
                        categories = persistentListOf(),
                        onUndo = {},
                        foot = foot,
                    )
                }
            }
        }
    }

    // The sample chat's first [turns], and its fourth asked with the third's slider moved to 120 EUR.
    private fun chat(turns: Int): List<SavedTurn> = runBlocking { sampleChat(turns) }.today()

    private fun chatFromSlider(): List<SavedTurn> = runBlocking {
        sampleChat(3).moved("shopping", 120.0).andAsked(SampleQuestions[3], replyAt("chat/4-a-trip-at-120"))
    }.today()

    // The salary split alone, as an answer about setting 40% aside has it over [payload], its slider on
    // the stop of [share], 16 dp under the frame's top, in a frame [height] pixels tall.
    private fun splitSlider(share: Double, height: Int, payload: InsightsPayload = InsightsSample.Payload) {
        val asked = listOf(panel("split", rate = 0.4))
        val panel = readPanels(asked, payload, InsightsSample.Question, offeredKinds(payload)).single()
        val split = checkNotNull(panel.split)
        val today = split.now.setAside.value / split.now.salary.value
        val stops = shareStops(asked = checkNotNull(panel.rate), today = today)
        alone(height) {
            Spacer(Modifier.height(16.dp))
            SplitSliderPanel(
                split = split,
                stops = stops,
                stop = stops.indexOf(share),
                currency = payload.currency,
                onStop = {},
            )
        }
    }

    // Panels alone, one under the other from the top of a frame [height] pixels tall.
    private fun alone(height: Int, panels: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = FixedTime,
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    panels()
                }
            }
        }
    }

    private companion object {
        // 1,510 dp: the page with the whole answer under the question, its panels too.
        const val AnswerPage = 3_020

        // The salary split's panel alone, 16 dp under the frame's top and 16 dp over the navigation
        // bar: 576 dp at today's share, with no row's amount now under it, 624 dp at another, and
        // 640 dp with what November went over under what's left too.
        const val SliderAtToday = 1_152
        const val SliderPanel = 1_248
        const val SliderAfterOver = 1_280

        // 3,500 dp: the page with all four of the sample's questions, from the first on.
        const val ChatPage = 7_000

        // The panels of the answer about spending, and of the one about the months, 16 dp over the navigation bar.
        const val SpendingPanels = 3_424
        const val MonthsPanels = 4_008

        // 2,754 dp: the panels over 13 months, by category and day by day, 16 dp over the navigation bar.
        const val YearPanels = 5_508

        // 3,097 dp: the page with all of What's sent over it.
        const val WhatsSentPage = 6_194

        // 3,526 dp: the same with a chat that goes along.
        const val ChatSentPage = 7_052

        // 3,144 dp: the same with its lines on what's left out.
        const val LeftOutPage = 6_288

        // 3,479 dp: the same with the changes over the months and what November went over.
        const val SixFullMonthsPage = 6_958

        val NavigationBar = 48.dp
        val Keyboard = 300.dp

        val FixedTime = FixedTimeProvider(InsightsSample.Now)

        // Every account in the balance, 3 amounts in yen with no exchange rate in November, and the
        // Groceries budget set to some accounts.
        val LeftOut = InsightsSample.Payload.copy(
            accounts = AccountCounts(inBalance = 4, all = 4),
            missingRates = MissingRates(currencies = listOf("JPY"), leftOut = 3, buckets = listOf("2026-11")),
            budgets = InsightsSample.Payload.budgets?.let { budgets ->
                budgets.copy(items = budgets.items.map { it.copy(everyAccount = it.id != "budget.1") })
            },
        )

        // The sample's totals, over days chosen from Jul 10 to today, tracked since March, November
        // over its spending money: the changes over the 6 full months before December go too.
        val SixFullMonths = InsightsSample.Payload.copy(
            shifts = InsightsSample.SixFullMonths,
            split = InsightsSample.SplitAfterOver,
        )
        val FromJuly10 = TimePeriod(
            fromToRange = FromToTimeRange(
                from = LocalDateTime.of(2026, 7, 10, 0, 0).toInstant(ZoneOffset.UTC),
                to = InsightsSample.Now.toInstant(ZoneOffset.UTC),
            ),
        )
    }
}
