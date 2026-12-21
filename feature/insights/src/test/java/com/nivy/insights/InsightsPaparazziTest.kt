package com.nivy.insights

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.InsightsSettings
import com.nivy.domain.usecase.insights.AccountCounts
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.MissingRates
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneOffset

/**
 * Insights' page on Dec 17, 2026, the last 12 months chosen: before anything is asked, waiting for
 * the answer, unable to reach OpenRouter, the answer to a question with its panels, the salary split
 * with 40% set aside and what's saved against it, the answer to a question about spending with a
 * panel of each other kind (spending month by month, July cut and December running, rows of what
 * changed, shares of November's spending, tiles with lines over whole months, the budgets in
 * November and a finding on its own), also in the largest text, and What's sent over the page,
 * also with every account in the balance, amounts with no exchange rate and a budget with accounts
 * picked, and, over days chosen from Jul 10 with 6 full months tracked before December, with the
 * changes over the months, in light and dark, in both color modes. Drawn at twice the size of a dp
 * on a phone as wide as a Pixel 6 Pro, as Settings is, the answers and What's sent each in a frame
 * as tall as they are, all above a navigation bar of three buttons.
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
            question = Question,
            shows = InsightsShows.Waiting(InsightsSettings.shortName(InsightsSettings.DefaultModel)),
        ),
    )

    @Test
    fun `snapshot OpenRouter out of reach`() = page(state(shows = InsightsShows.Failed(InsightsFailure.Unreachable)))

    @Test
    fun `snapshot the answer to a question`() = page(
        state(shows = InsightsShows.Answer(InsightsSample.Answer)),
        height = AnswerPage,
    )

    @Test
    fun `snapshot the answer to a question about spending`() = page(
        state(shows = InsightsShows.Answer(InsightsSample.SpendingAnswer)),
        height = SpendingPage,
    )

    @Test
    fun `snapshot the answer to a question about spending in the largest text`() = page(
        state(shows = InsightsShows.Answer(InsightsSample.SpendingAnswer)),
        height = LargestTextPage,
        fontScale = LargestText,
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

    private fun page(state: InsightsState, height: Int = Phone.screenHeight, fontScale: Float = 1f) {
        paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(screenHeight = height, fontScale = fontScale))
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

    @Composable
    private fun BoxWithConstraintsScope.Insights(state: InsightsState) {
        InsightsUi(state = state, onEvent = {}, bottomInset = NavigationBar)
    }

    private fun state(
        question: String = "",
        shows: InsightsShows = InsightsShows.NothingAsked,
        showingSent: Boolean = false,
        payload: InsightsPayload = InsightsSample.Payload,
        period: TimePeriod = InsightsViewModel.DefaultPeriod,
    ) = InsightsState(
        period = period,
        payload = payload,
        question = question,
        shows = shows,
        model = InsightsSettings.DefaultModel,
        choosePeriod = null,
        showingSent = showingSent,
    )

    private companion object {
        // A Pixel 6 Pro's screen, 411 by 891 dp, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 1,622.5 dp: the page with the whole answer under the question, its panels too.
        const val AnswerPage = 3_245

        // 2,395.5 dp: the page with the whole answer about spending.
        const val SpendingPage = 4_791

        // 4,559 dp: the same in the largest text.
        const val LargestTextPage = 9_118

        // The largest text the phone's settings offer, twice the size.
        const val LargestText = 2f

        // 2,996 dp: the page with all of What's sent over it.
        const val WhatsSentPage = 5_992

        // 3,040 dp: the same with its lines on what's left out.
        const val LeftOutPage = 6_080

        // 3,333 dp: the same with the changes over the months.
        const val SixFullMonthsPage = 6_666

        val NavigationBar = 48.dp

        const val Question = "What if I set aside 40% of my salary?"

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

        // The sample's totals, over days chosen from Jul 10 to today, tracked since March: the changes
        // over the 6 full months before December go too.
        val SixFullMonths = InsightsSample.Payload.copy(shifts = InsightsSample.SixFullMonths)
        val FromJuly10 = TimePeriod(
            fromToRange = FromToTimeRange(
                from = LocalDateTime.of(2026, 7, 10, 0, 0).toInstant(ZoneOffset.UTC),
                to = InsightsSample.Now.toInstant(ZoneOffset.UTC),
            ),
        )
    }
}
