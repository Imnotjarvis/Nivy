package com.nivy.budgets.buckets

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.expenseRed
import com.nivy.design.system.typography.numberHeadlineMedium
import com.nivy.ui.R
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.monthLabel
import com.nivy.wallet.ui.component.monthsSpan
import com.nivy.wallet.ui.theme.components.ProgressBar
import com.nivy.wallet.ui.theme.wallet.figureAndCode
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatAmount
import com.nivy.wallet.utils.keptAmount
import java.time.YearMonth
import kotlin.math.abs

/**
 * The lines under the spending money left while nothing carries over: grey, the month's spending
 * money, "this month" on the running one and the month by its name on any other. Before the month
 * starts, what's left a day is the panel's finding, in the text's color, where a running month says
 * its pace, as no tile says it yet; what it already has charged in it is the grey line under it. A
 * day held, [reading], says which day the amount is of in place of the line under it, so that the
 * panel stays as tall.
 */
@Composable
internal fun LeftLines(split: MonthSplit, reading: LeftReading?, currency: String) {
    val held = reading?.let { stringResource(R.string.buckets_left_on, dayLabel(it.day)) }
    ContextNote(held ?: ofTheMonthText(split, currency))
    val aDay = leftADayUnderLeft(split)?.takeIf { held == null }
    if (aDay != null) {
        Spacer(Modifier.height(16.dp))
        PanelNote(stringResource(R.string.buckets_a_day, amountAndCode(aDay, currency, AmountKind.Flow)))
    }
    chargedBeforeItStarts(split)?.let {
        Spacer(Modifier.height(if (aDay != null) 4.dp else 12.dp))
        ContextNote(stringResource(R.string.buckets_charged_later, amountAndCode(it, currency, AmountKind.Spending)))
    }
}

/**
 * The month's spending money, under what's left of it: "Of 740.00 EUR this month" on the running
 * month, "Of 740.00 EUR in December" on another, as it isn't this one.
 */
@Composable
@ReadOnlyComposable
internal fun ofTheMonthText(split: MonthSplit, currency: String): String {
    val free = amountAndCode(split.free, currency, AmountKind.Flow)
    return if (split.current) {
        stringResource(R.string.buckets_of_this_month, free)
    } else {
        stringResource(R.string.buckets_of_month, free, splitMonthName(split))
    }
}

/** The month [split] splits by its name, as its pill writes it: "December", another year's "December 2025". */
@Composable
@ReadOnlyComposable
internal fun splitMonthName(split: MonthSplit): String = monthLabel(YearMonth.from(split.firstDay))

/**
 * The spending money left while what months don't spend carries over, [carry]. All there is in all
 * leads: this month's [left] and what the months before carried, under a label that says so in
 * words, "Over in all" once it's below zero, as its red does. Under it, what they carried, then this
 * month's own on a bar, of all that was [free], as the chart and its pace keep to it. A day held,
 * [reading], is named in the label's place, its amount what this month had left after it, as the
 * chart reads it, so that the panel stays as tall. While only some amounts are hidden
 * ([BucketKinds.hidesHints]), nothing says whether any of it is over: what the months before carried and
 * the bar are left out.
 */
@Composable
internal fun InAllLeft(
    left: Double,
    free: Double,
    carry: CarryLines,
    reading: LeftReading?,
    currency: String,
    kinds: BucketKinds = BucketKinds.OnTab,
) {
    val red = expenseRed(MaterialTheme.colorScheme.surfaceVariant)
    val amount = reading?.left ?: carry.inAll
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = reading?.let { stringResource(R.string.buckets_left_on, dayLabel(it.day)) } ?: inAllLabel(carry, kinds),
        style = MaterialTheme.typography.labelMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
    )
    Spacer(Modifier.height(4.dp))
    Text(
        modifier = Modifier.padding(horizontal = 8.dp),
        text = reading?.let { figureAndCode(it.left.format(currency, kinds.flow), currency) }
            ?: inAllAmount(carry, currency, kinds),
        style = MaterialTheme.typography.numberHeadlineMedium.copy(
            color = if (kinds.showsOver(amount)) red else MaterialTheme.colorScheme.onSurface,
        ),
    )
    if (!kinds.hidesHints) {
        Spacer(Modifier.height(4.dp))
        CarriedLine(carry, currency)
    }
    Spacer(Modifier.height(12.dp))
    PanelNote(
        text = thisMonthText(left, free, currency, kinds),
        color = if (kinds.showsOver(left)) red else MaterialTheme.colorScheme.onSurface,
        fontWeight = FontWeight.Normal,
    )
    if (!kinds.hidesHints) {
        Spacer(Modifier.height(8.dp))
        ProgressBar(
            fraction = if (free > 0) left / free else 0.0,
            modifier = Modifier.padding(horizontal = 8.dp),
            color = bucketColor(Bucket.SpendingMoney),
        )
    }
}

