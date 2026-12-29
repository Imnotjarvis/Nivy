package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.Transaction
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.TransactionsScreen
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/** Bank's page in November, to the 24th, its chart folded under the period's switcher. */
internal object PageSample {
    val November = TimePeriod(month = Month.monthsList()[10], year = 2026)
    val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(0, 10))
    val Coffee = previewTransaction(
        type = TransactionType.EXPENSE,
        account = Bank,
        amount = 3.8,
        time = Instant.parse("2026-11-24T08:00:00Z"),
        title = "Coffee",
        id = UUID(0, 1),
    )

    // Bank in November, to the 24th: the rent on the 1st, the salary on the 10th, a refund on the 18th.
    val AccountChart = accountChart(
        days = nov(1)..nov(30),
        today = nov(24),
        flows = listOf(
            Flow(nov(1), expense = 550.0), Flow(nov(2), expense = 46.3), Flow(nov(3), expense = 48.0),
            Flow(nov(5), expense = 32.5), Flow(nov(6), expense = 38.9), Flow(nov(8), expense = 35.0),
            Flow(nov(9), expense = 12.5), Flow(nov(10), income = 1_850.0), Flow(nov(11), expense = 52.1),
            Flow(nov(12), expense = 18.4), Flow(nov(14), expense = 120.5), Flow(nov(15), expense = 64.0),
            Flow(nov(16), expense = 41.2), Flow(nov(18), income = 60.0), Flow(nov(19), expense = 29.99),
            Flow(nov(20), expense = 57.8), Flow(nov(21), expense = 24.0), Flow(nov(22), expense = 47.5),
            Flow(nov(23), expense = 33.1), Flow(nov(24), expense = 3.8),
        ),
    )!!

    val State = TransactionsState(
        period = November,
        contentPeriod = November,
        baseCurrency = "EUR",
        currency = "EUR",
        categories = persistentListOf(),
        accounts = persistentListOf(Bank),
        account = Bank,
        category = null,
        balance = 2_419.5,
        balanceBaseCurrency = null,
        income = 1_910.0,
        expenses = 1_255.59,
        initWithTransactions = false,
        treatTransfersAsIncomeExpense = false,
        history = persistentListOf(
            TransactionHistoryDateDivider(LocalDate.of(2026, 11, 24), income = 0.0, expenses = 3.8),
            TransactionHistoryEntry(Coffee),
        ),
        upcoming = persistentListOf(),
        upcomingExpanded = true,
        upcomingIncome = 0.0,
        upcomingExpenses = 0.0,
        overdue = persistentListOf(),
        overdueExpanded = true,
        overdueIncome = 0.0,
        overdueExpenses = 0.0,
        enableDeletionButton = true,
        skipAllModalVisible = false,
        deleteModalVisible = false,
        choosePeriodModal = null,
        showAccountColorsInTransactions = false,
        periodChart = AccountChart,
        periodChartExpanded = false,
    )

    fun nov(day: Int): LocalDate = LocalDate.of(2026, 11, day)

    /** November 24, 2026, noon, in UTC. */
    val Today24 = FixedTimeProvider(LocalDateTime.of(2026, 11, 24, 12, 0))
}

/**
 * The page of [state]'s account, or category, [withoutPeriod] as a search or a report opens one, or with the
 * [transactions] a pie chart gives it.
 */
@Composable
internal fun BoxWithConstraintsScope.SamplePage(
    state: TransactionsState,
    withoutPeriod: Boolean = false,
    transactions: List<Transaction> = emptyList(),
    onEvent: (TransactionsEvent) -> Unit = {},
) {
    UI(
        screen = TransactionsScreen(
            accountId = state.account?.id?.value,
            categoryId = state.category?.id?.value,
            transactions = transactions,
            withoutPeriod = withoutPeriod,
        ),
        state = state,
        onEvent = onEvent,
    )
}
