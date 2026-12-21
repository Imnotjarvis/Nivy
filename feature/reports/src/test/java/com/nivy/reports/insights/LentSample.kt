package com.nivy.reports.insights

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.AccountType
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.reports.trends.AccountSeries
import com.nivy.reports.trends.HabitShift
import com.nivy.reports.trends.MonthHabits
import com.nivy.reports.trends.MonthTrend
import com.nivy.reports.trends.NetWorthOutlook
import com.nivy.reports.trends.RangeHabits
import com.nivy.reports.trends.Records
import com.nivy.reports.trends.TrendsDetail
import com.nivy.reports.trends.TrendsRange
import com.nivy.reports.trends.TrendsSample
import com.nivy.reports.usecase.TrendsUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.domain.pure.forecast.Shift
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.previewCategory
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Trends' details in the states that what it lends an answer has beside a year of [TrendsSample]'s, up to
 * the same November: too few months to forecast from, 30 of them, nothing owed, and one habit that
 * rises steadily.
 */
internal object LentSample {
    /** A month with nothing in it, the only one so far: an empty database's. */
    val Empty = TrendsDetail(
        range = TrendsRange.All,
        months = months(YearMonth.of(2026, 11), 0.0),
        accounts = persistentListOf(),
        owed = persistentListOf(),
        categories = persistentListOf(),
        changes = persistentListOf(),
        habits = RangeHabits(
            typical = null,
            weekendShare = null,
            smallShare = null,
            eveningShare = null,
            weekendDays = 0.0,
            smallUnder = 15.0,
        ),
        punchCard = null,
        calendar = null,
        records = Records(
            mostSaved = null,
            mostSpent = null,
            biggest = null,
            noSpendStreak = null,
            cheapestWeek = null,
            busiestDay = null,
        ),
    )

    /** September to November, with too few months before them to forecast from, and no consumer prices. */
    val ThreeMonths = Empty.copy(
        range = TrendsRange.ThreeMonths,
        months = months(YearMonth.of(2026, 9), 1_850.0, 2_130.4, 2_412.75),
    )

    /** From June 2024, 30 months, with three ahead: in dollars, so without Italy's consumer prices. */
    val SinceJune2024 = Empty.copy(
        range = TrendsRange.All,
        months = months(
            YearMonth.of(2024, 6),
            4_100.0, 4_350.0, 4_280.0, 4_620.0, 4_910.0, 5_240.0, 5_060.0, 5_380.0, 5_690.0, 5_940.0,
            6_310.0, 6_150.0, 6_480.0, 6_820.0, 6_740.0, 7_090.0, 7_460.0, 7_800.0, 7_520.0, 7_880.0,
            8_240.0, 8_590.0, 8_930.0, 8_710.0, 9_080.0, 9_450.0, 9_820.0, 9_640.0, 10_010.0, 10_390.0,
        ),
        outlook = NetWorthOutlook(
            months = persistentListOf(
                Band(low = 10_380.0, likely = 10_610.0, high = 10_860.0),
                Band(low = 10_420.0, likely = 10_820.0, high = 11_250.0),
                Band(low = 10_470.0, likely = 11_040.0, high = 11_630.0),
            ),
            milestone = null,
        ),
    )

    /** The sample's year with nothing owed, one of its accounts with a longer name. */
    val NothingOwed = TrendsSample.Detail.copy(
        accounts = TrendsSample.Detail.accounts.map { series ->
            val account = series.account
            if (account?.name?.value == "Savings") {
                series.copy(account = account.copy(name = NotBlankTrimmedString.unsafe("Emergency savings account")))
            } else {
                series
            }
        }.toImmutableList(),
        owed = persistentListOf(),
    )

    /** One category that rose by about 14 a month over the year's 11 full months, from 202 to 346. */
    val OneRise = Empty.copy(
        shifts = persistentListOf(
            HabitShift(
                category = previewCategory("Groceries and household", Palette.Green2, "groceries"),
                values = persistentListOf(204.0, 212.0, 239.0, 236.0, 268.0, 262.0, 301.0, 297.0, 318.0, 341.0, 339.0),
                periods = periods(YearMonth.of(2025, 12), 11),
                shift = Shift.Drift(perMonth = 14.39, before = 202.32, after = 346.23),
            ),
        ),
    )

    /** The months from [first] on, [count] of them, as the trends have their periods. */
    fun periods(first: YearMonth, count: Int): ImmutableList<TimePeriod> = List(count) { index ->
        val month = first.plusMonths(index.toLong())
        TimePeriod(month = Month.fromMonthValue(month.monthValue), year = month.year)
    }.toImmutableList()

    /** The months from [first] on that ended at these net [worths], the last one running, with nothing else in them. */
    fun months(first: YearMonth, vararg worths: Double): ImmutableList<MonthTrend> = worths.mapIndexed { index, worth ->
        MonthTrend(
            period = periods(first, worths.size)[index],
            complete = index < worths.lastIndex,
            full = index < worths.lastIndex,
            income = 0.0,
            expense = 0.0,
            netWorth = worth,
            fixed = 0.0,
            habits = MonthHabits(
                purchases = 0,
                spent = 0.0,
                typical = null,
                noSpendDays = 0,
                days = 0,
                weekend = 0.0,
                small = 0.0,
                evening = 0.0,
                timed = 0.0,
            ),
        )
    }.toImmutableList()

    /** What an account of this [name] and [color] held, or owed, at each month's end. */
    fun series(name: String, color: Color, vararg values: Double) = AccountSeries(
        account = Account(
            id = AccountId(UUID.nameUUIDFromBytes(name.toByteArray())),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(color.toArgb()),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        ),
        values = values.toList().toImmutableList(),
    )

    /** What the other accounts together held, or owed, at each month's end. */
    fun others(vararg values: Double) = AccountSeries(account = null, values = values.toList().toImmutableList())
}

/** The last 12 months asked for on the sample's November 9, 2026, months from the 1st, in the base [currency]. */
internal fun asked(
    from: LocalDate = LocalDate.of(2025, 11, 9),
    to: LocalDate = LocalDate.of(2026, 11, 9),
    currency: String = "EUR",
) = PanelsAsked(days = from..to, startDayOfMonth = 1, currency = currency)

/** What Trends lends an answer where its page would show [detail]. */
internal fun lending(detail: TrendsDetail) = TrendsScreenPanels(
    trendsUseCase = mockk<TrendsUseCase> { coEvery { trends(any(), any(), any()) } returns detail },
    timeProvider = TrendsSample.November9,
)

/**
 * The panels ready where Trends' page would show this detail, or those of [kinds], each drawn from what
 * an answer keeps of it.
 */
internal suspend fun TrendsDetail.lent(
    vararg kinds: PanelKind = PanelKind.entries.toTypedArray(),
    currency: String = "EUR",
): List<@Composable () -> Unit> {
    val screen = lending(this)
    return screen.ready(asked(currency = currency)).filter { it.kind in kinds }.map { ready ->
        val kept = checkNotNull(ready.data(PanelInput())) { "${ready.kind} keeps nothing" }
        val drawing = screen.panels.single { it.kind == ready.kind }.drawing(kept)
        checkNotNull(drawing) { "${ready.kind} doesn't draw what it kept" }
    }
}
