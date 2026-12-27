package com.nivy.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.base.model.Theme
import com.nivy.design.system.motion.rememberChangeInPlace
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.IncomeExpensePair
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import java.math.BigDecimal

@RunWith(TestParameterInjector::class)
class HomePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `snapshot Home Screen`() {
        snapshot(theme) {
            HomeUiTest(theme == PaparazziTheme.Dark)
        }
    }

    // The cash flow, nearer to the tiles it follows from than to the list under it.
    @Test
    fun `snapshot Home with the month's cash flow`() {
        snapshot(theme) {
            HomeUiTest(
                isDark = theme == PaparazziTheme.Dark,
                stats = IncomeExpensePair(income = BigDecimal("2400"), expense = BigDecimal("400")),
            )
        }
    }

    // The crossed eye beside the balance, and asterisks for every amount, its sign, code and color kept.
    @Test
    fun `snapshot Home with its amounts hidden`(@TestParameter colors: Colors) =
        snapshotHiding(AmountGroup.All, minimal = colors == Colors.Minimal)

    // The balance's asterisks, over a month and days that read as ever.
    @Test
    fun `snapshot Home with only its balance hidden`() = snapshotHiding(setOf(AmountGroup.BALANCES))

    private fun snapshotHiding(groups: Set<AmountGroup>, minimal: Boolean = false) {
        AmountPrivacy.groups = groups
        AmountPrivacy.hidden = true
        snapshot(theme, minimal = minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = FullHomeDay,
            ) {
                HomeUi(uiState = FullHome, onEvent = {})
            }
        }
    }

    // The eye beside a balance that has room for its code, and beside one whose code goes under it.
    @Test
    fun `snapshot the balance and the eye on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(theme) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    for (balance in listOf(4_812.35, 123_456.78)) {
                        CashFlowInfo(
                            month = rememberChangeInPlace(target = Unit),
                            period = SampleHomeState.period,
                            currency = "EUR",
                            balance = balance,
                            stats = month(2_400.0, 1_187.65),
                            leftADay = LeftADay(34.72, lastDay = false),
                            onBalanceClick = {},
                            onHideAmounts = {},
                        )
                    }
                }
            }
        }
    }

    // What's left a day under the month's cash flow, then once nothing is, and on the month's last day.
    @Test
    fun `snapshot what's left a day under the month's cash flow`(@TestParameter colors: Colors) {
        val months = listOf(
            1_187.65 to LeftADay(34.72, lastDay = false),
            2_587.65 to LeftADay(-12.5, lastDay = false),
            2_315.4 to LeftADay(84.6, lastDay = true),
        )
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                    verticalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    for ((expenses, leftADay) in months) {
                        CashFlowInfo(
                            month = rememberChangeInPlace(target = Unit),
                            period = SampleHomeState.period,
                            currency = "EUR",
                            balance = 4_812.35,
                            stats = month(2_400.0, expenses),
                            leftADay = leftADay,
                            onBalanceClick = {},
                            onHideAmounts = {},
                        )
                    }
                }
            }
        }
    }

    // Home pulled down at the list's top: the search bar whole, out from under the header, its menu
    // button and the month, as far above the balance's name as the balance is above the tiles.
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
                        period = TimePeriod(month = Month.monthsList().first(), year = 2023),
                        onShowMonthModal = {},
                        onSelectNextMonth = {},
                        onSelectPreviousMonth = {},
                        onSelectPeriod = {},
                    )
                    HomeSearchBar(pull = pull) {}
                    CashFlowInfo(
                        month = rememberChangeInPlace(target = Unit),
                        period = SampleHomeState.period,
                        currency = "EUR",
                        balance = 2_400.0,
                        stats = month(1_000.0, 400.0),
                        leftADay = null,
                        onBalanceClick = {},
                        onHideAmounts = {},
                    )
                }
                MoreMenu(expanded = false, setExpanded = {})
            }
        }
    }

    private fun month(income: Double, expenses: Double) =
        IncomeExpensePair(income = income.toBigDecimal(), expense = expenses.toBigDecimal())

    private companion object {
        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}
