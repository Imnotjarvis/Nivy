package com.nivy.budgets

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.nivy.base.model.Theme
import com.nivy.budgets.buckets.BucketsSheet
import com.nivy.budgets.range.Carried
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.split.Investments
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.time.YearMonth
import java.util.Locale
import java.util.UUID

/**
 * The Budget tab's page and the buckets' sheet on a phone 360 dp wide, as many are, with amounts in
 * the thousands: the longest names, amounts and notes all keep their room. Drawn at twice the size
 * of a dp, as the whole page is.
 */
class BudgetNarrowPaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = narrowPhone(height = 4500),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    // A salary of 6,500: bills, investments and what's set aside each over a thousand, 2,340 of
    // spending money, and 1,250 of it bought by card and charged on the 20th.
    private val split = SampleSplit.copy(
        salary = 6500.0,
        bills = SampleSplit.bills.copy(paid = 1465.0),
        investments = Investments(moved = 1300.0, planned = 0.0, accounts = persistentListOf("Broker")),
        setAside = 1300.0,
        chargedLaterByDay = List(15) { if (it == 4) 1250.0 else 0.0 }.toImmutableList(),
        whereItWent = (listOf(sampleSpend("Shopping", 1250.0, Palette.Purple1)) + SampleSplit.whereItWent)
            .toImmutableList(),
    )
    private val state = SampleBudgetState.copy(split = split)

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot the whole page on a narrow phone`() {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                BudgetScreenUiTest(isDark = false, state = state)
            }
        }
    }

    @Test
    fun `snapshot the buckets' sheet on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600))
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                NivyPreview(Theme.LIGHT, timeProvider = SampleToday) {
                    UI(state = state)
                    BucketsSheet(
                        id = UUID(0, 1),
                        split = split,
                        setAsideShare = 0.2,
                        salary = split.salary,
                        fromIncome = false,
                        carrySince = null,
                        firstMonth = SampleBudgetState.firstMonth,
                        currency = "EUR",
                        dismiss = {},
                        onSave = {},
                    )
                }
            }
        }
    }

    // Carrying over from November of last year: 1,430 not spent from then to October, the longest
    // the months and amounts are written.
    @Test
    fun `snapshot the running month carrying over on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600))
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                BudgetScreenUiTest(
                    isDark = false,
                    state = state.copy(
                        carrySince = YearMonth.of(2025, 11),
                        carried = Carried(1_430.0, YearMonth.of(2025, 11)),
                    ),
                )
            }
        }
    }

    // The month picked a year before, its pill with the year.
    @Test
    fun `snapshot the buckets' sheet carrying over on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600))
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                NivyPreview(Theme.LIGHT, timeProvider = SampleToday) {
                    UI(state = state)
                    BucketsSheet(
                        id = UUID(0, 1),
                        split = split,
                        setAsideShare = 0.2,
                        salary = split.salary,
                        fromIncome = false,
                        carrySince = YearMonth.of(2025, 11),
                        firstMonth = SampleBudgetState.firstMonth,
                        currency = "EUR",
                        dismiss = {},
                        onSave = {},
                    )
                }
            }
        }
    }

    // The month picker over the sheet, the month picked a year before: the longest month names in
    // three columns still on one line.
    @Test
    fun `snapshot the carry-over picker with a month picked on a narrow phone`() = pickerShot(YearMonth.of(2025, 11))

    // Stepped back to last year, the first one offered, June picked on this year.
    @Test
    fun `snapshot the carry-over picker on an earlier year on a narrow phone`() =
        pickerShot(YearMonth.of(2026, 6), year = 2025)

    @Test
    fun `snapshot the carry-over picker with Off picked on a narrow phone`() = pickerShot(null)

    private fun pickerShot(since: YearMonth?, year: Int? = null) {
        paparazzi.unsafeUpdateConfig(deviceConfig = narrowPhone(height = 1600))
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                NivyPreview(Theme.LIGHT, timeProvider = SampleToday) {
                    UI(state = state)
                    CarryOverPickerOverSheet(since = since, year = year, split = split)
                }
            }
        }
    }

    private fun narrowPhone(height: Int) = DeviceConfig.PIXEL_6_PRO.copy(
        screenWidth = 720,
        screenHeight = height,
        xdpi = 320,
        ydpi = 320,
        density = Density.XHIGH,
    )
}
