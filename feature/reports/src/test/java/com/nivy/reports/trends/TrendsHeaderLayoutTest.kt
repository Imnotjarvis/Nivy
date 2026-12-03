package com.nivy.reports.trends

import com.nivy.base.model.Theme
import com.nivy.ui.testing.PageHeader
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** Trends' title and Reports button sit where Home's and the other tabs' headers do. */
class TrendsHeaderLayoutTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the header lines up with the main screen's other pages`() {
        // when
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT, timeProvider = TrendsSample.November9) {
                TrendsUi(state = TrendsSample.State, onEvent = {})
            }
        }

        // then
        PageHeader.measure(frame!!).assertMainScreenHeader()
    }
}
