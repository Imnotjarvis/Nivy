package com.nivy.balance.detail

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.BucketShade
import com.nivy.design.system.colors.Gray
import com.nivy.ui.R
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.spending.DayParts
import com.nivy.wallet.domain.pure.spending.FigureKind
import com.nivy.wallet.domain.pure.transaction.transactionAmountKind
import com.nivy.wallet.ui.component.BudgetRow
import com.nivy.wallet.ui.component.ChartPanel
import com.nivy.wallet.ui.component.ContextNote
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.LabeledBars
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.LegendText
import com.nivy.wallet.ui.component.PanelNote
import com.nivy.wallet.ui.component.ShareRow
import com.nivy.wallet.ui.component.ShareRows
import com.nivy.wallet.ui.component.SplitBar
import com.nivy.wallet.ui.component.Stat
import com.nivy.wallet.ui.component.StatTiles
import com.nivy.wallet.ui.component.TallRows
import com.nivy.wallet.ui.component.approxAmount
import com.nivy.wallet.ui.component.categoryColor
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.dayPartHours
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.component.percent
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.shareTenths
import com.nivy.wallet.ui.component.tenthsOfWhole
import com.nivy.wallet.ui.component.weekdayName
import com.nivy.wallet.ui.component.wholeOrCents
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.HiddenAmount
import com.nivy.wallet.utils.amountAndCode
import com.nivy.wallet.utils.format
import com.nivy.wallet.utils.formatDecimals
import kotlinx.collections.immutable.ImmutableList
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import kotlin.math.roundToInt

// ---- Habits

/**
 * What stands out in the month so far: categories that took more, or less, than by this day in 9
 * of the last months in 10, then purchases bigger than their category's for months. A tap opens the
 * purchase, or those the category's amount counts.
 */
@Composable
internal fun UnusualPanel(unusual: Unusual, currency: String, links: MonthLinks) {
    ChartPanel(
        modifier = Modifier.testTag("month_unusual"),
        title = stringResource(R.string.month_out_of_the_ordinary),
        legend = {},
    ) {
        TallRows {
            unusual.purchases.forEach { purchase ->
                val category = purchase.category?.name?.value
                val since = purchase.since
                InfoRow(
                    dot = categoryColor(purchase.category),
                    title = purchase.title ?: category ?: stringResource(R.string.unspecified),
                    noteLines = Int.MAX_VALUE,
                    note = "${dayLabel(purchase.day)}, " + when {
                        since == null && category != null ->
                            stringResource(R.string.month_biggest_in, category, purchase.months)
                        since == null -> stringResource(R.string.month_biggest_any_in, purchase.months)
                        category != null ->
                            stringResource(R.string.month_biggest_since, category, sinceName(since, purchase.day))
                        else -> stringResource(R.string.month_biggest_any_since, sinceName(since, purchase.day))
                    },
                    value = amountAndCode(
                        purchase.amount,
                        currency,
                        transactionAmountKind(TransactionType.EXPENSE, purchase.title),
                    ),
                    wrapsTitle = true,
                    onOpen = purchase.id?.let(links::purchase),
                    tall = true,
                )
            }
            unusual.categories.forEach { item ->
                val name = item.category?.name?.value ?: stringResource(R.string.unspecified)
                val usual = approxAmount(item.usual, AmountKind.Spending)
                InfoRow(
                    dot = categoryColor(item.category),
                    title = name,
                    noteLines = Int.MAX_VALUE,
                    note = when {
                        item.beaten == item.months && item.higher ->
                            stringResource(R.string.month_usually_highest, usual, currency, item.months)
                        item.beaten == item.months ->
                            stringResource(R.string.month_usually_lowest, usual, currency, item.months)
                        item.higher ->
                            stringResource(R.string.month_usually_higher, usual, currency, item.beaten, item.months)
                        else -> stringResource(R.string.month_usually_lower, usual, currency, item.beaten, item.months)
                    },
                    // A finding, higher or lower than usual: in the text's color, as money out is.
                    value = amountAndCode(item.amount, currency, item.kind),
                    wrapsTitle = true,
                    // Bills and subscriptions aren't what's out of the ordinary.
                    onOpen = links.category(FigureKind.Chosen, item.category, name).takeIf { item.amount > 0 },
                    tall = true,
                )
            }
        }
    }
}

