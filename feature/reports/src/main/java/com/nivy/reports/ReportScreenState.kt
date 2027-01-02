package com.nivy.reports

import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.Tag
import com.nivy.data.model.Transaction
import com.nivy.reports.usecase.ReportCharts
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.utils.AmountKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.*

data class ReportScreenState(
    val baseCurrency: String = "",
    val balance: Double = 0.0,
    val income: Double = 0.0,
    val expenses: Double = 0.0,
    // What transfers brought into the report's accounts and took out of them, in the base currency:
    // the cash flow counts them whether or not the totals do.
    val transfersIn: Double = 0.0,
    val transfersOut: Double = 0.0,
    val charts: ReportCharts = ReportCharts(),
    val upcomingIncome: Double = 0.0,
    val upcomingExpenses: Double = 0.0,
    val overdueIncome: Double = 0.0,
    val overdueExpenses: Double = 0.0,
    val history: ImmutableList<TransactionHistoryItem> = persistentListOf(),
    val upcomingTransactions: ImmutableList<Transaction> = persistentListOf(),
    val overdueTransactions: ImmutableList<Transaction> = persistentListOf(),
    val categories: ImmutableList<Category> = persistentListOf(),
    val accounts: ImmutableList<Account> = persistentListOf(),
    val upcomingExpanded: Boolean = false,
    val overdueExpanded: Boolean = false,
    val filter: ReportFilter? = null,
    val loading: Boolean = false,
    val accountIdFilters: ImmutableList<UUID> = persistentListOf(),
    val transactions: ImmutableList<Transaction> = persistentListOf(),
    val filterOverlayVisible: Boolean = false,
    val showTransfersAsIncExpCheckbox: Boolean = false,
    val treatTransfersAsIncExp: Boolean = false,
    val allTags: ImmutableList<Tag> = persistentListOf(),
    val showAccountColorsInTransactions: Boolean = false,
    val compactTransactions: Boolean = false,
) {
    /**
     * A filter is applied and something matched it: paid, upcoming or overdue. Only then are there
     * figures to show, and something to export.
     */
    val hasResults: Boolean
        get() = filter != null &&
            (transactions.isNotEmpty() || upcomingTransactions.isNotEmpty() || overdueTransactions.isNotEmpty())

    /** What the report's total of this [kind] is, to hide it by ([ReportFilter.totalKind]). */
    fun totalKind(kind: AmountKind): AmountKind = filter?.totalKind(kind, categories) ?: kind
}