/** The label over all there is in all: "In all", or "Over in all" once it's below zero, where that shows. */
@Composable
@ReadOnlyComposable
internal fun inAllLabel(lines: CarryLines, kinds: BucketKinds = BucketKinds.OnTab): String =
    stringResource(if (kinds.showsOver(lines.inAll)) R.string.buckets_over_in_all else R.string.buckets_in_all)

/** All there is in all, under its label: without a minus once it's over, as the label says so. */
internal fun inAllAmount(
    lines: CarryLines,
    currency: String,
    kinds: BucketKinds = BucketKinds.OnTab,
): AnnotatedString = figureAndCode(abs(lines.inAll).format(currency, kinds.flow), currency)

// What the months before carried, under all there is: what they saved in the text's color, a figure
// of its own as a cushion is; how far they went over grey, as what all there is is less by.
@Composable
private fun CarriedLine(lines: CarryLines, currency: String) {
    if (lines.carried >= 0) {
        PanelNote(text = carriedText(lines, currency), fontWeight = FontWeight.Normal)
    } else {
        ContextNote(carriedText(lines, currency))
    }
}

/** What the months before carried: what they saved, "430.00 EUR saved from Jun - Oct", or how far they went over. */
@Composable
@ReadOnlyComposable
internal fun carriedText(lines: CarryLines, currency: String): String {
    val months = monthsSpan(lines.first, lines.last)
    return if (lines.carried >= 0) {
        stringResource(R.string.buckets_saved_from, amountAndCode(lines.carried, currency, AmountKind.Flow), months)
    } else {
        stringResource(R.string.buckets_over_in, amountAndCode(-lines.carried, currency, AmountKind.Flow), months)
    }
}

/**
 * This month's own spending money, [left] of [free], "520.80 of 740.00 EUR left this month", or how far it's
 * over, where that shows.
 */
@Composable
@ReadOnlyComposable
internal fun thisMonthText(
    left: Double,
    free: Double,
    currency: String,
    kinds: BucketKinds = BucketKinds.OnTab,
): String = if (kinds.showsOver(left)) {
    stringResource(R.string.buckets_over_this_month, amountAndCode(-left, currency, kinds.flow))
} else {
    stringResource(
        R.string.buckets_left_of_this_month,
        formatAmount(left, currency, kind = kinds.flow),
        keptAmount(free, currency, kinds.flow),
    )
}

/**
 * The "Left a day" tile while earlier months carry over, as [carried] says: what's left a day, or
 * "Nothing", in red, once it's below zero. Under it, this month's own a day where what they went over
 * counts, or that it's this month's money where what they saved doesn't. While only some amounts are
 * hidden ([BucketKinds.hidesHints]), neither that it's nothing nor which of the two counts is said.
 */
@Composable
@ReadOnlyComposable
internal fun carriedADayStat(carried: CarriedADay, currency: String): Stat {
    val nothing = BucketKinds.OnTab.showsOver(carried.aDay)
    return Stat(
        label = stringResource(R.string.buckets_left_a_day),
        value = if (nothing) {
            stringResource(R.string.buckets_nothing)
        } else {
            amountAndCode(carried.aDay, currency, AmountKind.Flow)
        },
        note = when {
            BucketKinds.OnTab.hidesHints -> ""
            carried.inAll ->
                stringResource(R.string.buckets_a_day_this_month, keptAmount(carried.own, currency, AmountKind.Flow))
            else -> stringResource(R.string.buckets_this_months_money)
        },
        valueColor = expenseRed(MaterialTheme.colorScheme.surfaceVariant).takeIf { nothing },
    )
}
