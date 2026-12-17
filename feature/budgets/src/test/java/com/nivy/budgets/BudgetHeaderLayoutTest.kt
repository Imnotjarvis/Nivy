package com.nivy.budgets

import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertMainScreenHeader
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.time.LocalTimeConverter
import com.nivy.ui.time.LocalTimeFormatter
import com.nivy.ui.time.LocalTimeProvider
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.theme.components.TabHeaderHeight
import com.nivy.wallet.ui.theme.components.TabHeaderTop
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.Instant

/**
 * Budget's title and reorder button sit where Home's and the other tabs' headers do; nothing goes
 * under the title, as the month's bar names the period, a month from another day than the 1st by
 * its days.
 */
class BudgetHeaderLayoutTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the header lines up with the main screen's other pages`() {
        // when
        paparazzi.snapshot { BudgetScreenUiTest(isDark = false) }

        // then
        frame!!.assertMainScreenHeader()
    }

    @Test
    fun `the period's days go under the title only where the bar doesn't name them`() {
        // given: months that start on the 25th, the one running on the 15th from October 25 to November 24
        val october = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val state = SampleBudgetState.copy(
            timeRange = FromToTimeRange(
                from = Instant.parse("2026-10-25T00:00:00Z"),
                to = Instant.parse("2026-11-24T23:59:59Z"),
            ),
            period = october,
            contentPeriod = october,
        )
        var label = ""

        // when: the bar's label, and the tab
        paparazzi.snapshot {
            NivyPreview(timeProvider = SampleToday) {
                label = october.toDisplayShort(
                    startDateOfMonth = 25,
                    timeConverter = LocalTimeConverter.current,
                    timeProvider = LocalTimeProvider.current,
                    timeFormatter = LocalTimeFormatter.current,
                )
            }
        }
        paparazzi.snapshot { BudgetScreenUiTest(isDark = false, state = state, startDayOfMonth = 25) }

        // then: the bar names the month's days, so none go under the title: between the header's row
        // and the bar, 16 dp under it, there's only the page
        label shouldBe "Oct 25 - Nov 24"
        val page = frame!!.getRGB(2, 2)
        val row = (TabHeaderTop + TabHeaderHeight).value
        val under = (px(row + 1)..px(row + 15)).filter { y ->
            (0 until frame!!.width).any { x -> colorDistance(frame!!.getRGB(x, y), page) > Ink }
        }
        under.shouldBeEmpty()
    }

    private fun px(dp: Float) = (dp * PxPerDp).toInt()

    private companion object {
        // A channel's sum away from the page's color that a letter's ink is.
        const val Ink = 200
    }
}
