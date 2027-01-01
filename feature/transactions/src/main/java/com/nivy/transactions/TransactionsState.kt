package com.nivy.transactions

import androidx.compose.runtime.Immutable
import com.nivy.data.model.AccountValue
import com.nivy.transactions.investment.ValueHistory
import com.nivy.transactions.investment.ValueRange
import com.nivy.transactions.investment.YearReturn
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.theme.modal.edit.AccountModalData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant

@Immutable
data class TransactionsState(
    // The period picked, whose content may still be on its way.
    val period: TimePeriod,
    val content: PageContent,
    val upcomingExpanded: Boolean,
    val overdueExpanded: Boolean,
    val deleteModalVisible: Boolean,
    // The account's dialog, open on it; null while it's closed.
    val accountModalData: AccountModalData? = null,
    val savingAccount: Boolean = false,
    // The names of the budgets of this account or category alone: they're deleted with it.
    val budgetsDeletedToo: ImmutableList<String> = persistentListOf(),
    val showAccountColorsInTransactions: Boolean,
    val compactTransactions: Boolean = false,
    // How far back the graph of an investment's value goes, whatever the page's period, and the last period of
    // one's own picked for it; null until one is.
    val valueRange: ValueRange = ValueRange.All,
    val valuePeriod: TimePeriod? = null,
    val valuesExpanded: Boolean = true,
    // Whether its list has every value entered, not the latest alone.
    val allValuesShown: Boolean = false,
    val periodChartExpanded: Boolean = true,
) {
    // The period whose content the state holds, or null when that isn't the page's: while another
    // month's is on its way, and before the page's first.
    val contentPeriod: TimePeriod? get() = content.period.takeIf { it == period }
}

/**
 * @property invested the money put in and invested: what the account's transactions add up to,
 * less its [cash].
 * @property gain how much more (or less) it's worth; null before a value was entered.
 * @property cash the money put in that isn't invested, when the last value has some cash.
 * @property values the values entered, the latest first.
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
    val history: ValueHistory? = null,
    val yearly: Double? = null,
    val years: ImmutableList<YearReturn> = persistentListOf(),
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