// The month a purchase is the biggest since, with its year when it's another than the purchase's.
@Composable
@ReadOnlyComposable
private fun sinceName(since: YearMonth, day: LocalDate): String {
    val name = Month.fromMonthValue(since.monthValue).displayName()
    return if (since.year == day.year) name else "$name ${since.year}"
}

/**
 * The habits as tiles, two a row, filling their rows: what was saved, how many purchases and the
 * typical one, the weekends against the weekdays, the days without spending, the top place and the
 * most used account, those the period has. The share saved is hidden where it would tell the income or
 * the spending, or, as over all time, the balance ([savedKind]). Under them, by Saved, what the income
 * leaves out of the statistics, hidden by its own [leftOutKind], in grey at the page text's edge.
 */
@Composable
internal fun HabitTiles(
    habits: Habits,
    currency: String,
    leftOut: LeftOut,
    // Whether the period is a month: its wording says so.
    month: Boolean = true,
    savedKind: AmountKind = AmountKind.Flow,
    leftOutKind: AmountKind = AmountKind.Income,
) {
    StatTiles(
        modifier = Modifier.testTag("month_habit_tiles"),
        fillsRows = true,
        stats = buildList {
            habits.savedShare?.let {
                val of = if (month) R.string.month_of_income else R.string.month_of_what_came_in
                val share = if (AmountPrivacy.hidesHint(savedKind)) HiddenAmount else percent(it)
                add(Stat(stringResource(R.string.month_saved), share, stringResource(of)))
            }
            add(
                Stat(
                    stringResource(R.string.month_purchases),
                    "${habits.purchases}",
                    stringResource(
                        R.string.month_a_day,
                        (habits.purchases.toDouble() / habits.trackedDays).formatDecimals(1),
                    ),
                )
            )
            val median = habits.median
            val average = habits.average
            if (median != null && average != null) {
                add(
                    Stat(
                        stringResource(R.string.month_typical_purchase),
                        amountAndCode(median, currency, habits.chosenKind),
                        stringResource(
                            R.string.month_average_amount,
                            average.format(currency, habits.chosenKind),
                            currency,
                        ),
                    )
                )
            }
            habits.weekendRatio?.let {
                add(
                    Stat(
                        stringResource(R.string.month_weekends),
                        stringResource(R.string.month_times, it.formatDecimals(1)),
                        stringResource(R.string.month_weekday_spending),
                    )
                )
            }
            add(
                Stat(
                    stringResource(R.string.month_no_spend_days),
                    "${habits.noSpendDays}",
                    pluralStringResource(R.plurals.month_of_days_so_far, habits.trackedDays, habits.trackedDays),
                )
            )
            habits.topPlace?.let {
                add(
                    Stat(
                        stringResource(R.string.month_top_place),
                        it.name,
                        pluralStringResource(R.plurals.month_visits, it.visits, it.visits),
                    )
                )
            }
            habits.topAccount?.let { use ->
                use.account?.let { account ->
                    add(
                        Stat(
                            stringResource(R.string.month_most_used_account),
                            account.name.value,
                            pluralStringResource(
                                R.plurals.month_of_payments,
                                habits.purchases,
                                use.payments,
                                habits.purchases
                            ),
                        )
                    )
                }
            }
        },
    )
    // Saved counts the income these figures count: what they leave out of it, said only with Saved.
    val incomeLeftOut = leftOut.lines(income = true)
    if (habits.savedShare != null && incomeLeftOut.isNotEmpty()) {
        Spacer(Modifier.height(12.dp))
        // The note's own 8 dp in, and 16 more: 24 dp from the screen's edge, as the page's text is.
        LeftOutNote(incomeLeftOut, currency, Modifier.padding(horizontal = 16.dp), leftOutKind)
    }
}

