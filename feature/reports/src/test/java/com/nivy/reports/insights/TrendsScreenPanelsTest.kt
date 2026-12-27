package com.nivy.reports.insights

import arrow.core.None
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.PositiveValue
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.ConsumerPrices
import com.nivy.data.repository.ConsumerPricesRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.reports.trends.AccountSeries
import com.nivy.reports.trends.AdjustedNetWorth
import com.nivy.reports.trends.HabitShift
import com.nivy.reports.trends.MonthSpread
import com.nivy.reports.trends.NetWorthOutlook
import com.nivy.reports.trends.SpendingCalendar
import com.nivy.reports.trends.TrendsDetail
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.TrendsSample
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.wallet.domain.pure.forecast.AmountLine
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.Curve
import com.nivy.wallet.domain.pure.forecast.Shift
import com.nivy.wallet.domain.pure.forecast.SpreadPoints
import com.nivy.wallet.domain.pure.spending.DayAmount
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

class TrendsScreenPanelsTest {
    // ---- The range

    @Test
    fun `the range is the shortest that takes in the first day asked`() {
        fun from(day: String) = rangeFrom(LocalDate.parse(day), today = LocalDate.of(2026, 11, 9))

        from("2026-11-09") shouldBe TrendsRange.ThreeMonths
        from("2026-08-09") shouldBe TrendsRange.ThreeMonths
        from("2026-08-08") shouldBe TrendsRange.SixMonths
        from("2026-05-09") shouldBe TrendsRange.SixMonths
        from("2026-05-08") shouldBe TrendsRange.Year
        // The last 12 months start on the same day a year ago.
        from("2025-11-09") shouldBe TrendsRange.Year
        from("2025-11-08") shouldBe TrendsRange.All
        from("2019-01-01") shouldBe TrendsRange.All
    }

    @Test
    fun `from a day a shorter month doesn't have, the range counts from that month's last`() {
        fun from(day: String) = rangeFrom(LocalDate.parse(day), today = LocalDate.of(2026, 5, 31))

        from("2026-02-28") shouldBe TrendsRange.ThreeMonths
        from("2026-02-27") shouldBe TrendsRange.SixMonths
    }

    @Test
    fun `the trends are worked out once, over the range, with the months and the currency asked`() = runTest {
        // given
        val worked = mutableListOf<List<Any>>()
        val useCase = mockk<TrendsUseCase> {
            coEvery { trends(any(), any(), any()) } answers {
                // AssetCode, a value class, comes as the text it wraps.
                worked.add(listOf(firstArg<TrendsRange>(), secondArg<Int>(), thirdArg<String>()))
                LentSample.ThreeMonths
            }
        }

        // when, about the summer, on November 9th
        val days = LocalDate.of(2026, 6, 1)..LocalDate.of(2026, 8, 31)
        TrendsScreenPanels(useCase, TrendsSample.November9)
            .ready(PanelsAsked(days = days, startDayOfMonth = 25, currency = "USD"))

        // then: 6 months, up to today
        worked shouldBe listOf(listOf(TrendsRange.SixMonths, 25, "USD"))
    }

    // ---- What's lent

    @Test
    fun `Trends lends six panels, all filled by Nivy`() {
        val kinds = lending(LentSample.Empty).panels.map { it.kind }

        kinds shouldBe listOf(
            PanelKind.Line,
            PanelKind.StackedArea,
            PanelKind.Shift,
            PanelKind.PunchCard,
            PanelKind.Calendar,
            PanelKind.Outlook,
        )
        kinds.map { it.filledBy }.distinct() shouldBe listOf(PanelFiller.Nivy)
    }

    @Test
    fun `a year with everything in it has all six ready, and what each keeps draws`() = runTest {
        // given
        val screen = lending(TrendsSample.Detail)

        // when
        val ready = screen.ready(asked())

        // then
        ready.map { it.kind } shouldBe screen.panels.map { it.kind }
        ready.zip(screen.panels) { panel, drawn -> drawn.drawing(panel.kept()).shouldNotBeNull() }
    }

