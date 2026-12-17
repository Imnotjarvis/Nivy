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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.domain.usecase.insights.Balance
import com.nivy.domain.usecase.insights.Budgets
import com.nivy.domain.usecase.insights.Habits
import com.nivy.domain.usecase.insights.InsightsBucket
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.OpenLoans
import com.nivy.domain.usecase.insights.Planned
import com.nivy.domain.usecase.insights.SalarySplit
import com.nivy.domain.usecase.insights.monthsText
import com.nivy.insights.answer.writtenAmount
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
import java.util.UUID

/** A group of What's sent: its [title], a grey [line] under it where it needs one, and its [rows]. */
@Immutable
internal data class SentGroup(val title: String, val line: String?, val rows: List<SentRow>)

/** A row of What's sent: what it is, its value as the phone writes it, and a grey [note]. */
@Immutable
internal data class SentRow(val title: String, val value: String, val note: String? = null)

/** What's sent, a sheet with only its × at the foot, listing the [payload] Get insights sends. */
@Composable
internal fun BoxScope.WhatsSentSheet(
    visible: Boolean,
    payload: InsightsPayload?,
    periodWords: String,
    dismiss: () -> Unit,
) {
    NivyModal(id = SentSheetId, visible = visible && payload != null, dismiss = dismiss, primaryAction = {}) {
        if (payload != null) WhatsSent(payload, periodWords)
    }
}

/**
 * What the [payload] holds, as it goes: the period, a total a day, a month or a year, in the base
 * currency, and that nothing is named; then group by group, each left out where it has nothing.
 */
@Composable
internal fun ColumnScope.WhatsSent(payload: InsightsPayload, periodWords: String) {
    Spacer(Modifier.height(32.dp))
    ModalTitle(text = stringResource(R.string.insights_whats_sent))
    Spacer(Modifier.height(8.dp))
    SheetLine(stringResource(R.string.insights_sent_line, periodWords, unitWord(payload.grouping), payload.currency))
    Spacer(Modifier.height(4.dp))
    SheetLine(stringResource(R.string.insights_sent_nothing_named))
    sentGroups(payload).forEach { group ->
        GroupTitle(group.title)
        group.line?.let {
            SheetLine(it)
            Spacer(Modifier.height(12.dp))
        }
        InfoRows(group.rows, Modifier.padding(horizontal = 16.dp)) { row ->
            InfoRow(title = row.title, value = row.value, note = row.note)
        }
    }
    Spacer(Modifier.height(24.dp))
}

/**
 * The [payload]'s groups, in the order they go: spending and income by bucket, spending by
 * category, habits, budgets, the salary split, planned payments, loans and the balance. A group
 * with nothing to list is left out.
 */
@Composable
@ReadOnlyComposable
internal fun sentGroups(payload: InsightsPayload): List<SentGroup> {
    val unit = unitWord(payload.grouping)
    return listOfNotNull(
        bucketsGroup(stringResource(R.string.insights_spending_by, unit), payload, payload.spending),
        bucketsGroup(stringResource(R.string.insights_income_by, unit), payload, payload.income),
        categoriesGroup(payload, unit),
        payload.habits?.let { habitsGroup(it, payload.currency, unit) },
        payload.budgets?.let { budgetsGroup(it, payload.currency) },
        payload.split?.let { splitGroup(it, payload.currency) },
        payload.planned?.let { plannedGroup(it, payload.currency) },
        payload.loans?.let { loansGroup(it, payload.currency) },
        balanceGroup(payload.balance, payload.currency),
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
            value = writtenAmount(values[i], payload.currency),
            note = when {
                !bucket.finished -> stringResource(R.string.insights_not_finished)
                !bucket.whole -> daysOf(bucket)
                else -> null
            },
        )
    }
    return SentGroup(title = title, line = null, rows = rows).takeIf { rows.isNotEmpty() }
}

// Each category's average a bucket, or its total without a finished bucket; each bucket's goes too.
@Composable
@ReadOnlyComposable
private fun categoriesGroup(payload: InsightsPayload, unit: String): SentGroup? {
    val averages = payload.counted > 0
    val rows = payload.categories.map { category ->
        val value = payload.averageOf(category.values) ?: payload.totalOf(category.values)
        SentRow(title = category.name, value = writtenAmount(value, payload.currency))
    }
    return SentGroup(
        title = stringResource(R.string.insights_spending_by_category),
        line = stringResource(
            if (averages) R.string.insights_on_average_and_each else R.string.insights_in_all_and_each,
            unit,
        ),
        rows = rows,
    ).takeIf { rows.isNotEmpty() }
}