/**
 * When the money goes: by weekday, the busiest standing out, its share of the spending said under
 * the bars; then by time of day, each part's hours as the phone's clock writes them.
 */
@Composable
internal fun WhenYouSpendPanel(habits: Habits) {
    // Money out, in the text's color: red means over or below zero.
    val spent = MaterialTheme.colorScheme.onSurface
    ChartPanel(title = stringResource(R.string.month_when_you_spend), legend = {}) {
        SubLabel(stringResource(R.string.month_by_weekday))
        LabeledBars(
            values = habits.byWeekday,
            labels = DayOfWeek.entries.map { weekdayName(it, TextStyle.SHORT) },
            color = spent,
            highlight = habits.busiest?.ordinal,
        )
        habits.busiest?.let { busiest ->
            Spacer(Modifier.height(12.dp))
            PanelNote(
                stringResource(
                    R.string.month_of_spending_on,
                    percentTenths(shareTenths(habits.byWeekday[busiest.ordinal] / habits.chosenSpent)),
                    stringArrayResource(R.array.month_weekdays_plural)[busiest.ordinal],
                )
            )
        }
        habits.timeOfDay?.let { shares ->
            Spacer(Modifier.height(20.dp))
            SubLabel(stringResource(R.string.month_by_time_of_day))
            // The parts' names, in the order of their hours.
            val names = listOf(
                R.string.month_morning,
                R.string.month_afternoon,
                R.string.month_evening,
                R.string.month_night,
            )
            ShareRows(
                rows = DayParts.mapIndexed { index, hours ->
                    ShareRow(stringResource(names[index]), dayPartHours(hours), shares[index])
                },
                color = spent,
                highlight = shares.indexOf(shares.max()),
            )
        }
    }
}

/**
 * How big the purchases were: a bar for each size of purchase, as high as its share of the
 * spending, the share written under it, or None for a size with no purchases. Under the bars, the
 * share of the small purchases, then how many they are.
 */
@Composable
internal fun PurchaseSizesPanel(habits: Habits, currency: String) {
    ChartPanel(
        title = stringResource(R.string.month_purchase_sizes),
        legend = {
            LegendText(
                pluralStringResource(R.plurals.month_purchases_count, habits.purchases, habits.purchases)
            )
        },
    ) {
        SubLabel(stringResource(R.string.month_share_of_spending))
        val none = stringResource(R.string.month_none)
        LabeledBars(
            values = habits.sizes.map { it.share },
            labels = habits.sizes.map { band ->
                when (val to = band.to) {
                    null -> "${wholeOrCents(band.from)}+"
                    else -> if (band.from == 0.0) {
                        "<${wholeOrCents(to)}"
                    } else {
                        "${wholeOrCents(band.from)}-${wholeOrCents(to)}"
                    }
                }
            },
            // Shares of the spending: money out, in the text's color, as When you spend has it.
            color = MaterialTheme.colorScheme.onSurface,
            notes = habits.sizes.zip(sizeTenths(habits.sizes)) { band, tenths ->
                if (band.count == 0) none else percentTenths(tenths)
            },
            height = 88.dp,
        )
        // The share of spending the small purchases make first, then how many they are.
        Spacer(Modifier.height(12.dp))
        PanelNote(
            stringResource(
                R.string.month_sizes_share,
                percentTenths(smallTenths(habits.sizes, habits.small.under)),
                wholeOrCents(habits.small.under),
                currency,
            )
        )
        Spacer(Modifier.height(4.dp))
        ContextNote(
            pluralStringResource(R.plurals.month_sizes_count, habits.purchases, habits.small.count, habits.purchases)
        )
    }
}

/**
 * What planned payments took, and take still in the period, against the purchases by choice, each opening
 * its transactions.
 */
