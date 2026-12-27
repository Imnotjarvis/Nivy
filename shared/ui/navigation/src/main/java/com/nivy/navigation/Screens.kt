package com.nivy.navigation

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Budget
import com.nivy.data.model.Transaction
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.time.Instant
import java.util.UUID

data object MainScreen : Screen

data object OnboardingScreen : Screen

data class CSVScreen(
    val launchedFromOnboarding: Boolean
) : Screen

data class EditTransactionScreen(
    val initialTransactionId: UUID?,
    val type: TransactionType,
    // extras
    val accountId: UUID? = null,
    val categoryId: UUID? = null,
    // A new transfer's destination: the money comes from another account.
    val toAccountId: UUID? = null,
    // A new transaction filled in from a quick add, or from a notification's payment.
    val title: String? = null,
    val amount: Double? = null,
    val creditCardId: UUID? = null,
    // When a new one was, if not now.
    val time: Instant? = null,
    // The notification whose payment a new one is, once it's saved.
    val paymentNotificationId: UUID? = null,
) : Screen

data class TransactionsScreen(
    val accountId: UUID? = null,
    val categoryId: UUID? = null,
    val unspecifiedCategory: Boolean = false,
    val accountIdFilterList: List<UUID> = persistentListOf(),
    val transactions: List<Transaction> = persistentListOf(),
    // Opened from a search's or a report's Expenses or Income: its transactions are of no one period.
    val withoutPeriod: Boolean = false,
    // Opened from a budget's page: what it shows is the budget's, over its range.
    val budgetPage: BudgetPage? = null,
) : Screen

data class PieChartStatisticScreen(
    val type: TransactionType,
    val accountList: ImmutableList<UUID> = persistentListOf(),
    val transactions: ImmutableList<Transaction> = persistentListOf(),
    // Whether the total it's opened from counts transfers: a report's by its own switch, an account's by the setting.
    val treatTransfersAsIncomeExpense: Boolean = false,
) : Screen

/**
 * [budget]'s page, on the period Budgets shows: what it spent of its limit, a month at a time and by
 * category, and its expenses. They're read each time the page shows, as the budget is, so one edited
 * or deleted from it shows as it is now.
 */
data class BudgetPageScreen(val budget: Budget) : Screen

/** What a budget's page shows, for a page opened from it to keep to: [budget]'s expenses in [range]. */
data class BudgetPage(val budget: Budget, val range: ClosedTimeRange)

/**
 * The planned payment editor: the rule [plannedPaymentRuleId], or a new one filled with the rest.
 * A new one made from a saved transaction, [repeatedTransactionId], starts on its date,
 * [startDate], and counts it as its first payment once saved.
 */
data class EditPlannedScreen(
    val plannedPaymentRuleId: UUID?,
    val type: TransactionType,
    val amount: Double? = null,
    val accountId: UUID? = null,
    val categoryId: UUID? = null,
    val title: String? = null,
    val description: String? = null,
    val toAccountId: UUID? = null,
    val creditCardId: UUID? = null,
    val startDate: Instant? = null,
    val repeatedTransactionId: UUID? = null,
) : Screen

data object BalanceScreen : Screen

data object PlannedPaymentsScreen : Screen

/** The quick adds, to add, change, reorder or delete. */
data object QuickAddsScreen : Screen

/** A quick add's editor: a new one, filled in with what's given, or [quickAddId]'s. */
data class EditQuickAddScreen(
    val quickAddId: UUID?,
    val type: TransactionType,
    val amount: Double? = null,
    val accountId: UUID? = null,
    val toAccountId: UUID? = null,
    val categoryId: UUID? = null,
    val title: String? = null,
    val creditCardId: UUID? = null,
) : Screen

data object CategoriesScreen : Screen

data object SettingsScreen : Screen

data class ImportScreen(
    val launchedFromOnboarding: Boolean
) : Screen

data object ReportScreen : Screen

data object LoansScreen : Screen

data object SearchScreen : Screen

data class LoanDetailsScreen(
    val loanId: UUID
) : Screen

data object ExchangeRatesScreen : Screen

/** The simulator: expenses and incomes tried on the months ahead, [simulationId] shown, or the first. */
data class SimulatorScreen(val simulationId: UUID? = null) : Screen {
    override val isLegacy get() = false
}

/**
 * The transactions behind the [figure] of a stats page, opened by a tap on it, or that a link in an answer of
 * Insights opens: [title] says what they are and [period] when, as that page names them. An amount a month,
 * averaged over several [months], is what they all come to, with the average under it.
 */
data class FigureScreen(
    val figure: Figure,
    val title: String,
    val period: String,
    val months: Int = 1,
) : Screen {
    override val isLegacy get() = false
}

/**
 * Insights: a period's totals sent to a model through OpenRouter, and what it finds in them. A link in an
 * answer opens another page over it, while the next answer may still be on its way.
 */
data object InsightsScreen : Screen {
    override val isLegacy get() = false
    override val keptWhileCovered get() = true
}

/** The payments added from bank and wallet apps' notifications: turning it on, how it's going, the apps. */
data object PaymentNotificationsScreen : Screen {
    override val isLegacy get() = false
}

/** The apps whose notifications are read for payments. */
data object PaymentAppsScreen : Screen {
    override val isLegacy get() = false
}

/** The payments of the last 30 days that notifications told of: those not added and why, and those added. */
data object PaymentsCaughtScreen : Screen {
    override val isLegacy get() = false
}
