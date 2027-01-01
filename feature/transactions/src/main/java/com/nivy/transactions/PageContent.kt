package com.nivy.transactions

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.Transaction
import com.nivy.navigation.BudgetPage
import com.nivy.navigation.TransactionsScreen
import com.nivy.transactions.investment.ValueRange
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job

/** An account's or a category's page, from its opening as [screen] until Back leaves it. */
@Stable
internal class OpenPage(val screen: TransactionsScreen, period: TimePeriod) {
    /** The period picked, whose content may still be on its way. */
    var period by mutableStateOf(period)

    /** Written whole, once all of it is read. */
    var content by mutableStateOf(PageContent())
    var reading: Job? = null

    /** The range an investment's value is drawn over, and the last period of one's own picked for it. */
    var valueRange by mutableStateOf<ValueRange>(ValueRange.All)
    var valuePeriod by mutableStateOf<TimePeriod?>(null)

    /** Whether all of an investment's values are listed, once asked for. */
    var allValuesShown by mutableStateOf(false)

    /** The account's dialog, until it's closed or what's in it is saved, and whether a save of it runs. */
    var accountModalData by mutableStateOf<AccountModalData?>(null)
    var savingAccount by mutableStateOf(false)
}

/**
 * What an account's or a category's page shows of [period]; of none before the first is read. It's one
 * value, read in full before any of it shows: a part that came later would move what's already drawn
 * under it.
 */
@Immutable
data class PageContent(
    val period: TimePeriod? = null,
    val baseCurrency: String = "",
    val currency: String = "",
    val categories: ImmutableList<Category> = persistentListOf(),
    val accounts: ImmutableList<Account> = persistentListOf(),
    val initWithTransactions: Boolean = false,
    val treatTransfersAsIncomeExpense: Boolean = false,
    val account: Account? = null,
    val creditCards: ImmutableList<CreditCard> = persistentListOf(),
    val category: Category? = null,
    val balance: Double = 0.0,
    val balanceBaseCurrency: Double? = null,
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    val upcoming: Due = Due(),
    val overdue: Due = Due(),
    val history: ImmutableList<TransactionHistoryItem> = persistentListOf(),
    // An investment account's money in, gain and values; null for other accounts and categories.
    val investment: InvestmentData? = null,
    // The period's money in and out added up, under its switcher; null while nothing moved in it.
    val chart: PeriodChart? = null,
    // An account's balance over its next 30 days; null on a category's or a budget's page, or with nothing scheduled.
    val nextDays: NextDays? = null,
)

/** The due [transactions] a page lists, and what they bring in and take out. */
@Immutable
data class Due(
    val transactions: ImmutableList<Transaction> = persistentListOf(),
    val income: Double = 0.0,
    val expenses: Double = 0.0,
)

/** The [transactions] due, as [total] adds them up. */
internal suspend fun dueOf(transactions: List<Transaction>, total: suspend (List<Transaction>) -> Double) = Due(
    transactions = transactions.toImmutableList(),
    income = total(transactions.filterIsInstance<Income>()),
    expenses = total(transactions.filterIsInstance<Expense>()),
)

/** The period a budget's page covers, which pages opened from it keep to: its range. */
internal fun BudgetPage.period() = TimePeriod(fromToRange = FromToTimeRange(range.from, range.to))
