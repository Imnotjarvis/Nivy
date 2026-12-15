package com.nivy.home

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.home.usecase.Glance
import com.nivy.home.usecase.NextPayment
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

@RunWith(TestParameterInjector::class)
class HomePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot Home Screen`() {
        snapshot(theme) {
            HomeUiTest(theme == PaparazziTheme.Dark)
        }
    }

    // The cash flow line, as far from the cards above it as from the line below it.
    @Test
    fun `snapshot Home with the month's cash flow`() {
        snapshot(theme) {
            HomeUiTest(
                isDark = theme == PaparazziTheme.Dark,
                stats = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal("400")),
            )
        }
    }

    @OptIn(ExperimentalAnimationApi::class)
    @Test
    fun `snapshot the month's amounts with the income hidden`() {
        snapshot(theme) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                CashFlowInfo(
                    currency = "EUR",
                    balance = 2_400.0,
                    monthlyIncome = 1_000.0,
                    monthlyExpenses = 400.0,
                    hideBalance = false,
                    hideIncome = true,
                    onHiddenIncomeClick = {},
                    onBalanceClick = {},
                    onHiddenBalanceClick = {},
                )
            }
        }
    }

    // The header's glance, a fact a row: overdue, spent today, and spent today as the only fact,
    // without dots; then the next payment as an expense, an income, one with a name too long for a
    // line, one with the widest amount before amounts are shortened, and an income while income is
    // hidden; last, the list scrolled, where the glance stays and the month takes the corner.
    @OptIn(ExperimentalAnimationApi::class)
    @Test
    fun `snapshot the glance, a fact a row`(@TestParameter colors: Colors) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    GlanceRows.forEach { row ->
                        HomeHeader(
                            expanded = row.expanded,
                            glance = row.glance,
                            hideIncome = row.hideIncome,
                            period = TimePeriod(month = Month.monthsList().first(), year = 2023),
                            onShowMonthModal = {},
                            onSelectNextMonth = {},
                            onSelectPreviousMonth = {},
                            onSelectPeriod = {},
                            firstGlanceFact = row.fact,
                        )
                    }
                }
            }
        }
    }

    // Home pulled down at the list's top: the search bar whole, out from under the header, as far
    // above the balance as the balance is above the month's cards.
    @OptIn(ExperimentalAnimationApi::class)
    @Test
    fun `snapshot the search bar pulled down`(@TestParameter colors: Colors) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                val pull = rememberPullToSearch()
                remember(pull) {
                    pull.onPostScroll(Offset.Zero, Offset(0f, Float.MAX_VALUE), NestedScrollSource.UserInput)
                }
                Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    HomeHeader(
                        expanded = true,
                        glance = Today,
                        hideIncome = false,
                        period = TimePeriod(month = Month.monthsList().first(), year = 2023),
                        onShowMonthModal = {},
                        onSelectNextMonth = {},
                        onSelectPreviousMonth = {},
                        onSelectPeriod = {},
                    )
                    HomeSearchBar(pull = pull) {}
                    CashFlowInfo(
                        currency = "EUR",
                        balance = 2_400.0,
                        monthlyIncome = 1_000.0,
                        monthlyExpenses = 400.0,
                        hideBalance = false,
                        hideIncome = false,
                        onHiddenIncomeClick = {},
                        onBalanceClick = {},
                        onHiddenBalanceClick = {},
                    )
                }
            }
        }
    }

    private companion object {
        val Today = Glance(
            overdue = 2,
            spentToday = BigDecimal("12.40"),
            baseCurrency = "EUR",
            nextPayment = NextPayment(
                name = "Rent",
                type = TransactionType.EXPENSE,
                amount = 850.0,
                currency = "EUR",
                daysLeft = 3,
            ),
        )
        val Salary = Today.copy(
            nextPayment = NextPayment(
                name = "Salary",
                type = TransactionType.INCOME,
                amount = 2_400.0,
                currency = "EUR",
                daysLeft = 1,
            ),
        )
        val GlanceRows = listOf(
            GlanceRow(Today, GlanceFact.Overdue),
            GlanceRow(Today, GlanceFact.SpentToday),
            GlanceRow(Today.copy(overdue = 0, nextPayment = null), GlanceFact.SpentToday),
            GlanceRow(Today, GlanceFact.NextPayment),
            GlanceRow(Salary, GlanceFact.NextPayment),
            GlanceRow(
                Today.copy(
                    nextPayment = NextPayment(
                        name = "Car insurance and road tax",
                        type = TransactionType.EXPENSE,
                        amount = 1_250.0,
                        currency = "EUR",
                        daysLeft = 0,
                    ),
                ),
                GlanceFact.NextPayment,
            ),
            GlanceRow(
                Today.copy(
                    nextPayment = NextPayment(
                        name = "New car",
                        type = TransactionType.EXPENSE,
                        amount = 99_999.99,
                        currency = "EUR",
                        daysLeft = 12,
                    ),
                ),
                GlanceFact.NextPayment,
            ),
            GlanceRow(Salary, GlanceFact.NextPayment, hideIncome = true),
            GlanceRow(Today, GlanceFact.Overdue, expanded = false),
        )
    }

    private data class GlanceRow(
        val glance: Glance,
        val fact: GlanceFact,
        val hideIncome: Boolean = false,
        val expanded: Boolean = true,
    )
}