@Composable
@ReadOnlyComposable
private fun habitsGroup(habits: Habits, currency: String, unit: String): SentGroup = SentGroup(
    title = stringResource(R.string.insights_habits),
    line = null,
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
        habits.typical?.let { SentRow(stringResource(R.string.month_typical_purchase), writtenAmount(it, currency)) },
        habits.weekendShare?.let { SentRow(stringResource(R.string.insights_weekends), writtenShare(it)) },
        habits.busiest?.let { SentRow(stringResource(R.string.month_busiest_day), it) },
        SentRow(
            title = stringResource(R.string.month_no_spend_days),
            value = writtenCount(habits.noSpendDays.toDouble()),
            note = pluralStringResource(R.plurals.insights_of_days, habits.trackedDays, habits.trackedDays),
        ),
        SentRow(stringResource(R.string.insights_fixed), writtenAmount(habits.fixed, currency)),
        SentRow(stringResource(R.string.insights_by_choice), writtenAmount(habits.chosen, currency)),
        habits.biggest?.let {
            SentRow(
                title = stringResource(R.string.trends_biggest_purchase),
                value = writtenAmount(it.amount, currency),
                note = stringResource(R.string.insights_day_and_category, it.day, it.category),
            )
        },
    ),
)

// Each budget by its categories' names: what it spent, of what it allows over the period, and in
// how many of the finished months it went over.
@Composable
@ReadOnlyComposable
private fun budgetsGroup(budgets: Budgets, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.budgets),
    line = null,
    rows = budgets.items.map { budget ->
        val limit = writtenAmount(budget.limit, currency)
        SentRow(
            title = budget.name,
            value = writtenAmount(budget.spent, currency),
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

@Composable
@ReadOnlyComposable
private fun splitGroup(split: SalarySplit, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.buckets_how_split),
    line = stringResource(R.string.insights_this_month, split.month),
    rows = listOf(
        SentRow(stringResource(R.string.buckets_salary), writtenAmount(split.salary, currency)),
        SentRow(stringResource(R.string.buckets_bills), writtenAmount(split.bills, currency)),
        SentRow(
            title = stringResource(R.string.buckets_set_aside),
            value = writtenAmount(split.setAside, currency),
            note = stringResource(R.string.insights_of_salary, writtenShare(split.setAsideShare)),
        ),
        SentRow(stringResource(R.string.buckets_investments), writtenAmount(split.investments, currency)),
        SentRow(stringResource(R.string.buckets_spending_money), writtenAmount(split.spendingMoney, currency)),
    ),
)

// What's planned from tomorrow to the month's end: going out, and coming in, each how many.
@Composable
@ReadOnlyComposable
private fun plannedGroup(planned: Planned, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.planned_payments_inline),
    line = stringResource(R.string.insights_from_tomorrow_to, planned.until),
    rows = listOfNotNull(
        SentRow(
            title = stringResource(R.string.expenses),
            value = writtenAmount(planned.outTotal, currency),
            note = pluralStringResource(R.plurals.month_planned_payments, planned.outCount, planned.outCount),
        ).takeIf { planned.outCount > 0 },
        SentRow(
            title = stringResource(R.string.income),
            value = writtenAmount(planned.inTotal, currency),
            note = pluralStringResource(R.plurals.month_planned_payments, planned.inCount, planned.inCount),
        ).takeIf { planned.inCount > 0 },
    ),
)

@Composable
@ReadOnlyComposable
private fun loansGroup(loans: OpenLoans, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.loans),
    line = null,
    rows = listOfNotNull(
        SentRow(
            title = stringResource(R.string.loans_you_owe),
            value = writtenAmount(loans.owe, currency),
            note = pluralStringResource(R.plurals.insights_loans_count, loans.oweCount, loans.oweCount),
        ).takeIf { loans.oweCount > 0 },
        SentRow(
            title = stringResource(R.string.loans_you_are_owed),
            value = writtenAmount(loans.owed, currency),
            note = pluralStringResource(R.plurals.insights_loans_count, loans.owedCount, loans.owedCount),
        ).takeIf { loans.owedCount > 0 },
    ),
)

@Composable
@ReadOnlyComposable
private fun balanceGroup(balance: Balance, currency: String): SentGroup = SentGroup(
    title = stringResource(R.string.month_balance),
    line = null,
    rows = listOf(
        SentRow(
            title = stringResource(R.string.insights_all_accounts_today),
            value = writtenAmount(balance.now, currency),
            note = balance.monthsCovered?.let { stringResource(R.string.insights_months_covered, monthsText(it)) },
        ),
    ),
)

// The days of a bucket the period has only some of, as a range of days is written.
@Composable
@ReadOnlyComposable
private fun daysOf(bucket: InsightsBucket): String {
    val converter = LocalTimeConverter.current
    val range = with(converter) {
        FromToTimeRange(from = bucket.first.atStartOfDay().toUTC(), to = bucket.last.atStartOfDay().toUTC())
    }
    return range.toDisplay(LocalTimeFormatter.current)
}

// A grey line under the sheet's title or a group's.
@Composable
private fun SheetLine(text: String) {
    Text(
        modifier = Modifier.padding(horizontal = 24.dp),
        text = text,
        style = MaterialTheme.typography.bodyMedium.copy(color = Gray),
    )
}

private val SentSheetId: UUID = UUID.randomUUID()