    @Test
    fun `only the panels with something to show are ready`() = runTest {
        suspend fun ready(detail: TrendsDetail) = lending(detail).ready(asked()).map { it.kind }

        ready(LentSample.Empty) shouldBe emptyList()
        ready(LentSample.ThreeMonths) shouldBe listOf(PanelKind.Line)
        // Its months ahead have bands, but no ridges.
        ready(LentSample.SinceJune2024) shouldBe listOf(PanelKind.Line)
        ready(LentSample.OneRise) shouldBe listOf(PanelKind.Shift)
        ready(TrendsSample.Detail.copy(outlook = null, calendar = null, shifts = persistentListOf())) shouldBe
            listOf(PanelKind.Line, PanelKind.StackedArea, PanelKind.PunchCard)
    }

    @Test
    fun `an empty database lends nothing, whatever the range`() = runTest {
        val screen = TrendsScreenPanels(trendsOf(accounts = emptyList(), since = null), TrendsSample.November9)

        listOf("2026-11-01", "2026-06-01", "2026-01-01", "2020-01-01").forEach { first ->
            screen.ready(asked(from = LocalDate.parse(first))) shouldBe emptyList()
        }
    }

    @Test
    fun `a first month has its net worth against the months before it, and nothing over that month alone`() = runTest {
        // given 1,000 in the bank since November 5th
        val bank = checkNotNull(LentSample.series("Main Bank", Palette.Blue3).account)
        val screen = TrendsScreenPanels(
            trendsOf(accounts = listOf(bank), since = Instant.parse("2026-11-05T10:00:00Z")),
            TrendsSample.November9,
        )

        // when, then
        screen.ready(asked(from = LocalDate.of(2026, 11, 1))).map { it.kind } shouldBe
            listOf(PanelKind.Line, PanelKind.StackedArea)
        screen.ready(asked(from = LocalDate.of(2020, 1, 1))) shouldBe emptyList()
    }

    // ---- What an answer keeps

    @Test
    fun `an answer keeps each panel as it always has`() = runTest {
        // given
        val screen = lending(AllSix)

        // when
        val kept = screen.ready(asked()).associate { it.kind to it.kept().toString() }

        // then
        kept shouldBe AllSixKept
        AllSixKept.forEach { (kind, text) ->
            screen.panels.single { it.kind == kind }.drawing(Json.parseToJsonElement(text)).shouldNotBeNull()
        }
    }

    @Test
    fun `what isn't as a panel draws it, as another version's may be, isn't drawn`() {
        val panels = lending(AllSix).panels.associateBy { it.kind }
        fun drawn(kind: PanelKind, was: String, now: String) = panels.getValue(kind)
            .drawing(Json.parseToJsonElement(AllSixKept.getValue(kind).also { it shouldContain was }.replace(was, now)))

        // One month; an account short of one; a weekday without its mornings; no level nor rise; 179 points of 180.
        drawn(PanelKind.Line, "[1850.0,2130.4,2412.75]", "[2412.75]").shouldBeNull()
        drawn(PanelKind.StackedArea, "[450.0,420.0,412.25]", "[450.0,420.0]").shouldBeNull()
        drawn(PanelKind.PunchCard, "[1.5,0.0,2.0,0.25]", "[0.0,2.0,0.25]").shouldBeNull()
        drawn(PanelKind.Shift, ""","perMonth":10.0""", "").shouldBeNull()
        drawn(PanelKind.Outlook, "$Ridge]", "${Ridge.removeSuffix(",1.235E-4")}]").shouldBeNull()
        // Nor what holds none of it.
        panels.values.mapNotNull { it.drawing(Json.parseToJsonElement("{}")) } shouldBe emptyList()
    }

