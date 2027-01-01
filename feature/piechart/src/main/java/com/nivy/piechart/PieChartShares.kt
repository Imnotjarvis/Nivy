package com.nivy.piechart

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.nivy.base.model.TransactionType
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.component.PickedPart
import com.nivy.wallet.ui.component.SharePart
import com.nivy.wallet.ui.component.SharesPanel
import com.nivy.wallet.ui.component.accountColor
import com.nivy.wallet.ui.component.categoryColor
import com.nivy.wallet.ui.component.dayLabel
import com.nivy.wallet.ui.component.monthLabel
import com.nivy.wallet.ui.theme.components.EmptyState
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountKind
import com.nivy.wallet.utils.keptAmount
import com.nivy.wallet.utils.unbroken
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.abs

/**
 * What the page's total splits into, by category or by account as chosen, drawn with [modifier]: a panel
 * with a donut of the parts, the one [picked] on it chosen, a row for each, which opens its transactions,
 * and how the month compares with the one before.
 * With nothing to split, nothing's drawn, or, in a [quiet] month, that there's nothing.
 */
@Composable
internal fun Shares(
    state: PieChartStatisticState,
    picked: PickedPart?,
    onPick: (PickedPart?) -> Unit,
    nav: Navigation,
    modifier: Modifier = Modifier,
) {
    val byAccount = state.breakdown == Breakdown.Accounts
    if (state.quiet) {
        NothingInPeriod(state.transactionType, state.period, modifier)
    } else if ((if (byAccount) state.accountAmounts else state.categoryAmounts).isNotEmpty()) {
        Column(modifier) {
            Spacer(Modifier.height(24.dp))
            if (byAccount) {
                AccountShares(state, picked, onPick, nav)
            } else {
                CategoryShares(state, picked, onPick, nav)
            }
        }
    }
}

// Whether the page's period, loaded, had nothing at all of the type. Not one whose money was all left out
// of the statistics, which the line under the total says, nor a page of the transactions it was given.
private val PieChartStatisticState.quiet: Boolean
    get() = contentPeriod != null && !showCloseButtonOnly && categoryAmounts.isEmpty() && leftOut == 0.0

// Each category's share of the page's total. A tap opens its transactions of the page.
@Composable
private fun CategoryShares(
    state: PieChartStatisticState,
    picked: PickedPart?,
    onPick: (PickedPart?) -> Unit,
    nav: Navigation,
) {
    val amounts = state.categoryAmounts
    val unspecified = stringResource(R.string.unspecified)
    val income = state.transactionType == TransactionType.INCOME
    SharesPanel(
        title = stringResource(if (income) R.string.piechart_where_it_came_from else R.string.buckets_where_it_went),
        legend = pluralStringResource(R.plurals.report_scope_categories, amounts.size, amounts.size),
        parts = amounts.map {
            SharePart(
                id = it.category?.id?.value,
                name = it.category?.name?.value ?: unspecified,
                color = categoryColor(it.category),
                amount = it.amount,
            )
        }.toImmutableList(),
        total = state.totalAmount,
        currency = state.baseCurrency,
        most = if (income) R.string.shares_brought_in_the_most else R.string.shares_took_the_most,
        picked = picked,
        onPick = onPick,
        note = state.change?.let { changeNote(it, state.baseCurrency, state.transactionType.amountKind) },
        kind = state.transactionType.amountKind,
        onOpen = { index ->
            val opened = amounts[index]
            nav.navigateTo(
                TransactionsScreen(
                    categoryId = opened.category?.id?.value,
                    unspecifiedCategory = opened.isCategoryUnspecified,
                    accountIdFilterList = state.accountIdFilterList,
                    transactions = opened.associatedTransactions,
                    withoutPeriod = state.showCloseButtonOnly,
                )
            )
        },
    )
}

// Each account's share of what the accounts paid, or took in, together. A tap opens the account.
@Composable
private fun AccountShares(
    state: PieChartStatisticState,
    picked: PickedPart?,
    onPick: (PickedPart?) -> Unit,
    nav: Navigation,
) {
    val amounts = state.accountAmounts
    val income = state.transactionType == TransactionType.INCOME
    SharesPanel(
        title = stringResource(if (income) R.string.piechart_paid_into else R.string.piechart_paid_from),
        legend = pluralStringResource(R.plurals.report_scope_accounts, amounts.size, amounts.size),
        parts = amounts.map { (account, amount) ->
            SharePart(account.id.value, account.name.value, accountColor(account), amount)
        }.toImmutableList(),
        total = amounts.sumOf { it.amount },
        currency = state.baseCurrency,
        most = if (income) R.string.shares_received_the_most else R.string.shares_paid_the_most,
        picked = picked,
        onPick = onPick,
        note = state.change?.let { changeNote(it, state.baseCurrency, state.transactionType.amountKind) },
        kind = state.transactionType.amountKind,
        onOpen = { index -> nav.navigateTo(TransactionsScreen(accountId = amounts[index].account.id.value)) },
    )
}

/**
 * How the page's month compares with the one before, [change], in [currency]: "86.00 EUR more than in
 * October", or, while it runs, "86.00 EUR more than by Oct 9". One that starts on another day than the 1st
 * has no name, and is "the month before". The amount, hidden by its [kind], stays with its code, and the
 * day with its month.
 */
@Composable
@ReadOnlyComposable
internal fun changeNote(
    change: ChangeFromBefore,
    currency: String,
    kind: AmountKind = AmountKind.Mixed,
): String {
    val sameDay = change.sameDay
    val more = change.amount > 0
    val amount = keptAmount(abs(change.amount), currency, kind)
    return when {
        sameDay != null -> stringResource(
            if (more) R.string.piechart_more_than_by else R.string.piechart_less_than_by,
            amount,
            dayLabel(sameDay).unbroken(),
        )
        LocalPeriodState.current.startDayOfMonth == 1 -> stringResource(
            if (more) R.string.piechart_more_than_in else R.string.piechart_less_than_in,
            amount,
            monthLabel(change.month).unbroken(),
        )
        else -> stringResource(
            if (more) R.string.piechart_more_than_before else R.string.piechart_less_than_before,
            amount,
        )
    }
}

// A period with nothing in it: "Nothing spent in November".
@Composable
private fun NothingInPeriod(type: TransactionType, period: TimePeriod, modifier: Modifier = Modifier) {
    val income = type == TransactionType.INCOME
    EmptyState(
        icon = R.drawable.ic_notransactions_l,
        title = stringResource(if (income) R.string.piechart_no_income else R.string.piechart_no_expenses),
        text = stringResource(
            if (income) R.string.piechart_no_income_in else R.string.piechart_no_expenses_in,
            periodName(period),
        ),
        modifier = modifier,
    )
}

// What goes after "in": a month's name, "the last 3 months" or "all time". Dates, as a range and the
// months that start on another day than the 1st have, don't, and the month's bar already says them.
@Composable
@ReadOnlyComposable
private fun periodName(period: TimePeriod): String {
    val startDay = LocalPeriodState.current.startDayOfMonth
    val named = if (period.month != null) startDay == 1 else period.lastNRange != null || period.isAllTime
    if (!named) return stringResource(R.string.piechart_this_period)
    return period.toDisplay(
        startDateOfMonth = startDay,
        timeProvider = LocalTimeProvider.current,
        timeConverter = LocalTimeConverter.current,
        timeFormatter = LocalTimeFormatter.current,
        inSentence = true,
    )
}
