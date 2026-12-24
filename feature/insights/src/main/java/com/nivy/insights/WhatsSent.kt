package com.nivy.insights

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.data.insights.SavedTurn
import com.nivy.design.system.colors.Gray
import com.nivy.domain.usecase.insights.AccountCounts
import com.nivy.domain.usecase.insights.Balance
import com.nivy.domain.usecase.insights.BalanceAhead
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.CategoryChanges
import com.nivy.domain.usecase.insights.Habits
import com.nivy.domain.usecase.insights.InsightsGrouping
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.MonthsOver
import com.nivy.domain.usecase.insights.OpenLoans
import com.nivy.domain.usecase.insights.Planned
import com.nivy.domain.usecase.insights.SalarySplit
import com.nivy.domain.usecase.insights.Shifts
import com.nivy.domain.usecase.insights.SoFar
import com.nivy.domain.usecase.insights.monthsText
import com.nivy.insights.answer.writtenCount
import com.nivy.insights.answer.writtenShare
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.ui.component.GroupTitle
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.InfoRows
import com.nivy.wallet.ui.theme.modal.ModalTitle
import com.nivy.wallet.ui.theme.modal.NivyModal
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.unbroken
import java.time.LocalDate

/** A group of What's sent: its [title], the grey [lines] under it where it needs any, and its [rows]. */
@Immutable
internal data class SentGroup(val title: String, val lines: List<String>, val rows: List<SentRow>)

/**
 * A row of What's sent: what it is, its value as the phone shows it, and a grey [note]. A title that [wraps],
 * as a question does, is whole, however long.
 */
@Immutable
internal data class SentRow(
    val title: String,
    val value: String,
    val note: String? = null,
    val wraps: Boolean = false,
)

/**
 * What's sent, a sheet with only its × at the foot, listing the [payload] Get insights sends, and what goes
 * along of the [chat], its turns with their answers whole, by which [totals] the payload's are.
 */
@Composable
internal fun BoxScope.WhatsSentSheet(
    visible: Boolean,
    payload: InsightsPayload?,
    totals: String?,
    chat: List<SavedTurn>,
    periodWords: String,
    dismiss: () -> Unit,
) {
    NivyModal(visible = visible && payload != null, dismiss = dismiss, primaryAction = {}) {
        if (payload != null && totals != null) {
            WhatsSent(payload, periodWords, remember(chat, totals) { GoesAlong(chat, totals) })
        }
    }
}

/**
 * What the [payload] holds, as it goes: the period, a total a day, a month or a year, in the base
 * currency, while the app hides amounts, that they're hidden here and go as they are, that nothing is
 * named, which accounts the totals count, and what had no exchange rate, when anything hadn't; then what
 * [goesAlong] of the chat, the period's groups, and today's after a line that says they're the same whatever
 * the period. A group is left out where it has nothing.
 */
@Composable
internal fun ColumnScope.WhatsSent(payload: InsightsPayload, periodWords: String, goesAlong: GoesAlong) {
    Spacer(Modifier.height(32.dp))
    ModalTitle(text = stringResource(R.string.insights_whats_sent))
    Spacer(Modifier.height(8.dp))
    val lines = listOfNotNull(
        stringResource(R.string.insights_sent_line, periodWords, unitWord(payload.grouping), payload.currency),
        stringResource(R.string.insights_sent_hidden).takeIf { AmountPrivacy.hidden },
        stringResource(R.string.insights_sent_nothing_named),
        accountsLine(payload.accounts),
        missingRatesLine(payload),
    )
    lines.forEachIndexed { i, line ->
        if (i > 0) Spacer(Modifier.height(4.dp))
        SheetLine(line)
    }
    (chatGroups(goesAlong) + periodGroups(payload)).forEach { Group(it) }
    // Today's groups, led by a line that says so, its title close under it.
    Spacer(Modifier.height(32.dp))
    SheetLine(stringResource(R.string.insights_as_of_today))
    todayGroups(payload).forEachIndexed { i, group -> Group(group, top = if (i == 0) 12.dp else 32.dp) }
    Spacer(Modifier.height(24.dp))
}

/**
 * The period's groups, in the order they go: spending and income by bucket, spending by category
 * and its changes from the bucket before the last finished one, habits and budgets. A group with
 * nothing to list is left out.
 */
