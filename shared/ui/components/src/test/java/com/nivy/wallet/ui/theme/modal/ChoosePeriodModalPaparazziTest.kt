package com.nivy.wallet.ui.theme.modal

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.time.LocalDateTime

/**
 * The sheet that picks a period, whole, on December 28, 2026: a month chosen, in light and dark, in
 * both color modes; days from one to another, a last few months and all time; and a month of another
 * year in larger text on a phone 360 dp wide, where the months are written short and the units are two
 * a line. Drawn at twice the size of a dp.
 */
@RunWith(TestParameterInjector::class)
class ChoosePeriodModalPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    enum class Chosen(val period: TimePeriod) {
        Range(
            TimePeriod(
                fromToRange = FromToTimeRange(
                    from = Instant.parse("2026-06-01T00:00:00Z"),
                    to = Instant.parse("2026-11-30T23:59:59Z"),
                ),
            )
        ),
        LastMonths(TimePeriod(lastNRange = LastNTimeRange(periodN = 6, periodType = IntervalType.MONTH))),
        AllTime(TimePeriod(fromToRange = FromToTimeRange(from = null, to = Instant.parse("2026-12-29T12:00:00Z")))),
    }

    @Test
    fun `snapshot a month chosen`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        shot(TimePeriod(month = Month.fromMonthValue(12), year = 2026), theme, colors)

    @Test
    fun `snapshot another kind of period chosen`(@TestParameter chosen: Chosen) = shot(chosen.period)

    @Test
    fun `snapshot a month of another year on a narrow phone, in larger text`() = shot(
        period = TimePeriod(month = Month.fromMonthValue(9), year = 2025),
        width = 720,
        height = 2_600,
        textSize = 1.3f,
    )

    private fun shot(
        period: TimePeriod,
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
        width: Int = 822,
        height: Int = 2_240,
        textSize: Float = 1f,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(width, height).copy(fontScale = textSize))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = December28,
            ) {
                ChoosePeriodModal(modal = ChoosePeriodModalData(period = period), dismiss = {}) {}
            }
        }
    }

    private companion object {
        /** December 28, 2026, noon, in UTC. */
        val December28 = FixedTimeProvider(LocalDateTime.of(2026, 12, 28, 12, 0))
    }
}
