package com.nivy.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.data.insights.SavedAnswer
import com.nivy.domain.usecase.insights.AccountCounts
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.MissingRates
import com.nivy.insights.answer.answerWith
import com.nivy.insights.answer.offeredKinds
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.readPanels
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Insights' page on Dec 17, 2026, the last 12 months chosen: before anything is asked, waiting for
 * the answer to a question, unable to reach OpenRouter and with no answer this time, the question
 * back in its box in both, an answer two sentences in, one that broke off, a second question's answer
 * as it's written under the first one's, the answer to a question with its panels, the salary split
 * with its slider on the 40% asked and what's saved against it, the answer to a question about
 * spending with a panel of each other kind (spending month by month, July cut and December running,
 * rows of what changed, shares of November's spending, tiles with lines over whole months, the
 * budgets in November and a finding on its own), the answer to a question about the months with a
 * panel of each kind drawn over them (income beside spending, what was saved, the share of it, fixed
 * and flexible spending, groceries against their budget, and income and spending added up), panels
 * alone (over the 13 months the last 12 touch, last December cut and March below zero, spending by
 * category, and December added up day by day), the salary split's panel alone with its slider on
 * today's 10%, on 25% and on its top, 50%, and on 40% after November went over, and What's sent over
 * the page, also with every account in the balance, amounts with no exchange rate and a budget with
 * accounts picked, and, over days chosen from Jul 10 with 6 full months tracked before December, with
 * the changes over the months and what November went over, in light and dark, in both color modes.
 * Drawn at twice the size of a dp on a phone as wide as a Pixel 6 Pro, as Settings is, the answers,
 * the panels alone and What's sent each in a frame as tall as they are, all above a navigation bar of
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
    fun `snapshot nothing asked yet`() = page(state())

    @Test
    fun `snapshot waiting for the answer to a question`() = page(
        state(
            shows = InsightsShows.Answer(
                InsightsSample.Answer.copy(lines = emptyList(), panels = emptyList()),
                AnswerProgress.Waiting,
            ),
        ),
    )

    @Test
    fun `snapshot OpenRouter out of reach`() = page(
        state(question = InsightsSample.Question, shows = InsightsShows.Failed(InsightsFailure.Unreachable)),
    )

    @Test
    fun `snapshot no answer this time`() = page(
        state(question = InsightsSample.Question, shows = InsightsShows.Failed(InsightsFailure.NothingPassed)),
    )

    @Test
    fun `snapshot an answer as it's written`() = page(
        state(
            shows = InsightsShows.Answer(
                InsightsSample.Answer.copy(lines = InsightsSample.Answer.lines.take(2), panels = emptyList()),
                AnswerProgress.Writing,
            ),
        ),
    )

    @Test
    fun `snapshot an answer that broke off`() = page(
        state(
            question = InsightsSample.Question,
            shows = InsightsShows.Answer(
                InsightsSample.Answer.copy(lines = InsightsSample.Answer.lines.take(2), panels = emptyList()),
                AnswerProgress.Stopped,
            ),
        ),
    )

    @Test
    fun `snapshot the answer to a question`() = page(
        state(shows = InsightsShows.Answer(InsightsSample.Answer)),
        height = AnswerPage,
    )

    @Test
    fun `snapshot a second question under the first`() = page(
        state(
            before = listOf(InsightsSample.SpendingAnswer.copy(panels = emptyList())),
            shows = InsightsShows.Answer(
                InsightsSample.Answer.copy(
                    lines = InsightsSample.Answer.lines.take(1),
                    panels = emptyList(),
                    askedAt = InsightsSample.Answer.askedAt + 240_000,
                ),
                AnswerProgress.Writing,
            ),
        ),
    )

    @Test
    fun `snapshot the answer to a question about spending`() = page(
        state(shows = InsightsShows.Answer(InsightsSample.SpendingAnswer)),
        height = SpendingPage,
    )

    @Test
    fun `snapshot the answer to a question about the months`() = page(
        state(shows = InsightsShows.Answer(InsightsSample.MonthsAnswer)),
        height = MonthsPage,
    )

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
    fun `snapshot what's sent`() = page(state(showingSent = true), height = WhatsSentPage)

    @Test
    fun `snapshot what's sent with amounts left out`() = page(
        state(showingSent = true, payload = LeftOut),
        height = LeftOutPage,
    )

    @Test
    fun `snapshot what's sent with six full months to compare`() = page(
        state(showingSent = true, payload = SixFullMonths, period = FromJuly10),
        height = SixFullMonthsPage,
    )

    private fun page(state: InsightsState, height: Int = phoneAt2x().screenHeight) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(height = NavigationBar) {
                NivyPreview(
                    theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                    timeProvider = FixedTime,
                ) {
                    Insights(state)
                }
            }
        }
    }

    // The salary split alone, as an answer about setting 40% aside has it over [payload], its slider on
    // the stop of [share], 16 dp under the frame's top, in a frame [height] pixels tall.
    private fun splitSlider(share: Double, height: Int, payload: InsightsPayload = InsightsSample.Payload) {
        val answer = answerWith(panel("split", rate = 0.4))
        val panel = readPanels(answer, payload, InsightsSample.Question, offeredKinds(payload)).single()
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

    @Composable
    private fun BoxWithConstraintsScope.Insights(state: InsightsState) {
        InsightsUi(state = state, lent = lentBy(), onEvent = {}, bottomInset = NavigationBar)
    }

    private fun state(
        question: String = "",
        before: List<SavedAnswer> = emptyList(),
        shows: InsightsShows = InsightsShows.NothingAsked,
        showingSent: Boolean = false,
        payload: InsightsPayload = InsightsSample.Payload,
        period: TimePeriod = InsightsViewModel.DefaultPeriod,
    ) = InsightsState(
        period = period,
        payload = payload,
        question = question,
        before = before,
        shows = shows,
        model = InsightsSettings.DefaultModel,
        choosePeriod = null,
        showingSent = showingSent,
    )

    private companion object {
        // 1,510 dp: the page with the whole answer under the question, its panels too.
        const val AnswerPage = 3_020

        // The salary split's panel alone, 16 dp under the frame's top and 16 dp over the navigation
        // bar: 576 dp at today's share, with no row's amount now under it, 624 dp at another, and
        // 640 dp with what November went over under what's left too.
        const val SliderAtToday = 1_152
        const val SliderPanel = 1_248
        const val SliderAfterOver = 1_280

        // 2,338 dp: the page with the whole answer about spending.
        const val SpendingPage = 4_676

        // 2,570 dp: the page with the whole answer about the months.
        const val MonthsPage = 5_140

        // 2,754 dp: the panels over 13 months, by category and day by day, 16 dp over the navigation bar.
        const val YearPanels = 5_508

        // 3,097 dp: the page with all of What's sent over it.
        const val WhatsSentPage = 6_194

        // 3,144 dp: the same with its lines on what's left out.
        const val LeftOutPage = 6_288

        // 3,479 dp: the same with the changes over the months and what November went over.
        const val SixFullMonthsPage = 6_958

        val NavigationBar = 48.dp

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
