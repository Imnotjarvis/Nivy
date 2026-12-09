package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Checking's next 30 days on December 9, 2026, at noon, with 50 EUR in it: Electricity takes it below
 * zero tomorrow, and a refund that's overdue isn't counted; in light and dark, in both color modes.
 * Then in the dark only: kept above zero by a transfer in today, already below zero today, a finger
 * held on its red day, its list open, and on a phone 360 dp wide.
 */
@RunWith(TestParameterInjector::class)
class NextDaysPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot below zero tomorrow, an overdue refund not counted`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = panel(theme, colors) { Panel(BelowTomorrow) }

    @Test
    fun `snapshot kept above zero by a transfer in today`() = panel { Panel(KeptAbove) }

    @Test
    fun `snapshot already below zero today`() = panel { Panel(BelowToday) }

    @Test
    fun `snapshot a finger held on the red day`() = panel { Panel(BelowTomorrow, held = 1) }

    @Test
    fun `snapshot what's scheduled, open`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = TallPhone)
        panel { Panel(BelowTomorrow, open = true) }
    }

    @Test
    fun `snapshot on a narrow phone`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        panel { Panel(BelowTomorrow) }
    }

    @Composable
    private fun Panel(nextDays: NextDays, held: Int? = null, open: Boolean = false) {
        NextDaysPanel(nextDays = nextDays, held = held, onHold = {}, open = open, onOpenChange = {})
    }

    private fun panel(
        theme: PaparazziTheme = PaparazziTheme.Dark,
        colors: Colors = Colors.Default,
        content: @Composable () -> Unit,
    ) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT, timeProvider = Noon) {
                NivyMaterial3Preview(dark) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 16.dp)
                    ) {
                        content()
                    }
                }
            }
        }
    }

    private companion object {
        val Noon = FixedTimeProvider(LocalDateTime.of(2026, 12, 9, 12, 0))
        val Today: LocalDate = Noon.localDateNow()

        // What's scheduled on Checking: Visa charges four purchases on the 15th.
        val Scheduled = listOf(
            planned(dec(10), "Electricity", -80.0),
            planned(dec(12), "Salary", 1_800.0, TransactionType.INCOME),
            NextDayEntry(dec(15), -340.0, "Visa", TransactionType.EXPENSE, NextDayKind.Card(4)),
            planned(dec(20), "Phone", -25.0),
            planned(jan(1), "Rent", -650.0),
            planned(jan(5), "Gym", -40.0),
        )
        val Refund = planned(dec(2), "Refund", 60.0, TransactionType.INCOME)
        val TopUp = NextDayEntry(
            dec(9),
            40.0,
            "Top-up",
            TransactionType.TRANSFER,
            NextDayKind.Transfer("Savings", out = false),
        )

        val BelowTomorrow = checkNotNull(nextDays("EUR", Today, 50.0, Scheduled, listOf(Refund)))
        val KeptAbove = checkNotNull(nextDays("EUR", Today, 50.0, listOf(TopUp) + Scheduled, listOf(Refund)))

        // 30 EUR in it, and insurance due today.
        val BelowToday = checkNotNull(
            nextDays("EUR", Today, 30.0, listOf(planned(dec(9), "Insurance", -50.0)) + Scheduled, emptyList())
        )

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp; and as wide as it, tall enough for the list.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
        val TallPhone = DeviceConfig.PIXEL_6_PRO.copy(screenHeight = 4_200)

        fun planned(day: LocalDate, title: String, amount: Double, type: TransactionType = TransactionType.EXPENSE) =
            NextDayEntry(day, amount, title, type, NextDayKind.Planned)

        fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

        fun jan(day: Int): LocalDate = LocalDate.of(2027, 1, day)
    }
}
