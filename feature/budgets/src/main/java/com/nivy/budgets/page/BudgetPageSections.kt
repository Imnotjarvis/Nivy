package com.nivy.budgets.page

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.nivy.design.system.colors.Gray
import com.nivy.navigation.BudgetPage
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.R
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.LocalPeriodState
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.component.BudgetBar
import com.nivy.wallet.ui.component.BudgetLine
import com.nivy.wallet.ui.component.LeftOutNote
import com.nivy.wallet.ui.component.PickedPart
import com.nivy.wallet.ui.component.SharePart
import com.nivy.wallet.ui.component.SharesPanel
import com.nivy.wallet.ui.component.accountColor
import com.nivy.wallet.ui.component.categoryColor
import com.nivy.wallet.ui.component.lines
import com.nivy.wallet.ui.theme.components.BalanceRow
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.amountAndCode
import kotlinx.collections.immutable.toImmutableList

/**
 * What the budget spent, under a small grey "Spent", its bar against what it allows over the period, a
 * line with that at the start and what's left, or how much it's over, at the end, and what's left out of
 * the statistics, if any. The text keeps the page's edges, 24 dp, and the bar a block's, 16 dp. As the
 * header takes the figure in, the figure goes, by [figureAlpha]: the rest scrolls under the header.
 */
@Composable
internal fun BudgetSpent(content: BudgetPageContent, figureAlpha: Float = 1f) {
    val currency = content.baseData.baseCurrency
    Column(Modifier.padding(top = 24.dp)) {
        Text(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .alpha(figureAlpha),
            text = stringResource(R.string.month_spent),
            style = MaterialTheme.typography.bodyMedium.copy(color = Gray, fontWeight = FontWeight.Normal),
        )
        Spacer(Modifier.height(4.dp))
        BalanceRow(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .testTag("budget_page_total")
                .alpha(figureAlpha),
            currency = currency,
            balance = content.spent,
            kind = AmountKind.Spending,
        )
        Spacer(Modifier.height(12.dp))
        BudgetBar(
            spent = content.spent,
            limit = content.limit,
            modifier = Modifier.padding(horizontal = 8.dp),
            onPage = true,
        )
        Spacer(Modifier.height(8.dp))
        BudgetLine(
            start = stringResource(
                R.string.budget_page_of,
                amountAndCode(content.limit, currency, AmountKind.Spending),
            ),
            spent = content.spent,
            limit = content.limit,
            currency = currency,
            background = MaterialTheme.colorScheme.background,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        // Its text at the page's edges, as the note keeps 8 dp in, and as far under as its own lines are.
        LeftOutNote(
            lines = LeftOut(spending = content.leftOut).lines(spending = true),
            currency = currency,
            modifier = Modifier.padding(start = 16.dp, top = 4.dp, end = 16.dp),
        )
    }
}

/**
 * What a whole [state]'s budget spent by category, or by account where that's chosen, the part [picked] on
 * the chart chosen, each opening what it spent there through [open]: the category's expenses, or the
 * account's, of the budget in the period.
 */
@Composable
internal fun Shares(
    state: BudgetPageState,
    picked: PickedPart?,
    onPick: (PickedPart?) -> Unit,
    open: (TransactionsScreen) -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = state.content ?: return
    val budget = state.budget ?: return
    val page = BudgetPage(budget, content.range)
    when (content.splitBy(state.breakdown)) {
        Breakdown.Categories -> {
            val unspecified = stringResource(R.string.unspecified)
            SharesPanel(
                title = stringResource(R.string.buckets_where_it_went),
                legend = content.categories.size.let {
                    pluralStringResource(R.plurals.report_scope_categories, it, it)
                },
                parts = content.categories.map { (category, amount) ->
                    SharePart(
                        id = category?.id?.value,
                        name = category?.name?.value ?: unspecified,
                        color = categoryColor(category),
                        amount = amount,
                    )
                }.toImmutableList(),
                total = content.spent,
                currency = content.baseData.baseCurrency,
                most = R.string.shares_took_the_most,
                picked = picked,
                onPick = onPick,
                onOpen = { index ->
                    val (category, _, expenses) = content.categories[index]
                    open(
                        TransactionsScreen(
                            categoryId = category?.id?.value,
                            unspecifiedCategory = category == null,
                            // The budget's, not those that paid: the month before may have used others.
                            accountIdFilterList = budget.accounts.map { it.value },
                            transactions = expenses,
                            budgetPage = page,
                        )
                    )
                },
                modifier = modifier,
                kind = AmountKind.Spending,
            )
        }

        Breakdown.Accounts -> SharesPanel(
            title = stringResource(R.string.piechart_paid_from),
            legend = content.accounts.size.let { pluralStringResource(R.plurals.report_scope_accounts, it, it) },
            parts = content.accounts.map { (account, amount) ->
                SharePart(account.id.value, account.name.value, accountColor(account), amount)
            }.toImmutableList(),
            total = content.spent,
            currency = content.baseData.baseCurrency,
            most = R.string.shares_paid_the_most,
            picked = picked,
            onPick = onPick,
            onOpen = { index ->
                open(TransactionsScreen(accountId = content.accounts[index].account.id.value, budgetPage = page))
            },
            modifier = modifier,
            kind = AmountKind.Spending,
        )
    }
}

/**
 * What the page calls the [content]'s period in words: a month or all time as its bar does; any other by
 * the first and last days it has, so that the last N say which days they are too.
 */
@Composable
@ReadOnlyComposable
internal fun periodName(content: BudgetPageContent): String = if (content.period.run { month != null || isAllTime }) {
    content.period.toDisplay(
        startDateOfMonth = LocalPeriodState.current.startDayOfMonth,
        timeProvider = LocalTimeProvider.current,
        timeConverter = LocalTimeConverter.current,
        timeFormatter = LocalTimeFormatter.current,
        inSentence = true,
    )
} else {
    FromToTimeRange(content.range.from, content.range.to).toDisplay(LocalTimeFormatter.current)
}
