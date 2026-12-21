package com.nivy.budgets.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.SampleRange
import com.nivy.budgets.SampleSplit
import com.nivy.budgets.SampleToday
import com.nivy.budgets.SummerAwayRange
import com.nivy.budgets.range.BudgetRange
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.budgets.sampleRange
import com.nivy.data.insights.PanelKind
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth

/**
 * The panels the Budgets tab lends Insights' answers, under each other as an answer has them, each
 * drawn from what it keeps: the sample's June to November, on November 15th; then, five days after they
 * were asked for, the same months after a summer away, over the salary and with nothing left not spent,
 * November behind its pace with something charged later, and ten years of a salary taken from the
 * income. In light and dark, in both color modes. Drawn at twice the size of a dp on a phone as wide as
 * a Pixel 6 Pro, in a frame as tall as they are, above a navigation bar of three buttons.
 */
@RunWith(TestParameterInjector::class)
class BudgetsScreenPanelsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the panels Budgets lends an answer`() = panels(
        lent(SampleRange, PanelKind.BucketsHeld, PanelKind.SalaryBars, PanelKind.SpendingLeft),
        height = Panels,
    )

    @Test
    fun `snapshot the panels Budgets lends in their other states, read on a later day`() = panels(
        lent(
            SummerAwayRange,
            PanelKind.BucketsHeld,
            PanelKind.SalaryBars,
            PanelKind.SpendingLeft,
            split = ChargedLater,
        ) + lent(TenYears, PanelKind.SalaryBars, fromIncome = true),
        height = OtherStates,
        on = November20,
    )

    // The panels of these [kinds], drawn from what an answer to a question asked on November 15th keeps
    // of them, with these figures: [range]'s over the months and [split]'s in November, the salary a
    // fixed one or, [fromIncome], each month's income.
    private fun lent(
        range: BudgetRange,
        vararg kinds: PanelKind,
        split: MonthSplit = SampleSplit,
        fromIncome: Boolean = false,
    ): List<@Composable () -> Unit> {
        val screen = BudgetsScreenPanels(
            budgetRangeUseCase = mockk<BudgetRangeUseCase> {
                coEvery { firstMonth(any()) } returns YearMonth.from(range.parts.first().first)
                coEvery { wholeMonths(any(), any(), any(), any(), any(), any()) } returns range
            },
            monthSplitUseCase = mockk<MonthSplitUseCase> {
                coEvery { split(any(), any(), any(), any(), any(), any()) } returns split
            },
            transactionRepository = mockk<TransactionRepository> {
                coEvery { findAllBetween(any(), any()) } returns emptyList()
            },
            accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns emptyList() },
            categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
            appPreferences = mockk<AppPreferences> {
                coEvery { salary() } returns 2_000.0
                coEvery { salaryFromIncome() } returns fromIncome
            },
            timeProvider = SampleToday,
            timeConverter = TestTimeConverter(),
        )
        val asked = PanelsAsked(
            days = range.parts.first().first..SampleToday.localDateNow(),
            startDayOfMonth = 1,
            currency = "EUR",
        )
        return runBlocking {
            val ready = screen.ready(asked).associateBy { it.kind }
            kinds.map { kind ->
                val kept = checkNotNull(ready.getValue(kind).data(PanelInput()))
                checkNotNull(screen.panels.first { it.kind == kind }.drawing(kept))
            }
        }
    }

    // [drawn] under each other, 16 dp apart, as they read [on] a day, in a frame [height] pixels tall.
    private fun panels(drawn: List<@Composable () -> Unit>, height: Int, on: FixedTimeProvider = SampleToday) {
        paparazzi.unsafeUpdateConfig(deviceConfig = Phone.copy(screenHeight = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = on,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(top = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    drawn.forEach { panel -> panel() }
                }
            }
        }
    }

    private companion object {
        /** November 20, 2026, noon, in UTC: five days after the sample's. */
        val November20 = FixedTimeProvider(LocalDateTime.of(2026, 11, 20, 12, 0))

        // 150 charged on the 20th and 100 on the 25th, bought by card already.
        val ChargedLater = SampleSplit.copy(
            chargedLaterByDay = List(15) { day -> mapOf(4 to 150.0, 9 to 100.0)[day] ?: 0.0 }.toImmutableList(),
        )

        // January 2017 to November 2026, a year a bar, with an income and a transfer into investments
        // left out of the statistics.
        val TenYears = sampleRange(LocalDate.of(2017, 1, 1), LocalDate.of(2026, 11, 30))
            .copy(leftOut = LeftOut(income = 10_000.0, invested = 500.0))

        // A Pixel 6 Pro's screen, 411 dp wide, at 2 pixels a dp.
        val Phone = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 1_782,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )

        // 1,576.5 dp: the three panels, 16 dp under the frame's top and 16 dp over the navigation bar.
        const val Panels = 3_153

        // 2,246 dp: the three in their other states, and the salary's over years.
        const val OtherStates = 4_492
    }
}
