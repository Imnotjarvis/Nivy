package com.nivy.budgets

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.design.system.colors.ColorMode
import com.nivy.wallet.domain.pure.data.LeftOut
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.Locale

/**
 * The Budget tab over a period that isn't a month, seen on November 15th, 2026: June to November
 * whole, on a phone as wide as a Pixel 6 Pro, in each look, with a summer that spent past its
 * spending money, and with transactions left out of the statistics; and on a phone 360 dp wide, a
 * range cutting its first and last months, one without a month that's over, one with months still
 * to come and one of ten years. Drawn at twice the size of a dp and as tall as the page, as the
 * month's whole page is.
 */
@RunWith(TestParameterInjector::class)
class BudgetRangePaparazziTest {
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = phone(width = Wide),
        showSystemUi = false,
        useDeviceResolution = true,
        maxPercentDifference = 0.005,
    )

    enum class Look { Light, Dark, Minimal }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        ColorMode.minimal = false
    }

    @Test
    fun `snapshot the range page`(@TestParameter look: Look) {
        ColorMode.minimal = look == Look.Minimal
        snapshot(SampleRangeState, dark = look == Look.Dark)
    }

    @Test
    fun `snapshot the range page on a narrow phone`() {
        // Taller, as the page is on it: its lines wrap more, down to the budgets' last row.
        paparazzi.unsafeUpdateConfig(deviceConfig = phone(width = Narrow, height = NarrowHeight))
        snapshot(SampleRangeState)
    }

    @Test
    fun `snapshot a range cutting its first and last months`() {
        // From June 16th to October 10th: June's second half and October's first third.
        val from = LocalDate.of(2026, 6, 16)
        val to = LocalDate.of(2026, 10, 10)
        snapshot(sampleRangeState(sampleRange(from, to), from, to))
    }

    @Test
    fun `snapshot a range without a month that's over`() {
        // November running, December to come: nothing to count yet, only what's left.
        val from = LocalDate.of(2026, 11, 1)
        val to = LocalDate.of(2026, 12, 31)
        snapshot(sampleRangeState(sampleRange(from, to), from, to))
    }

    @Test
    fun `snapshot a range with months still to come`() {
        // August to January: three months over, November running, December and January to come.
        val from = LocalDate.of(2026, 8, 1)
        val to = LocalDate.of(2027, 1, 31)
        snapshot(sampleRangeState(sampleRange(from, to), from, to))
    }

    @Test
    fun `snapshot a range whose spending money went below zero`(@TestParameter look: Look) {
        // A summer away: from July on, the months spent more than the others didn't spend, in red.
        ColorMode.minimal = look == Look.Minimal
        val state = sampleRangeState(SummerAwayRange, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))
        snapshot(state, dark = look == Look.Dark)
    }

    @Test
    fun `snapshot the range page with transactions left out of the statistics`(@TestParameter look: Look) {
        ColorMode.minimal = look == Look.Minimal
        // The salary taken from each month's income: a deposit paid and one paid back, and a move to
        // the broker, left out.
        val range = SampleRange.copy(leftOut = LeftOut(spending = 10_000.0, income = 10_000.0, invested = 500.0))
        val state = sampleRangeState(range, LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))
        snapshot(state.copy(salaryFromIncome = true), dark = look == Look.Dark)
    }

    @Test
    fun `snapshot a range of years`() {
        // Ten years, the last of them running: a bar a year.
        val from = LocalDate.of(2017, 1, 1)
        val to = LocalDate.of(2026, 12, 31)
        snapshot(sampleRangeState(sampleRange(from, to), from, to))
    }

    private fun snapshot(state: BudgetScreenState, dark: Boolean = false) {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = dark, isTrueBlack = false) {
                BudgetScreenUiTest(isDark = dark, state = state)
            }
        }
    }

    private companion object {
        const val Wide = 822
        const val Narrow = 720
        const val NarrowHeight = 7000

        fun phone(width: Int, height: Int = 6400) = DeviceConfig.PIXEL_6_PRO.copy(
            screenWidth = width,
            screenHeight = height,
            xdpi = 320,
            ydpi = 320,
            density = Density.XHIGH,
        )
    }
}