@Composable
@ReadOnlyComposable
private fun periodGroups(payload: InsightsPayload): List<SentGroup> {
    val unit = unitWord(payload.grouping)
    return listOfNotNull(
        bucketsGroup(stringResource(R.string.insights_spending_by, unit), payload, payload.spending),
        bucketsGroup(stringResource(R.string.insights_income_by, unit), payload, payload.income),
        categoriesGroup(payload, unit),
        payload.changes?.let { changesGroup(it, payload.currency) },
        payload.habits?.let { habitsGroup(it, payload.currency, unit) },
        payload.budgets?.let { budgetsGroup(it, payload.currency, unit) },
    )
}

/**
 * Today's groups, the same whatever the period, in the order they go: this month so far, the
 * categories' changes over the months before it, its salary split, planned payments and the
 * balance they lead to by the month's last day, loans and the balance. A group with nothing to list
 * is left out.
 */
@Composable
@ReadOnlyComposable
private fun todayGroups(payload: InsightsPayload): List<SentGroup> = listOfNotNull(
    soFarGroup(payload.soFar, payload.currency),
    payload.shifts?.let { shiftsGroup(it, payload.currency) },
    payload.split?.let { splitGroup(it, payload.currency) },
    plannedGroup(payload.planned, payload.ahead, payload.currency),
    payload.loans?.let { loansGroup(it, payload.currency) },
    balanceGroup(payload.balance, payload.currency),
)

// A group: its title, 32 dp under what's above it or [top] under a line that leads it, its grey
// lines, 4 dp apart, and its rows.
@Composable
private fun Group(group: SentGroup, top: Dp = 32.dp) {
    GroupTitle(group.title, top = top)
    group.lines.forEachIndexed { i, line ->
        if (i > 0) Spacer(Modifier.height(4.dp))
        SheetLine(line)
    }
    if (group.lines.isNotEmpty()) Spacer(Modifier.height(12.dp))
    InfoRows(group.rows, Modifier.padding(horizontal = 16.dp)) { row ->
        InfoRow(title = row.title, value = row.value, note = row.note, wrapsTitle = row.wraps)
    }
}

// Which accounts the totals count, by how many: all of them, or those in the balance, of how many,
// with what counts every account. Nothing without an account.
@Composable
@ReadOnlyComposable
private fun accountsLine(accounts: AccountCounts): String? = when {
    accounts.all == 0 -> null
    accounts.inBalance == accounts.all ->
        pluralStringResource(R.plurals.insights_accounts_all, accounts.all, accounts.all)
    accounts.inBalance == 0 -> stringResource(R.string.insights_accounts_none)
    else -> pluralStringResource(
        R.plurals.insights_accounts_some,
        accounts.inBalance,
        accounts.inBalance,
        accounts.all,
    )
}

// What had no exchange rate and counts as nothing, when anything had: how many of the period's
// amounts, in which currencies, and in which buckets; or the currencies alone, when none of the
// period's amounts is in them, but a balance is.
@Composable
@ReadOnlyComposable
private fun missingRatesLine(payload: InsightsPayload): String? {
    val missing = payload.missingRates ?: return null
    val currencies = inWords(missing.currencies)
    val names = payload.buckets.filter { it.key in missing.buckets }.map { it.name }
    if (missing.leftOut == 0 || names.isEmpty()) return stringResource(R.string.insights_no_rate, currencies)
    val where = stringResource(
        if (payload.grouping == InsightsGrouping.Day) R.string.insights_on_days else R.string.insights_in_buckets,
        inWords(names),
    )
    return pluralStringResource(
        R.plurals.insights_left_out_no_rate,
        missing.leftOut,
        missing.leftOut,
        currencies,
        where,
    )
}

// A total a bucket: the one running not finished yet, one the period has only some days of by
// those days.
@Composable
@ReadOnlyComposable
private fun bucketsGroup(title: String, payload: InsightsPayload, values: List<Double>): SentGroup? {
    val rows = payload.buckets.mapIndexed { i, bucket ->
        SentRow(
            title = bucket.name,
            value = shownAmount(values[i], payload.currency),
            note = when {
                !bucket.finished -> stringResource(R.string.insights_not_finished)
                !bucket.whole -> daysOf(bucket.first, bucket.last)
                else -> null
            },
        )
    }
    return SentGroup(title = title, lines = emptyList(), rows = rows).takeIf { rows.isNotEmpty() }
}

