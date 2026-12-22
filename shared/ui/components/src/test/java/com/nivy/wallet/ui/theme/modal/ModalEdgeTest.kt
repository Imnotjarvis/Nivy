package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Where a dialog's sheet starts shows: in dark the sheet is as black as the page it covers, and has a
 * line along its top; in light the page, dimmed, is enough. Read from the pixels down the middle of
 * the screen, where the sheet has nothing in it.
 */
class ModalEdgeTest {
    private var frame: BufferedImage? = null

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `in dark, a line in the panels' grey is where the sheet starts`() {
        // when
        val colors = colorsDownTheMiddle(Theme.DARK)

        // then: the page, the line, the sheet
        colors.map { it.color } shouldBe listOf(TrueBlack, CardDark, TrueBlack).map { it.toArgb() }
        colors[1].rows shouldBe (2 * PxPerDp).toInt()
    }

    @Test
    fun `in light, the sheet starts on the dimmed page, without a line`() {
        // when
        val colors = colorsDownTheMiddle(Theme.LIGHT)

        // then
        colors shouldHaveSize 2
        colors.last().color shouldBe White.toArgb()
    }

    private class Run(val color: Int, val rows: Int)

    // The colors met going down the middle of the screen, from under the status bar's shade.
    private fun colorsDownTheMiddle(theme: Theme): List<Run> {
        paparazzi.snapshot {
            NivyPreview(theme = theme) {
                NivyModal(id = null, visible = true, dismiss = {}, primaryAction = {}) {
                    Spacer(Modifier.height(200.dp))
                }
            }
        }
        val image = frame!!
        val runs = mutableListOf<Run>()
        for (y in (100 * PxPerDp).toInt() until image.height) {
            val color = image.getRGB(image.width / 2, y)
            val last = runs.lastOrNull()
            if (last?.color == color) runs[runs.lastIndex] = Run(color, last.rows + 1) else runs += Run(color, 1)
        }
        return runs
    }
}
