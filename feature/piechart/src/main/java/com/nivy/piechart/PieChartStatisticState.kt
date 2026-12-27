package com.nivy.piechart

import androidx.compose.runtime.Immutable
import com.nivy.base.model.TransactionType
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.theme.modal.ChoosePeriodModalData
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/** The Expenses or the Income page: a period's total of the type, and what it splits into. */
@Immutable
data class PieChartStatisticState(
    val transactionType: TransactionType,
    val period: TimePeriod,
    val baseCurrency: String,
    val totalAmount: Double,
    // Each category with something in it, largest first, and each account in the same way.
    val categoryAmounts: ImmutableList<CategoryAmount>,
    val accountAmounts: ImmutableList<AccountAmount> = persistentListOf(),
    // The accounts the total counts, which a category's page opened from this one keeps to: none when it's
    // all of them.
    val accountIdFilterList: ImmutableList<UUID>,
    // Whether the page is of the transactions it was given, whose period can't change: no month's bar, nor
    // on a category's page opened from this one.
    val showCloseButtonOnly: Boolean,
    val choosePeriodModal: ChoosePeriodModalData?,
    // What the page splits the total by. The toggle shows where it covers more than one account and any
    // of them has something: otherwise there's nothing to split by account.
    val breakdown: Breakdown = Breakdown.Categories,
    val showBreakdownToggle: Boolean = false,
    // How the month compares with the one before; null where there's nothing to compare.
    val change: ChangeFromBefore? = null,
    // The [period], unless it's one left since: what the state holds, from the last time the screen
    // showed, isn't then what it's about to show.
    val contentPeriod: TimePeriod? = period,
    // The page whose total the state holds: null until one's is loaded.
    val contentScreen: PieChartStatisticScreen? = null,
    // Whether the page still waits for all it shows, holding nothing of its own.
    val waiting: Boolean = false,
    // What the [totalAmount] leaves out: the shown type's transactions left out of the statistics.
    val leftOut: Double = 0.0,
) {
    /**
     * This state for the page opened as [opened]. Expenses, Income and every account's have one view
     * model, which holds what the last one left until this one's is loaded: of another page's, this one
     * shows nothing, so that income is never under what expenses said, and is [waiting].
     */
    fun on(opened: PieChartStatisticScreen): PieChartStatisticState = if (contentScreen == opened) {
        this
    } else {
        copy(
            transactionType = opened.type,
            accountIdFilterList = opened.accountList,
            showCloseButtonOnly = opened.transactions.isNotEmpty(),
            totalAmount = 0.0,
            leftOut = 0.0,
            categoryAmounts = persistentListOf(),
            accountAmounts = persistentListOf(),
            breakdown = Breakdown.Categories,
            showBreakdownToggle = false,
            change = null,
            contentPeriod = null,
            waiting = true,
        )
    }
}