// Each category's average a bucket, or its total without a finished bucket; each bucket's goes too.
@Composable
@ReadOnlyComposable
private fun categoriesGroup(payload: InsightsPayload, unit: String): SentGroup? {
    val averages = payload.counted > 0
    val rows = payload.categories.map { category ->
        val value = payload.averageOf(category.values) ?: payload.totalOf(category.values)
        SentRow(title = category.name, value = shownAmount(value, payload.currency))
    }
    return SentGroup(
        title = stringResource(R.string.insights_spending_by_category),
        lines = listOf(
            stringResource(
                if (averages) R.string.insights_on_average_and_each else R.string.insights_in_all_and_each,
                unit,
            ),
        ),
        rows = rows,
    ).takeIf { rows.isNotEmpty() }
}

// Each category's spending in the last finished bucket all in the period, from the one before, with
// its share of the change in spending, where spending changed.
@Composable
@ReadOnlyComposable
private fun changesGroup(changes: CategoryChanges, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.insights_changes_by_category),
    lines = listOf(stringResource(R.string.insights_changes_line, changes.to.name, changes.from.name)),
    rows = changes.items.map { change ->
        val was = shownAmount(change.was, currency)
        SentRow(
            title = change.name,
            value = shownAmount(change.now, currency),
            note = change.share?.let { stringResource(R.string.insights_change_from_share, was, writtenShare(it)) }
                ?: stringResource(R.string.insights_change_from, was),
        )
    },
)

// The period's habits; a line says each bucket's purchases, typical purchase, fixed spending and
// spending by choice go too.
@Composable
@ReadOnlyComposable
private fun habitsGroup(habits: Habits, currency: String, unit: String): SentGroup = SentGroup(
    title = stringResource(R.string.insights_habits),
    lines = listOf(stringResource(R.string.insights_habits_by_bucket, unit)),
    rows = listOfNotNull(
        SentRow(
            title = stringResource(R.string.insights_purchases_by_choice),
            value = writtenCount(habits.purchasesAverage ?: habits.purchases.toDouble()),
            note = if (habits.purchasesAverage != null) {
                stringResource(R.string.insights_on_average, unit)
            } else {
                stringResource(R.string.insights_in_all)
            },
        ),
        habits.typical?.let { SentRow(stringResource(R.string.month_typical_purchase), shownAmount(it, currency)) },
        habits.weekendShare?.let { SentRow(stringResource(R.string.insights_weekends), writtenShare(it)) },
        habits.busiest?.let { SentRow(stringResource(R.string.month_busiest_day), it) },
        SentRow(
            title = stringResource(R.string.month_no_spend_days),
            value = writtenCount(habits.noSpendDays.toDouble()),
            note = pluralStringResource(R.plurals.insights_of_days, habits.trackedDays, habits.trackedDays),
        ),
        SentRow(stringResource(R.string.insights_fixed), shownAmount(habits.fixed, currency)),
        SentRow(stringResource(R.string.insights_by_choice), shownAmount(habits.chosen, currency)),
        habits.biggest?.let {
            SentRow(
                title = stringResource(R.string.trends_biggest_purchase),
                value = shownAmount(it.amount, currency),
                note = stringResource(R.string.insights_day_and_category, it.day, it.category),
            )
        },
    ),
)

// Each budget by its categories' names: what it spent, of what it allows over the period, and in
// how many of the finished months it went over. A line says each one's spending a bucket at a time
// goes too, with its amount a month; another names those with accounts picked, which count only
// those, where there are any.
@Composable
@ReadOnlyComposable
private fun budgetsGroup(budgets: Budgets, currency: String, unit: String): SentGroup {
    val picked = budgets.items.filter { !it.everyAccount }.map { it.name }
    return SentGroup(
        title = stringResource(R.string.budgets),
        lines = listOfNotNull(
            stringResource(R.string.insights_budgets_by_bucket, unit),
            picked.takeIf { it.isNotEmpty() }?.let {
                pluralStringResource(R.plurals.insights_budget_accounts_picked, it.size, inWords(it))
            },
        ),
        rows = budgets.items.map { budget ->
            val limit = shownAmount(budget.limit, currency)
            SentRow(
                title = budget.name,
                value = shownAmount(budget.spent, currency),
                note = if (budgets.months > 0) {
                    pluralStringResource(
                        R.plurals.insights_budget_over,
                        budgets.months,
                        limit,
                        budget.overMonths,
                        budgets.months,
                    )
                } else {
                    stringResource(R.string.insights_budget_of, limit)
                },
            )
        },
    )
}

