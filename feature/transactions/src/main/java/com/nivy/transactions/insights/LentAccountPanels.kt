package com.nivy.transactions.insights

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.transactions.DayStrip
import com.nivy.transactions.DaysAhead
import com.nivy.transactions.DaysNotes
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NextDaysNotes
import com.nivy.transactions.StripLabels
import com.nivy.transactions.ValueLegend
import com.nivy.transactions.ValueLines
import com.nivy.transactions.daysNotes
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.domain.data.NivyCurrency
import com.nivy.wallet.domain.pure.chart.ChartStep
import com.nivy.wallet.ui.component.AxisLabels
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.evenly
import com.nivy.wallet.ui.component.pointLabel
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.amountsUnbroken
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.showsAsZero
import kotlin.math.abs

// The account page's panels in an answer: its own strip, chart and notes over what the answer kept,
// standing still, under the account's name. An answer hides all its amounts once any is hidden, so these don't
// say their kind.

/**
 * An account's next 30 days, as its page's panel draws them, without the list of what's scheduled. The
 * day they start on goes by its date once it's past.
 */
@Composable
internal fun LentNextDays(shown: NextDaysShown) {
    val days = shown.days
    val past = days.today != LocalTimeProvider.current.localDateNow()
    ChartPanel(
        title = stringResource(R.string.account_next_days),
        legend = { LegendText(shown.account) },
    ) {
        DayStrip(days)
        StripLabels(days, past)
        Spacer(Modifier.height(12.dp))
        NextDaysNotes(lentNotes(days, past))
    }
}

/** An investment's value over the money invested, as its page's chart draws them, with what it's worth now. */
@Composable
internal fun LentAccountValue(shown: AccountValueShown) {
    val names = monthNames(shown.months)
    ChartPanel(title = shown.account, legend = { ValueLegend() }) {
        ValueLines(values = shown.months.map { it.value }, invested = shown.months.map { it.invested })
        Spacer(Modifier.height(4.dp))
        // On a narrow phone, or in large text, every other name gives way in turn.
        AxisLabels(
            labels = names,
            selectedIndex = names.lastIndex,
            optional = (names.lastIndex - 1 downTo 0 step 2).toSet(),
        )
        Spacer(Modifier.height(12.dp))
        worthText(shown)?.let {
            PanelNote(it)
            Spacer(Modifier.height(4.dp))
        }
        ContextNote(
            stringResource(
                R.string.insights_now_and_put_in,
                keptAmount(shown.now, shown.currency),
                keptAmount(shown.putIn, shown.currency),
            )
        )
    }
}

/**
 * What the page's notes say of the [days], [past] or not, with what's due before the low of a later day,
 * and no more than two lines in grey: of three, the overdue income goes, the furthest from the finding.
 * Each amount stays on one line with its code.
 */
@Composable
@ReadOnlyComposable
internal fun lentNotes(days: DaysAhead, past: Boolean): DaysNotes {
    val notes = daysNotes(days, past, lent = true)
    return DaysNotes(
        finding = notes.finding.amountsUnbroken(days.currency),
        needed = notes.needed?.amountsUnbroken(days.currency),
        more = notes.more.take(MostInGrey).map { it.amountsUnbroken(days.currency) },
    )
}

/**
 * What an investment is worth against the money put in, "Worth 820.00 EUR more than the money
 * invested": the same while what's between them is too small to show ([showsAsZero]). Null while only some
 * amounts are hidden, as more, less or the same would tell those.
 */
@Composable
@ReadOnlyComposable
internal fun worthText(shown: AccountValueShown): String? {
    if (AmountPrivacy.hidesHint(AmountKind.Mixed)) return null
    val more = shown.now - shown.putIn
    val between = keptAmount(abs(more), shown.currency)
    return when {
        more.showsAsZero(NivyCurrency.fromCode(shown.currency)) -> stringResource(R.string.insights_worth_the_same)
        more < 0 -> stringResource(R.string.insights_worth_less, between)
        else -> stringResource(R.string.insights_worth_more, between)
    }
}

/**
 * The [months]' names, each under its point: six at most, as under the app's bars, so every other one of
 * more, back from the last.
 */
@Composable
@ReadOnlyComposable
internal fun monthNames(months: List<MonthValue>): List<Pair<Float, String>> {
    val apart = if (months.size > MostNames) 2 else 1
    return evenly(months.map { pointLabel(it.month.atDay(1), ChartStep.Month, spansYears = false) })
        .filterIndexed { index, _ -> (months.lastIndex - index) % apart == 0 }
}

private const val MostInGrey = 2
private const val MostNames = 6
