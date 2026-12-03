package com.nivy.accounts

import com.nivy.ui.testing.PageHeader
import com.nivy.ui.testing.measuringPaparazzi
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** Accounts' title and reorder button sit where Home's and the other tabs' headers do. */
class AccountsHeaderLayoutTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the header lines up with the main screen's other pages`() {
        // when
        paparazzi.snapshot { AccountsTabNonCompactUITest(dark = false) }

        // then
        PageHeader.measure(frame!!).assertMainScreenHeader()
    }
}
