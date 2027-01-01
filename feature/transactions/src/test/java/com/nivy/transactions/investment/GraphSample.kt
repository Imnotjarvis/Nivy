package com.nivy.transactions.investment

import androidx.compose.runtime.Composable
import com.nivy.base.model.AccountType
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.design.system.colors.Palette
import com.nivy.transactions.InvestmentData
import com.nivy.transactions.PageSample
import com.nivy.transactions.ValueEntry
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.transactions.investment.HistorySample.Utc
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.move
import com.nivy.transactions.investment.HistorySample.period
import com.nivy.transactions.investment.HistorySample.times
import com.nivy.transactions.investment.HistorySample.update
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.ui.previewAccount
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import java.time.YearMonth
import java.util.UUID

/** Invented accounts to draw a graph of, as of November 24, 2026, at noon in UTC. */
internal object GraphSample {
    /** 5,000 in on February 3, 2025, and 300 on the 5th of each month from March on: 11,300 in the end. */
    private val Saved = listOf(move("2025-02-03", 5_000.0)) + (0L..20L).map { months ->
        move("${YearMonth.of(2025, 3).plusMonths(months)}-05", 300.0)
    }

    private val UntilOctober = listOf(
        update("2025-02-10", 5_040.0),
        // More than six months later.
        update("2025-09-01", 7_290.0),
        update("2025-11-30", 8_590.0),
        update("2026-02-28", 9_780.0),
        update("2026-05-31", 11_150.0),
        update("2026-08-30", 12_640.0),
        update("2026-10-04", 12_980.0),
    )

    /** An account that gained all along, its updates further apart at first. */
    val Gaining = history(
        moves = Saved,
        updates = UntilOctober + listOf(
            update("2026-10-18", 12_610.0),
            update("2026-11-01", 13_720.0),
            update("2026-11-14", 13_250.0),
            update("2026-11-22", 14_060.0),
        ),
    )

    /** The same, worth less than the money put in from October on. */
    val Losing = history(
        moves = Saved,
        updates = UntilOctober + listOf(
            update("2026-10-18", 11_640.0),
            update("2026-11-01", 10_380.0),
            update("2026-11-14", 10_790.0),
            update("2026-11-22", 10_910.0),
        ),
    )

    /** The same ten times over: 113,000 in the end. */
    val LargeLosing = Losing.times(10)

    /** The same, a part of whose money waits to be invested. */
    val WithCash = history(
        moves = Saved,
        updates = listOf(
            update("2025-02-10", 3_040.0, cash = 2_000.0),
            update("2025-06-30", 4_710.0, cash = 1_600.0),
            update("2025-11-30", 6_420.0, cash = 1_600.0),
            update("2026-02-28", 6_190.0, cash = 2_500.0),
            update("2026-05-31", 7_470.0, cash = 2_400.0),
            update("2026-08-30", 9_660.0, cash = 1_400.0),
            update("2026-11-22", 11_210.0, cash = 1_400.0),
        ),
    )

    /** Updated at the end of each month for five years: 2,000 at first and 200 a month, at a loss in the second. */
    val FiveYears = history(
        moves = listOf(move("2021-12-01", 2_000.0)) + (1L..59L).map { move("${month(it)}-01", 200.0) },
        updates = (0L..58L).map { months ->
            val putIn = 2_000.0 + months * 200
            // A percentage of it, up and down.
            val gain = months * 5 % 7 + if (months < 24) months - 15 else months / 2 - 3
            update("${month(months).atEndOfMonth()}", putIn + putIn * gain / 100)
        },
    )

    /** Two weeks of one's own, and two years. */
    val TwoWeeks = ValueRange.Own(period("2026-10-30", "2026-11-16"))
    val TwoYears = ValueRange.Own(period("2025-02-10", "2026-10-31"))

    /** Before anything was put in. */
    val TooEarly = ValueRange.Own(period("2024-05-06", "2024-06-19"))

    val Broker = previewAccount("Broker", color = Palette.Purple1, currency = "EUR", id = UUID(0, 40))
        .copy(type = AccountType.INVESTMENT)

    /** The page of the account that gained, updated near the end of 2025 too, in a month without transactions. */
    val GainingPage = pageOf(history(Saved, Gaining.updates + update("2025-12-30", 8_960.0)))

    /** The page of an [account], as its view model reads one. */
    fun pageOf(account: ValueHistory) = PageSample.State.copy(
        content = PageSample.Content.copy(
            account = Broker,
            accounts = persistentListOf(Broker),
            balance = account.worthNow,
            history = persistentListOf(),
            chart = null,
            investment = InvestmentData(
                invested = account.steps.last().invested.toDouble(),
                gain = account.gain(account.updates.last()),
                cash = null,
                transfersIn = account.moves.size,
                values = account.entries(),
                history = account,
                yearly = account.yearlyReturn(Utc),
                years = account.yearReturns(Utc),
            ),
        ),
    )

    /** What the page lists of an account's updates, the latest first. */
    fun ValueHistory.entries(): ImmutableList<ValueEntry> =
        entriesOf(updates.map(::entered)).asReversed().toImmutableList()

    fun entered(update: ValueUpdate) = AccountValue(
        id = AccountValueId(UUID(update.value.toBits(), update.time.epochSecond)),
        account = Broker.id,
        time = update.time,
        value = NonNegativeDouble.unsafe(update.value),
        cash = update.cash.takeIf { it > 0 }?.let(NonNegativeDouble::unsafe),
    )

    private fun month(after: Long) = YearMonth.of(2021, 12).plusMonths(after)
}

/** What the panel shows of this history over a [range]. */
internal fun ValueHistory.over(range: ValueRange): RangeShown =
    shown(range, yearlyReturn(Utc), Euro, startDayOfMonth = 1, Utc, Now)

/** The panel of an [account] over a [range], with one of its updates [held], or none. */
@Composable
internal fun SampleGraph(account: ValueHistory, range: ValueRange, held: Int? = null) {
    ValueGraphPanel(
        shown = account.over(range),
        whole = account.graph(account.updates.first().time, account.now, Euro),
        currency = "EUR",
        held = held,
        onHold = {},
        onPick = {},
        onPickDates = {},
    )
}

private val Euro = NivyCurrency.fromCode("EUR")
