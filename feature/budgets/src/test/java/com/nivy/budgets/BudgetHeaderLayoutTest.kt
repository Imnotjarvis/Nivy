package com.nivy.budgets

import com.nivy.ui.testing.PageHeader
import com.nivy.ui.testing.measuringPaparazzi
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Budget's title and reorder button sit where Home's and the other tabs' headers do; the month's
 * dates under the title don't move them.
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
        PageHeader.measure(frame!!).assertMainScreenHeader()
    }
}
