package com.nivy

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.nivy.balance.BalanceScreen
import com.nivy.budgets.BudgetTab
import com.nivy.budgets.page.BudgetPageScreen
import com.nivy.categories.CategoriesScreen
import com.nivy.exchangerates.ExchangeRatesScreen
import com.nivy.importdata.csv.CSVScreen
import com.nivy.importdata.csvimport.ImportCSVScreen
import com.nivy.insights.InsightsScreen
import com.nivy.loans.loan.LoansScreen
import com.nivy.loans.loandetails.LoanDetailsScreen
import com.nivy.main.MainScreen
import com.nivy.navigation.BalanceScreen
import com.nivy.navigation.BudgetPageScreen
import com.nivy.navigation.CSVScreen
import com.nivy.navigation.CategoriesScreen
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.ExchangeRatesScreen
import com.nivy.navigation.FigureScreen
import com.nivy.navigation.ImportScreen
import com.nivy.navigation.InsightsScreen
import com.nivy.navigation.LoanDetailsScreen
import com.nivy.navigation.LoansScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.OnboardingScreen
import com.nivy.navigation.PaymentAppsScreen
import com.nivy.navigation.PaymentNotificationsScreen
import com.nivy.navigation.PaymentsCaughtScreen
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.navigation.PlannedPaymentsScreen
import com.nivy.navigation.QuickAddsScreen
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.navigation.ReportScreen
import com.nivy.navigation.SimulatorScreen
import com.nivy.navigation.Screen
import com.nivy.navigation.SearchScreen
import com.nivy.navigation.SettingsScreen
import com.nivy.navigation.TransactionsScreen
import com.nivy.onboarding.OnboardingScreen
import com.nivy.paymentnotifications.PaymentAppsScreen
import com.nivy.paymentnotifications.PaymentNotificationsScreen
import com.nivy.paymentnotifications.PaymentsCaughtScreen
import com.nivy.piechart.PieChartStatisticScreen
import com.nivy.planned.edit.EditPlannedScreen
import com.nivy.planned.list.PlannedPaymentsScreen
import com.nivy.quickadd.edit.EditQuickAddScreen
import com.nivy.quickadd.list.QuickAddsScreen
import com.nivy.reports.ReportScreen
import com.nivy.reports.trends.TrendsTab
import com.nivy.simulator.SimulatorScreen
import com.nivy.search.SearchScreen
import com.nivy.settings.SettingsScreen
import com.nivy.transaction.EditTransactionScreen
import com.nivy.transactions.TransactionsScreen
import com.nivy.transactions.figure.FigureScreen
import com.nivy.wallet.ui.theme.components.PageFoot

/**
 * The page of [screen], and over it [undoMessage], what was just done with Undo: on every page but
 * the editors, whose foot holds their own buttons, and the onboarding. It's given what the page has at its
 * foot, to stand over. The main screen takes it itself.
 */
@Composable
fun BoxWithConstraintsScope.NivyNavGraph(
    screen: Screen?,
    undoMessage: @Composable BoxWithConstraintsScope.(foot: PageFoot?) -> Unit,
) {
    when (screen) {
        is MainScreen -> MainScreen(
            budgetTab = { BudgetTab(it) },
            trendsTab = { TrendsTab(it) },
            undoMessage = { undoMessage(null) },
        )
        null, is OnboardingScreen, is EditTransactionScreen, is EditPlannedScreen, is EditQuickAddScreen,
        -> Page(screen)
        else -> {
            val foot = remember { PageFoot() }
            Page(screen, foot)
            undoMessage(foot)
        }
    }
}

// The page of a [screen], with what it has of its own at its [foot], where it has anything.
@Composable
private fun BoxWithConstraintsScope.Page(screen: Screen?, foot: PageFoot = remember { PageFoot() }) {
    when (screen) {
        // The main screen takes the message itself, above.
        null, is MainScreen -> Unit
        is OnboardingScreen -> OnboardingScreen()
        is ExchangeRatesScreen -> ExchangeRatesScreen()
        is EditTransactionScreen -> EditTransactionScreen(screen = screen)
        is TransactionsScreen -> TransactionsScreen(screen = screen)
        is FigureScreen -> FigureScreen(screen = screen)
        is PieChartStatisticScreen -> PieChartStatisticScreen(screen = screen)
        is BudgetPageScreen -> BudgetPageScreen(screen = screen)
        is CategoriesScreen -> CategoriesScreen()
        is SettingsScreen -> SettingsScreen()
        is PlannedPaymentsScreen -> PlannedPaymentsScreen()
        is EditPlannedScreen -> EditPlannedScreen(screen = screen)
        is QuickAddsScreen -> QuickAddsScreen()
        is EditQuickAddScreen -> EditQuickAddScreen(screen = screen)
        is BalanceScreen -> BalanceScreen()
        is ImportScreen -> ImportCSVScreen(screen = screen)
        is ReportScreen -> ReportScreen()
        is LoansScreen -> LoansScreen()
        is LoanDetailsScreen -> LoanDetailsScreen(screen = screen)
        is SearchScreen -> SearchScreen()
        is CSVScreen -> CSVScreen(screen = screen)
        is SimulatorScreen -> SimulatorScreen(screen = screen)
        is InsightsScreen -> InsightsScreen(foot = foot)
        is PaymentNotificationsScreen -> PaymentNotificationsScreen()
        is PaymentAppsScreen -> PaymentAppsScreen()
        is PaymentsCaughtScreen -> PaymentsCaughtScreen()
    }
}
