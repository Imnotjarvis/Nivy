package com.nivy.wallet.ui.theme.modal

import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import java.time.LocalDateTime

/**
 * The schedule dialog: a one-time plan, its date under "Planned for"; a plan starting tomorrow,
 * the word over the date; and a plan that ends, on a phone 360 dp wide, each date on one line.
 */
class ScheduleDialogCasesPaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a one-time plan`() = snapshot(PaparazziTheme.Light) {
        Dialog(
            RecurringRuleModalData(
                December12,
                initialIntervalN = null,
                initialIntervalType = null,
                initialOneTime = true,
            )
        )
    }

    @Test
    fun `snapshot a monthly plan starting tomorrow`() = snapshot(PaparazziTheme.Light) {
        Dialog(RecurringRuleModalData(Tomorrow, initialIntervalN = 1, initialIntervalType = IntervalType.MONTH))
    }

    @Test
    fun `snapshot a plan that ends, on a phone 360 dp wide`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            Dialog(
                RecurringRuleModalData(
                    initialStartDate = LocalDateTime.of(2026, 12, 2, 12, 0),
                    initialIntervalN = 2,
                    initialIntervalType = IntervalType.WEEK,
                    initialEndDate = LocalDateTime.of(2027, 11, 30, 12, 0),
                )
            )
        }
    }

    @Suppress("FunctionNaming")
    @androidx.compose.runtime.Composable
    private fun Dialog(data: RecurringRuleModalData) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
            RecurringRuleModal(modal = data, dismiss = {}, onRuleChanged = {})
        }
    }

    private companion object {
        val December12: LocalDateTime = LocalDateTime.of(2026, 12, 12, 12, 0)
        val Tomorrow: LocalDateTime = LocalDateTime.of(2026, 11, 17, 12, 0)

        /** November 16, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 16, 12, 0))

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
    }
}
