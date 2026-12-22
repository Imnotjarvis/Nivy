package com.nivy.home

import androidx.compose.runtime.Immutable
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.home.customerjourney.CustomerJourneyCardModel
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.DueSection
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import kotlinx.collections.immutable.ImmutableList
import java.math.BigDecimal

@Immutable
data class HomeState(

    val period: TimePeriod,
    // The period whose content the state holds in full, or null while another month's content is on
    // its way, the state then a mix of two.
    val contentPeriod: TimePeriod?,
    val baseData: AppBaseData,

    val history: ImmutableList<TransactionHistoryItem>,
    // Whether the month's transactions, its totals and the balance were loaded yet: until then,
    // they're only empty, and show nothing.
    val historyLoaded: Boolean = false,
    val stats: IncomeExpensePair,
    val statsLoaded: Boolean = false,
    // What's left to spend a day, on the running month alone, with a salary to split in Budgets, and
    // whether Settings has it shown under the month's cash flow.
    val leftADay: LeftADay? = null,
    val showsLeftADay: Boolean = true,

    val balance: BigDecimal,
    val balanceLoaded: Boolean = false,

    val upcoming: DueSection,
    val overdue: DueSection,

    val customerJourneyCards: ImmutableList<CustomerJourneyCardModel>,
    val hideBalance: Boolean,
    val hideIncome: Boolean,
    val shouldShowAccountSpecificColorInTransactions: Boolean,
    val compactTransactions: Boolean = false,
    // Whether quick access has Insights: once an OpenRouter key has been added.
    val insights: Boolean = false,
)
