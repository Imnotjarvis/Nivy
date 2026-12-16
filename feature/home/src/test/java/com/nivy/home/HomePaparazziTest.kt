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

    // Home pulled down at the list's top: the search bar whole, out from under the header, its menu
    // button and the month, as far above the balance as the balance is above the month's cards.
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
                MoreMenu(expanded = false, setExpanded = {})
            }
        }
    }
}
