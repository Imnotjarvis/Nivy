package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.Theme
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.runs
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.Locale

/**
 * A due section's header says its totals on one line, a dot between them, where they fit; where
 * they don't, as on a phone 360 dp wide, the income goes under the expenses, rather than its word
 * being squeezed into a column of letters. Measured on the header as it's drawn: the lines of text
 * at its start, where its title and totals are.
 */
class DueSectionTotalsTest {
    private var frame: BufferedImage? = null
    private var panel = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `on a phone 411 dp wide, the totals are on one line`() {
        // given
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO)

        // when
        drawHeader()

        // then: the title's line and the totals'
        textLines() shouldBe 2
    }

    @Test
    fun `on a phone 360 dp wide, the income goes under the expenses`() {
        // given
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = NarrowWidth))

        // when
        drawHeader()

        // then: the title's line, the expenses' and the income's
        textLines() shouldBe 3
    }

    // Upcoming's header, open, with 750.00 EUR of expenses and 2,100.00 EUR of income.
    private fun drawHeader() {
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false, isTrueBlack = false) {
                NivyPreview(theme = Theme.LIGHT) {
                    panel = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        DueSectionHeader(
                            expanded = true,
                            title = "Upcoming",
                            titleColor = MaterialTheme.colorScheme.onSurface,
                            baseCurrency = "EUR",
                            income = 2_100.0,
                            expenses = 750.0,
                            setExpanded = {},
                        )
                    }
                }
            }
        }
    }

    // The lines of text on the panel: the runs of its rows with ink between the text's start and the
    // screen's middle, short of the fold's arrow at the row's end.
    private fun textLines(): Int {
        val image = checkNotNull(frame)
        val inside = (PanelInside * PxPerDp).toInt()
        val textStart = (TextStart * PxPerDp).toInt()
        val rows = (0 until image.height).filter { y ->
            colorDistance(image.getRGB(inside, y), panel) < SamePanel &&
                (textStart until image.width / 2).any { x -> colorDistance(image.getRGB(x, y), panel) > Ink }
        }
        return rows.runs().size
    }

    private companion object {
        // The Pixel 6 Pro's width at 3.5 pixels a dp: 360 dp.
        const val NarrowWidth = 1_260

        // In dp from the screen's left: a column of the panel left of its text, which starts after
        // the panel's 16 dp margin and its own 16 dp.
        const val PanelInside = 24
        const val TextStart = 32

        // The panel's own color, give or take; and a stroke of a letter on it.
        const val SamePanel = 12
        const val Ink = 120
    }
}
