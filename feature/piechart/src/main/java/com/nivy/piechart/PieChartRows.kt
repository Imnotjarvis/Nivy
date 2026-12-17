package com.nivy.piechart

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.base.time.TimeConverter
import com.nivy.design.system.colors.Gray
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.readableOn
import com.nivy.design.system.shapes.nestedShape
import com.nivy.navigation.BudgetPage
import com.nivy.navigation.Navigation
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.domain.pure.data.monthsIn
import com.nivy.wallet.ui.component.BudgetBar
import com.nivy.wallet.ui.component.BudgetLine
import com.nivy.wallet.ui.component.InfoRow
import com.nivy.wallet.ui.component.percentTenths
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.component.transaction.panelPiece
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.utils.amountAndCode

// How far a row keeps inside the rows' panel, at its sides and, first or last, its top or bottom:
// the chosen row's accent stands this far in.
private val RowInset = 8.dp

/**
 * Each account's row, a piece of one panel, with its share of what the accounts paid, or took in,
 * together, drawn with [modifier]. A tap opens the account.
 */
internal fun LazyListScope.accountRows(
    state: PieChartStatisticState,
    modifier: Modifier,
    nav: Navigation,
) {
    val amounts = state.accountAmounts.map { it.amount }
    val tenths = shareTenths(amounts, total = amounts.sum())
    val last = state.accountAmounts.lastIndex
    itemsIndexed(
        items = state.accountAmounts,
        key = { _, item -> "account ${item.account.id.value}" },
    ) { index, item ->
        ShareRow(
            name = item.account.name.value,
            color = accountColor(item.account),
            amount = item.amount,
            currency = state.baseCurrency,
            tenths = tenths[index],
            chosen = state.selectedAccount == item.account,
            piece = PanelPiece(first = index == 0, last = index == last),
            modifier = modifier,
        ) {
            nav.navigateTo(TransactionsScreen(accountId = item.account.id.value, budgetPage = state.budgetPage))
        }
    }
}

/**
 * Each category's row with something spent or earned, a piece of one panel, drawn with [modifier].
 * A tap opens the category's transactions of the chart.
 */
internal fun LazyListScope.categoryRows(
    state: PieChartStatisticState,
    modifier: Modifier,
    nav: Navigation,
) {
    val amounts = state.categoryAmounts.map { it.amount }
    val tenths = shareTenths(amounts, total = state.totalAmount)
    items(
        items = panelRows(amounts),
        key = { row -> state.categoryAmounts[row.index].category?.id?.value ?: "unspecified" },
    ) { row ->
        val item = state.categoryAmounts[row.index]
        ShareRow(
            name = item.category?.name?.value ?: stringResource(R.string.unspecified),
            color = categoryColor(item.category),
            amount = item.amount,
            currency = state.baseCurrency,
            tenths = tenths[row.index],
            chosen = state.selectedCategory != null && item.category == state.selectedCategory.category,
            piece = row.piece,
            modifier = modifier,
        ) {
            nav.navigateTo(
                TransactionsScreen(
                    categoryId = item.category?.id?.value,
                    unspecifiedCategory = item.isCategoryUnspecified,
                    accountIdFilterList = state.accountIdFilterList,
                    transactions = item.associatedTransactions,
                    budgetPage = state.budgetPage,
                )
            )
        }
    }
}

/** A part's row: the part at [index] of the chart's list, and its [piece] of the rows' panel. */
internal data class PanelRow(val index: Int, val piece: PanelPiece)

/**
 * The rows of a chart's parts, of [amounts], on their panel, in the parts' order: a row for each part
 * with something in it, the first rounding the panel's top and the last its bottom, a row alone both.
 * With nothing in any part, there are none.
 */
internal fun panelRows(amounts: List<Double>): List<PanelRow> {
    val shown = amounts.indices.filter { amounts[it] != 0.0 }
    return shown.mapIndexed { place, index ->
        PanelRow(index = index, piece = PanelPiece(first = place == 0, last = place == shown.lastIndex))
    }
}

// A slice's row: a dot in its color, its name, whole, its amount and its share, in [tenths] of a
// percent, the list's rounded together ([shareTenths]). While its slice is picked, the row is
// chosen: filled with the accent inside the panel, a tick in its dot's place, its text readable on
// it. Each row answers a tap across 48 dp, so rows stand that far apart.
@Composable
private fun ShareRow(
    name: String,
    color: Color,
    amount: Double,
    currency: String,
    tenths: Int,
    chosen: Boolean,
    piece: PanelPiece,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val text = if (chosen) readableOn(Nivy) else MaterialTheme.colorScheme.onSurface
    val shape = nestedShape(RowInset)
    Box(
        modifier = modifier
            .panelPiece(piece, MaterialTheme.colorScheme.surfaceVariant)
            .padding(top = if (piece.first) RowInset else 0.dp, bottom = if (piece.last) RowInset else 0.dp)
            .padding(horizontal = RowInset)
            .clip(shape)
            .background(if (chosen) Nivy else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = RowInset),
        contentAlignment = Alignment.CenterStart,
    ) {
        InfoRow(
            title = name,
            value = amountAndCode(amount, currency),
            modifier = Modifier.padding(vertical = 12.dp),
            dot = color,
            ticked = chosen,
            titleColor = text,
            valueColor = text,
            trailing = percentTenths(tenths),
            trailingColor = if (chosen) text else Gray,
            wrapsTitle = true,
        )
    }
}

/**
 * A budget's page under its name and period: what was spent, under a small grey "Spent", its bar
 * against what the budget allows over the period ([limit]), and a line with that at the start and
 * what's left, or how much it's over, at the end. The text keeps the page's edges, 24 dp, and the
 * bar a block's, 16 dp.
 */
@Composable
internal fun BudgetSpent(
    budgetPage: BudgetPage,
    spent: Double,
    currency: String,
    modifier: Modifier = Modifier,
) {
    val limit = budgetPage.limit(LocalTimeConverter.current, LocalPeriodState.current.startDayOfMonth)
    Column(modifier) {
        Spacer(Modifier.height(16.dp))
        Text(
            modifier = Modifier.padding(horizontal = 24.dp),
            text = stringResource(R.string.month_spent),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
        )
        BalanceRow(
            modifier = Modifier.padding(horizontal = 24.dp),
            currency = currency,
            balance = spent,
        )
        Spacer(Modifier.height(12.dp))
        BudgetBar(spent = spent, limit = limit, modifier = Modifier.padding(horizontal = 8.dp), onPage = true)
        Spacer(Modifier.height(8.dp))
        BudgetLine(
            start = stringResource(R.string.budget_page_of, amountAndCode(limit, currency)),
            spent = spent,
            limit = limit,
            currency = currency,
            background = MaterialTheme.colorScheme.background,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
    }
}

/**
 * What the page's budget allows over its period: its amount a month, for each of the period's months
 * as Budgets' range counts them from the day they start on, [startDayOfMonth], a month the period cuts
 * for the share of its days in it. Over a single month, the budget's amount.
 */
internal fun BudgetPage.limit(converter: TimeConverter, startDayOfMonth: Int): Double = with(converter) {
    budget.amount.value * monthsIn(range.from.toLocalDate(), range.to.toLocalDate(), startDayOfMonth)
}