// This month so far, from its first day to today, and the month before by the same day, where
// there's one to set it against, each with its days. A line says they're purchases, so without
// the loan money the spending by bucket counts.
@Composable
@ReadOnlyComposable
private fun soFarGroup(soFar: SoFar, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.insights_so_far),
    lines = listOf(stringResource(R.string.insights_so_far_purchases)),
    rows = listOfNotNull(
        SentRow(
            title = stringResource(R.string.month_spent),
            value = shownAmount(soFar.spent, currency),
            note = daysOf(soFar.first, soFar.last),
        ),
        soFar.lastMonth?.let {
            SentRow(
                title = stringResource(R.string.insights_last_month_by_same_day),
                value = shownAmount(it.spent, currency),
                note = daysOf(it.first, it.day),
            )
        },
    ),
)

// The categories whose spending changed the most, a month on average over the last 3 full months
// against the 3 before, each from what it was and by how much, or new where it had none before.
@Composable
@ReadOnlyComposable
private fun shiftsGroup(shifts: Shifts, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.insights_shifts),
    lines = listOf(stringResource(R.string.insights_shifts_line, shifts.after.name, shifts.before.name)),
    rows = shifts.items.map { shift ->
        val before = shownAmount(shift.before, currency)
        SentRow(
            title = shift.name,
            value = shownAmount(shift.after, currency),
            // A category with nothing before is new, as Trends says.
            note = shift.change?.let { stringResource(R.string.insights_shift_from_change, before, signedShare(it)) }
                ?: stringResource(R.string.insights_shift_new),
        )
    },
)

// This month's split of the salary, then what's been spent by choice of its spending money, what a
// card charges later in it, how far earlier months went over, where they did, and what's left, below
// zero when they come to more: a day for each day left, or the month's last day.
@Composable
@ReadOnlyComposable
private fun splitGroup(split: SalarySplit, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.buckets_how_split),
    lines = listOf(stringResource(R.string.insights_this_month, split.month)),
    rows = listOfNotNull(
        SentRow(stringResource(R.string.buckets_salary), shownAmount(split.salary, currency)),
        SentRow(stringResource(R.string.buckets_bills), shownAmount(split.bills, currency)),
        SentRow(
            title = stringResource(R.string.buckets_set_aside),
            value = shownAmount(split.setAside, currency),
            note = stringResource(R.string.insights_of_salary, writtenShare(split.setAsideShare)),
        ),
        SentRow(stringResource(R.string.buckets_investments), shownAmount(split.investments, currency)),
        SentRow(stringResource(R.string.buckets_spending_money), shownAmount(split.spendingMoney, currency)),
        SentRow(
            title = stringResource(R.string.insights_spent_by_choice),
            value = shownAmount(split.spent, currency),
            note = split.chargedLater.takeIf { it > 0 }?.let {
                stringResource(R.string.insights_of_it_charged_later, shownAmount(it, currency))
            },
        ),
        split.over?.let { SentRow(overTitle(it), shownAmount(it.amount, currency)) },
        SentRow(
            title = stringResource(R.string.insights_left),
            value = shownAmount(split.left, currency),
            note = split.leftADay?.let {
                pluralStringResource(
                    R.plurals.insights_a_day_for_days_left,
                    split.daysLeft,
                    shownAmount(it, currency),
                    split.daysLeft,
                )
            } ?: stringResource(R.string.buckets_last_day),
        ),
    ),
)

/** The months that went [over] by name: "Over in November", or "Over from June to November". */
@Composable
@ReadOnlyComposable
internal fun overTitle(over: MonthsOver): String = stringResource(
    if (over.first == over.last) R.string.buckets_over_in_parts else R.string.insights_over_from,
    over.name,
)