@Composable
internal fun FixedFlexiblePanel(habits: Habits, currency: String, links: MonthLinks) {
    val total = (habits.fixed.amount + habits.flexible.amount).takeIf { it > 0 } ?: 1.0
    // Rounded together, so the two shares come to 100.0%.
    val (fixedTenths, flexibleTenths) = tenthsOfWhole(
        listOf(habits.fixed.amount / total, habits.flexible.amount / total)
    )
    ChartPanel(title = stringResource(R.string.month_fixed_and_flexible), legend = {}) {
        // As Budgets has them: fixed is Bills' shade of the accent, flexible Spending money's.
        val fixedColor = partColor(0, BucketShade.Bills.tone)
        val flexibleColor = partColor(1, BucketShade.SpendingMoney.tone)
        SplitBar(listOf(habits.fixed.amount to fixedColor, habits.flexible.amount to flexibleColor))
        Spacer(Modifier.height(16.dp))
        val fixed = stringResource(R.string.month_fixed)
        val flexible = stringResource(R.string.month_flexible)
        TallRows {
            InfoRow(
                dot = fixedColor,
                title = fixed,
                note = pluralStringResource(R.plurals.month_planned_payments, habits.fixed.count, habits.fixed.count),
                wholeNote = true,
                value = amountAndCode(habits.fixed.amount, currency, AmountKind.Spending),
                trailing = percentTenths(fixedTenths),
                wrapsTitle = true,
                onOpen = links.figure(FigureKind.Fixed, fixed).takeIf { habits.fixed.count > 0 },
                tall = true,
            )
            InfoRow(
                dot = flexibleColor,
                title = flexible,
                note = pluralStringResource(
                    R.plurals.month_other_purchases,
                    habits.flexible.count,
                    habits.flexible.count,
                ),
                wholeNote = true,
                value = amountAndCode(habits.flexible.amount, currency, habits.chosenKind),
                trailing = percentTenths(flexibleTenths),
                wrapsTitle = true,
                onOpen = links.figure(FigureKind.Chosen, flexible).takeIf { habits.flexible.count > 0 },
                tall = true,
            )
        }
    }
}

/**
 * What the biggest categories took, against the month before, all of it once this one is finished and
 * as many days of it while it runs, with one to compare with: each opens its transactions.
 */
@Composable
internal fun CategoriesPanel(habits: Habits, currency: String, previous: Pace?, links: MonthLinks) {
    ChartPanel(
        title = stringResource(R.string.categories),
        legend = {
            previous?.let {
                LegendText(stringResource(R.string.month_versus, it.previousMonth.displayName()))
            }
        },
    ) {
        TallRows {
            habits.categories.forEach { change ->
                val name = change.category?.name?.value ?: stringResource(R.string.unspecified)
                InfoRow(
                    dot = categoryColor(change.category),
                    title = name,
                    value = amountAndCode(change.amount, currency, change.kind),
                    trailing = when {
                        previous == null -> null
                        change.change == null -> stringResource(R.string.month_new)
                        (change.change * 100).roundToInt() == 0 -> stringResource(R.string.month_same)
                        change.change > 0 -> "+${percent(change.change)}"
                        else -> "-${percent(-change.change)}"
                    },
                    // Spending more or less is a finding, in the text's color: not over anything.
                    trailingColor = when {
                        change.change == null || (change.change * 100).roundToInt() == 0 -> Gray
                        else -> MaterialTheme.colorScheme.onSurface
                    },
                    wrapsTitle = true,
                    onOpen = links.category(FigureKind.Purchases, change.category, name),
                )
            }
        }
    }
}

/**
 * Each budget: its limit, a bar of what was spent of it, and what's left of it, in the text's
 * color, or over it, in red; what was spent grey.
 */
@Composable
internal fun BudgetsPanel(budgets: ImmutableList<BudgetMonth>, currency: String) {
    ChartPanel(title = stringResource(R.string.budgets), legend = {}) {
        budgets.forEachIndexed { index, budget ->
            if (index > 0) Spacer(Modifier.height(16.dp))
            BudgetRow(name = budget.name, spent = budget.spent, limit = budget.limit, currency = currency)
        }
    }
}