    @Test
    fun `an answer keeps little of each panel, over 60 months too`() = runTest {
        // given 60 months of amounts with all their decimals, of four accounts on each side
        fun amounts(first: Double) = DoubleArray(60) { first + it * 123.456789012345 }
        val names = listOf("Main Bank", "Savings", "Investments")
        fun side(first: Double) = names.map { LentSample.series(it, Palette.Blue3, *amounts(first)) } +
            LentSample.others(*amounts(first))
        val longest = TrendsSample.Detail.copy(
            range = TrendsRange.All,
            months = LentSample.months(YearMonth.of(2021, 12), *amounts(9_876.54321)),
            accounts = side(12_345.6789).toImmutableList(),
            owed = side(1_234.56789).toImmutableList(),
            start = null,
            adjustedNetWorth = AdjustedNetWorth(
                pricesOf = YearMonth.of(2021, 12),
                values = amounts(9_876.54321).toList().toImmutableList(),
            ),
        )

        // when
        val sizes = lending(longest).ready(asked()).associate { it.kind to it.kept().toString().length }

        // then, in characters
        sizes.getValue(PanelKind.Outlook) shouldBeLessThan 10_000
        sizes.getValue(PanelKind.Line) shouldBeLessThan 10_000
        sizes.getValue(PanelKind.StackedArea) shouldBeLessThan 15_000
        sizes.values.max() shouldBeLessThan 15_000
    }

    private suspend fun ReadyPanel.kept() = data(PanelInput()).shouldNotBeNull()

