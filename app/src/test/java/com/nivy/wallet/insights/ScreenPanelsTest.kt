package com.nivy.wallet.insights

import com.nivy.balance.insights.BalanceScreenPanels
import com.nivy.budgets.insights.BudgetsScreenPanels
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.reports.insights.TrendsScreenPanels
import com.nivy.simulator.insights.SimulatorScreenPanels
import com.nivy.transactions.insights.AccountScreenPanels
import com.nivy.wallet.ui.insights.ScreenPanels
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import org.junit.Test

/** The panels the app's screens lend Insights' answers, all of them together, as no feature sees them. */
class ScreenPanelsTest {
    private val screens: List<ScreenPanels> = listOf(
        TrendsScreenPanels(trendsUseCase = mockk(), timeProvider = mockk()),
        BalanceScreenPanels(
            monthDetailUseCase = mockk(),
            transactionRepository = mockk(),
            timeProvider = mockk(),
            timeConverter = mockk(),
        ),
        SimulatorScreenPanels(simulatorUseCase = mockk(), timeProvider = mockk()),
        BudgetsScreenPanels(
            budgetRangeUseCase = mockk(),
            monthSplitUseCase = mockk(),
            carriedOverUseCase = mockk(),
            transactionRepository = mockk(),
            accountRepository = mockk(),
            categoryRepository = mockk(),
            appPreferences = mockk(),
            timeProvider = mockk(),
            timeConverter = mockk(),
        ),
        AccountScreenPanels(
            accountRepository = mockk(),
            accountBalanceUseCase = mockk(),
            exchangeUseCase = mockk(),
            nextDaysLoader = mockk(),
            accountInvestmentData = mockk(),
        ),
    )

    @Test
    fun `each kind of panel Nivy fills is lent by one screen, and no screen lends one the model fills`() {
        // when
        val lent = screens.flatMap { screen -> screen.panels.map { it.kind } }

        // then
        lent.sorted() shouldBe PanelKind.entries.filter { it.filledBy == PanelFiller.Nivy }
    }
}