// What's planned from tomorrow to the month's end: going out, and coming in, each how many; then
// the balance on its last day, counting only what's planned and what's charged later, and the
// lowest it goes before then, on its day, where it dips below today's. Nothing when neither goes.
@Composable
@ReadOnlyComposable
private fun plannedGroup(planned: Planned?, ahead: BalanceAhead?, currency: String): SentGroup? {
    val until = planned?.until ?: ahead?.until ?: return null
    return SentGroup(
        title = stringResource(R.string.planned_payments_inline),
        lines = listOf(stringResource(R.string.insights_from_tomorrow_to, until)),
        rows = listOfNotNull(
            planned?.takeIf { it.outCount > 0 }?.let {
                SentRow(
                    title = stringResource(R.string.expenses),
                    value = shownAmount(it.outTotal, currency),
                    note = pluralStringResource(R.plurals.month_planned_payments, it.outCount, it.outCount),
                )
            },
            planned?.takeIf { it.inCount > 0 }?.let {
                SentRow(
                    title = stringResource(R.string.income),
                    value = shownAmount(it.inTotal, currency),
                    note = pluralStringResource(R.plurals.month_planned_payments, it.inCount, it.inCount),
                )
            },
            ahead?.let {
                SentRow(
                    title = stringResource(R.string.insights_balance_on, it.until),
                    value = shownAmount(it.end, currency),
                    note = stringResource(R.string.insights_before_other_spending),
                )
            },
            ahead?.lowest?.let {
                SentRow(
                    title = stringResource(R.string.insights_lowest_ahead),
                    value = shownAmount(it.amount, currency),
                    note = it.day,
                )
            },
        ),
    )
}

@Composable
@ReadOnlyComposable
private fun loansGroup(loans: OpenLoans, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.loans),
    lines = emptyList(),
    rows = listOfNotNull(
        SentRow(
            title = stringResource(R.string.loans_you_owe),
            value = shownAmount(loans.owe, currency),
            note = pluralStringResource(R.plurals.insights_loans_count, loans.oweCount, loans.oweCount),
        ).takeIf { loans.oweCount > 0 },
        SentRow(
            title = stringResource(R.string.loans_you_are_owed),
            value = shownAmount(loans.owed, currency),
            note = pluralStringResource(R.plurals.insights_loans_count, loans.owedCount, loans.owedCount),
        ).takeIf { loans.owedCount > 0 },
    ),
)

// The balance of the accounts in it, then, where the Balance page works it out, the spending a
// month it's set against and how long it lasts at that.
@Composable
@ReadOnlyComposable
private fun balanceGroup(balance: Balance, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.month_balance),
    lines = emptyList(),
    rows = listOfNotNull(
        SentRow(stringResource(R.string.active_balance), shownAmount(balance.now, currency)),
        balance.runway?.let {
            SentRow(
                title = stringResource(R.string.insights_spending_a_month),
                value = shownAmount(it.monthly, currency),
                note = pluralStringResource(R.plurals.month_lasts_average, it.over, it.over),
            )
        },
        balance.runway?.let {
            SentRow(
                title = stringResource(R.string.month_money_lasts),
                value = stringResource(R.string.insights_months, monthsText(it.months)),
            )
        },
    ),
)

// The days from [first] to [last], as a range of days is written.
@Composable
@ReadOnlyComposable
private fun daysOf(first: LocalDate, last: LocalDate): String {
    val converter = LocalTimeConverter.current
    val range = with(converter) {
        FromToTimeRange(from = first.atStartOfDay().toUTC(), to = last.atStartOfDay().toUTC())
    }
    return range.toDisplay(LocalTimeFormatter.current)
}

// A change as a percent to its tenth, with its sign: "+51.2%", "-6.5%".
private fun signedShare(change: Double): String = if (change > 0) "+${writtenShare(change)}" else writtenShare(change)

// Names in words, each kept whole: "October and November", or the first three and how many more,
// "Nov 4, Nov 6, Nov 9 and 2 more".
@Composable
@ReadOnlyComposable
private fun inWords(names: List<String>): String {
    val kept = names.map { it.unbroken() }
    val more = kept.size - Named
    val listed = if (more > 0) kept.take(Named) else kept.dropLast(1)
    val list = listed.reduceOrNull { all, name -> stringResource(R.string.buckets_list_more, all, name) }
    return when {
        list == null -> kept.firstOrNull().orEmpty()
        more > 0 -> stringResource(R.string.insights_list_and_more, list, more)
        else -> stringResource(R.string.buckets_list_last, list, kept.last())
    }
}

// A grey line under the sheet's title or a group's, or over today's groups.
@Composable
private fun SheetLine(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
    )
}

// The most names written out in a list, before how many more there are.
private const val Named = 3