    // Trends over a database whose [accounts] hold 1,000 each from [since], the first paid transaction, on;
    // with no transactions but that.
    private fun trendsOf(accounts: List<Account>, since: Instant?) = TrendsUseCase(
        transactionRepository = mockk<TransactionRepository> {
            coEvery { findFirstPaidTime() } returns since
            coEvery { findAllBetween(any(), any()) } returns emptyList()
            coEvery { balanceChanges(any(), any()) } returns emptyList()
        },
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns accounts },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balances(any(), any()) } answers {
                firstArg<List<Account>>().map { account ->
                    secondArg<List<Instant>>().map {
                        AccountBalanceDetails(account, BigDecimal(if (since != null && it >= since) 1_000 else 0))
                    }
                }
            }
        },
        exchangeUseCase = mockk<ExchangeUseCase> { coEvery { convert(any<PositiveValue>(), any()) } returns None },
        consumerPricesRepository = mockk<ConsumerPricesRepository> {
            coEvery { prices() } returns ConsumerPrices(emptyMap())
        },
        timeProvider = TrendsSample.November9,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    private companion object {
        // Something in each panel, as little as it takes.
        val AllSix = LentSample.ThreeMonths.copy(
            accounts = persistentListOf(
                LentSample.series("Main Bank", Palette.Blue3, 1_500.0, 1_800.4, 2_200.5),
                AccountSeries(account = null, values = persistentListOf(450.0, 420.0, 412.25)),
            ),
            owed = persistentListOf(
                LentSample.series("Credit Card", Palette.Red, 100.0, 90.0, 200.0),
                LentSample.series("Main Bank", Palette.Blue3, 0.0, 0.0, 0.0),
            ),
            punchCard = List(7) { row -> persistentListOf(row * 1.5, 0.0, 2.0, 0.25) }.toImmutableList(),
            calendar = SpendingCalendar(
                start = LocalDate.of(2026, 11, 2),
                amounts = persistentListOf(
                    null, 12.5, 0.0, 30.0, 4.2, 0.0, 0.0,
                    8.0, null, null, null, null, null, null,
                ),
                levels = persistentListOf(4.2, 10.25, 21.25),
                top = DayAmount(LocalDate.of(2026, 11, 5), 30.0),
            ),
            outlook = NetWorthOutlook(
                months = persistentListOf(
                    Band(low = 2_300.0, likely = 2_480.0, high = 2_700.0),
                    Band(low = 2_350.0, likely = 2_600.0, high = 2_900.0),
                    Band(low = 2_400.0, likely = 2_720.0, high = 3_100.5),
                ),
                milestone = null,
                spread = List(3) { flat(AmountLine(lo = 2_000.0, hi = 3_500.0)) }.toImmutableList(),
            ),
            shifts = persistentListOf(
                HabitShift(
                    category = previewCategory("Groceries", Palette.Green2),
                    values = persistentListOf(100.0, 110.0, 90.0, 200.0, 210.0, 190.0),
                    periods = LentSample.periods(YearMonth.of(2026, 5), 6),
                    shift = Shift.Step(at = 3, before = 100.0, after = 200.0),
                ),
                HabitShift(
                    category = null,
                    values = persistentListOf(60.0, 70.0, 80.0, 90.0, 100.0, 110.0),
                    periods = LentSample.periods(YearMonth.of(2026, 5), 6),
                    shift = Shift.Drift(perMonth = 10.0, before = 60.0, after = 110.0),
                ),
            ),
            adjustedNetWorth = AdjustedNetWorth(
                pricesOf = YearMonth.of(2026, 9),
                values = persistentListOf(1_850.0, 2_120.5, 2_390.25),
            ),
        )

        // A month whose 2,000 runs end as thickly all along the [line].
        fun flat(line: AmountLine): MonthSpread {
            val curve = Curve(line, DoubleArray(SpreadPoints) { 0.000123456 })
            return MonthSpread(DoubleArray(2_000), together = curve, alone = curve, lows = DoubleArray(2_000))
        }

        // A ridge's 180 points, each to 4 digits.
        val Ridge = List(180) { "1.235E-4" }.joinToString(",")

        // What an answer keeps of them, typed out: a name changed here is one that kept answers no longer read.
        val AllSixKept = mapOf(
            PanelKind.Line to """{"currency":"EUR","range":"ThreeMonths","from":"2026-09",""" +
                """"worth":[1850.0,2130.4,2412.75],"ahead":[{"low":2300.0,"likely":2480.0,"high":2700.0},""" +
                """{"low":2350.0,"likely":2600.0,"high":2900.0},{"low":2400.0,"likely":2720.0,"high":3100.5}],""" +
                """"adjusted":[1850.0,2120.5,2390.25]}""",
            PanelKind.StackedArea to """{"currency":"EUR","from":"2026-09","sides":{"owned":[""" +
                """{"account":{"name":"Main Bank","color":-12223514},"values":[1500.0,1800.4,2200.5]},""" +
                """{"account":null,"values":[450.0,420.0,412.25]}],"owed":[""" +
                """{"account":{"name":"Credit Card","color":-49056},"values":[100.0,90.0,200.0]},""" +
                """{"account":{"name":"Main Bank","color":-12223514},"values":[0.0,0.0,0.0],"ownedToo":true}]}}""",
            PanelKind.Shift to """{"currency":"EUR","shifts":[""" +
                """{"category":{"name":"Groceries","color":-12196229},"from":"2026-05",""" +
                """"values":[100.0,110.0,90.0,200.0,210.0,190.0],"before":100.0,"after":200.0,"at":3},""" +
                """{"category":null,"from":"2026-05","values":[60.0,70.0,80.0,90.0,100.0,110.0],""" +
                """"before":60.0,"after":110.0,"perMonth":10.0}]}""",
            PanelKind.PunchCard to """{"currency":"EUR","cells":[[0.0,0.0,2.0,0.25],[1.5,0.0,2.0,0.25],""" +
                """[3.0,0.0,2.0,0.25],[4.5,0.0,2.0,0.25],[6.0,0.0,2.0,0.25],[7.5,0.0,2.0,0.25],""" +
                """[9.0,0.0,2.0,0.25]]}""",
            PanelKind.Calendar to """{"currency":"EUR","start":"2026-11-02",""" +
                """"amounts":[null,12.5,0.0,30.0,4.2,0.0,0.0,8.0,null,null,null,null,null,null],""" +
                """"levels":[4.2,10.25,21.25],"topDay":"2026-11-05","topAmount":30.0}""",
            PanelKind.Outlook to """{"currency":"EUR","from":"2026-12","runs":2000,"lo":2000.0,"hi":3500.0,""" +
                """"ridges":[[$Ridge],[$Ridge],[$Ridge]],""" +
                """"nearest":{"low":2300.0,"likely":2480.0,"high":2700.0},"target":2500.0}""",
        )
    }
}
