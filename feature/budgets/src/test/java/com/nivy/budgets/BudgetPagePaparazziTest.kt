package com.nivy.budgets

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.domain.pure.data.LeftOut
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Locale

/**
 * The Budget tab's whole page on the sample month, from the buckets to the last budget, also with
 * transactions left out of the statistics and with all that was spent left out, on a phone
 * as wide as a Pixel 6 Pro and as tall as the page: drawn at twice the size of a dp, so that it
 * reads at full size, rather than scaled down to fit.
 */
@RunWith(TestParameterInjector::class)
class BudgetPagePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = 822,
            screenHeight = 4600,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        ),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot the whole page`() {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = theme == PaparazziTheme.Dark, isTrueBlack = false) {
                BudgetScreenUiTest(theme == PaparazziTheme.Dark)
            }
        }
    }

    @Test
    fun `snapshot the whole page with transactions left out of the statistics`() {
        // The salary taken from the month's income: a deposit paid and one paid back, a bill, and a
        // move to the broker, left out.
        val split = SampleSplit.copy(
            fromIncome = true,
            leftOut = LeftOut(spending = 10_000.0, bills = 120.0, income = 10_000.0, invested = 500.0),
        )
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = theme == PaparazziTheme.Dark, isTrueBlack = false) {
                BudgetScreenUiTest(
                    theme == PaparazziTheme.Dark,
                    SampleBudgetState.copy(split = split, salaryFromIncome = true),
                )
            }
        }
    }

    @Test
    fun `snapshot where it went when all that was spent was left out of the statistics`() {
        val split = SampleSplit.copy(
            spentByDay = List(15) { 0.0 }.toImmutableList(),
            whereItWent = persistentListOf(),
            leftOut = LeftOut(spending = 10_000.0),
        )
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = theme == PaparazziTheme.Dark, isTrueBlack = false) {
                BudgetScreenUiTest(theme == PaparazziTheme.Dark, SampleBudgetState.copy(split = split))
            }
        }
    }
}
