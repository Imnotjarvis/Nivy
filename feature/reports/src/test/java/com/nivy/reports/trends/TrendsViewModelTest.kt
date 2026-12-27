package com.nivy.reports.trends

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withCompositionLocals
import com.nivy.data.model.SimulationId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.domain.usecase.simulator.SimulationSummaries
import com.nivy.domain.usecase.simulator.SimulationSummary
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import com.nivy.navigation.SimulatorScreen
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.ui.LocalOutsideChanges
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.simulator.Pressure
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.YearMonth
import java.util.UUID

class TrendsViewModelTest {
    // The ranges asked for, in order.
    private val asked = mutableListOf<TrendsRange>()

    private var base = Eur
    private var pricesDownloaded = false
    private val consumerPrices = mockk<ConsumerPricesRepository> { coEvery { syncIfDue() } returns false }

    private val nav = Navigation().apply { navigateTo(MainScreen) }

    private val viewModel = TrendsViewModel(
        trendsUseCase = mockk<TrendsUseCase> {
            coEvery { trends(any(), any(), any()) } answers {
                val range = firstArg<TrendsRange>()
                asked += range
                // Marked, when computed with the prices downloaded.
                val marked = Adjusted.takeIf { pricesDownloaded }
                detail(range, months = range.months ?: 1).copy(adjustedNetWorth = marked)
            }
        },
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } answers { base } },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } returns 1 },
        consumerPricesRepository = consumerPrices,
        simulationSummaries = mockk<SimulationSummaries> { coEvery { summaries() } returns listOf(FirstCar) },
        nav = nav,
    )

    @Test
    fun `a year of trends at first, the current month marked`() {
        viewModel.runTest {
            range shouldBe TrendsRange.Year
            detail?.months?.size shouldBe 12
            selectedIndex shouldBe 11
            baseCurrency shouldBe "EUR"
        }
    }

    @Test
    fun `the saved simulations are read with the trends`() {
        viewModel.runTest {
            simulations shouldBe listOf(FirstCar)
        }
    }

    @Test
    fun `another range loads its months, and marks the current one again`() {
        viewModel.runTest(
            events = listOf(TrendsEvent.SelectMonth(3), TrendsEvent.SelectRange(TrendsRange.ThreeMonths)),
        ) {
            range shouldBe TrendsRange.ThreeMonths
            detail?.months?.size shouldBe 3
            detail?.range shouldBe TrendsRange.ThreeMonths
            selectedIndex shouldBe 2
            asked.last() shouldBe TrendsRange.ThreeMonths
        }
    }

    @Test
    fun `a month picked on a chart is marked on all of them`() {
        viewModel.runTest(events = listOf(TrendsEvent.SelectMonth(4))) {
            selectedIndex shouldBe 4
        }
    }

    @Test
    fun `back from a page opened from the tab, the month picked is still marked`() {
        viewModel.runTest(events = listOf(TrendsEvent.SelectMonth(4))) {
            selectedIndex shouldBe 4
            // The tab goes as the page opens over it.
            nav.navigateTo(SimulatorScreen())
        }

        // when
        nav.back()

        // then
        viewModel.runTest { selectedIndex shouldBe 4 }
    }

    @Test
    fun `after another tab, the current month is marked again`() {
        // when: the tab goes, with the main screen still there
        viewModel.runTest(events = listOf(TrendsEvent.SelectMonth(4))) { selectedIndex shouldBe 4 }

        // then
        viewModel.runTest { selectedIndex shouldBe 11 }
    }

    @Test
    fun `the month picked stays as Undo loads the trends again`() {
        var undone by mutableIntStateOf(0)
        runComposeTest(
            present = { withCompositionLocals(LocalOutsideChanges provides undone) { viewModel.uiState() } },
            // when
            actions = {
                viewModel.onEvent(TrendsEvent.SelectMonth(4))
                undone++
            },
        ) {
            // then
            selectedIndex shouldBe 4
        }
        asked shouldBe listOf(TrendsRange.Year, TrendsRange.Year)
    }

    @Test
    fun `newer prices, once downloaded, load the trends again`() {
        // given
        coEvery { consumerPrices.syncIfDue() } answers {
            pricesDownloaded = true
            true
        }

        // then
        viewModel.runTest {
            detail?.adjustedNetWorth shouldBe Adjusted
        }
    }

    @Test
    fun `prices are downloaded for euros only`() {
        // given
        base = AssetCode.USD

        // then
        viewModel.runTest {
            baseCurrency shouldBe "USD"
        }
        coVerify(exactly = 0) { consumerPrices.syncIfDue() }
    }

    private fun detail(range: TrendsRange, months: Int) = TrendsDetail(
        range = range,
        months = (1..months).map { month ->
            MonthTrend(
                period = TimePeriod(month = Month.fromMonthValue(month), year = 2026),
                complete = month < months,
                full = month < months,
                income = 0.0,
                expense = 0.0,
                netWorth = 0.0,
                fixed = 0.0,
                habits = MonthHabits(0, 0.0, null, 0, 0, 0.0, 0.0, 0.0, 0.0),
            )
        }.toImmutableList(),
        accounts = persistentListOf(),
        owed = persistentListOf(),
        categories = persistentListOf(),
        changes = persistentListOf(),
        habits = RangeHabits(null, null, null, null, 0.0, 15.0),
        punchCard = null,
        calendar = null,
        records = Records(null, null, null, null, null, null),
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Adjusted = AdjustedNetWorth(pricesOf = YearMonth.of(2025, 12), values = persistentListOf(1.0))
        val FirstCar = SimulationSummary(
            id = SimulationId(UUID(1L, 1L)),
            name = "First car",
            pressure = Pressure.Moderate,
            yearChange = -7_983.76,
        )
    }
}
