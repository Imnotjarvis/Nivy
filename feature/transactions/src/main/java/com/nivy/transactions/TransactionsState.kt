package com.nivy.transactions

import androidx.compose.runtime.Immutable
import com.nivy.data.model.Account
import com.nivy.data.model.AccountValue
import com.nivy.data.model.Category
import com.nivy.data.model.Transaction
import com.nivy.transactions.investment.ValueHistory
import com.nivy.transactions.investment.YearReturn
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant

@Immutable
data class TransactionsState(
    val period: TimePeriod,
    // The period whose content the state holds, or null when that isn't the page's: while another
    // month's is on its way, and before the page's first.
    val contentPeriod: TimePeriod?,
    val baseCurrency: String,
    val currency: String,
    val categories: ImmutableList<Category>,
    val accounts: ImmutableList<Account>,
    val account: Account?,
    val category: Category?,
    val balance: Double,
    val balanceBaseCurrency: Double?,
    val income: Double,
    val expenses: Double,
    val initWithTransactions: Boolean,
    val treatTransfersAsIncomeExpense: Boolean,
    val history: ImmutableList<TransactionHistoryItem>,
    val upcoming: ImmutableList<Transaction>,
    val upcomingExpanded: Boolean,
    val upcomingIncome: Double,
    val upcomingExpenses: Double,
    val overdue: ImmutableList<Transaction>,
    val overdueExpanded: Boolean,
    val overdueIncome: Double,
    val overdueExpenses: Double,
    val enableDeletionButton: Boolean,
    val skipAllModalVisible: Boolean,
    val deleteModalVisible: Boolean,
    // The account's dialog, open on it; null while it's closed.
    val accountModalData: AccountModalData? = null,
    val savingAccount: Boolean = false,
    // The names of the budgets of this account or category alone: they're deleted with it.
    val budgetsDeletedToo: ImmutableList<String> = persistentListOf(),
    val choosePeriodModal: ChoosePeriodModalData?,
    val showAccountColorsInTransactions: Boolean,
    val compactTransactions: Boolean = false,
    // An investment account's money in, gain and values; null for other accounts and categories.
    val investment: InvestmentData? = null,
    val valuesExpanded: Boolean = true,
    // The period's money in and out added up, under its switcher; null while nothing moved in it.
    val periodChart: PeriodChart? = null,
    val periodChartExpanded: Boolean = true,
    // An account's balance over its next 30 days; null on other pages, or with nothing scheduled.
    val nextDays: NextDays? = null,
)

/**
 * @property invested the money put in and invested: what the account's transactions add up to,
 * less its [cash].
 * @property gain how much more (or less) it's worth; null before a value was entered.
 * @property cash the money put in that isn't invested, when the last value has some cash.
 * @property values the values entered, the latest first.
 * @property chart the value and the money invested at the end of each of the last months, from the
 * one of the first value; the current month's now.
 * @property history the values entered and the money moved in and out, by when, which its graph draws; null
 * before a value was entered.
 * @property yearly what the money invested returned a year, 0.1 for 10%; null until the account is a year old.
 * @property years its return by year, the latest first.
 */
@Immutable
data class InvestmentData(
    val invested: Double,
    val gain: Double?,
    val cash: Double?,
    val transfersIn: Int,
    val values: ImmutableList<ValueEntry>,
    val chart: ImmutableList<ValuePoint> = persistentListOf(),
    val history: ValueHistory? = null,
    val yearly: Double? = null,
    val years: ImmutableList<YearReturn> = persistentListOf(),
)

/** A [month]'s value and the money invested at its end. */
@Immutable
data class ValuePoint(
    val month: Month,
    val value: Double,
    val invested: Double,
)

/**
 * A [value] entered, and what changed [since] the one before it, null for the first.
 *
 * @property invested the money invested by then: put in, less the value's cash.
 * @property moved the money that moved in since the one before, less what moved out.
 * @property change how much more the gain is than at the one before, less below zero; the first's whole gain.
 */
@Immutable
data class ValueEntry(
    val value: AccountValue,
    val invested: Double,
    val since: Instant?,
    val moved: Double,
    val change: Double,
)
