package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import app.cash.paparazzi.DeviceConfig
import com.android.resources.Density
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.components.bottomBarColor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * On a phone 360 dp wide, as many are, the island keeps Accounts' name, the longest, whole, and the
 * other tabs' icons whole beside it: each drawn as big as on a wide phone. Measured on the bar as
 * it's drawn on each, in dp: the selected tab is its tint's pixels, the name the last run of ink in
 * it, the icons the runs of columns after it whose ink is taller than a name's letters.
 */
class IslandNarrowPhoneTest {
    private var frame: BufferedImage? = null
    private var surface = 0
    private var tint = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Before
    fun island() {
        AppBottomBar.style = BottomBarStyle.ISLAND
    }

    @After
    fun pill() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `on a narrow phone, Accounts' name and the other icons are whole`() {
        // given
        val wide = Bar(render(), PxPerDp)

        // when
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        val narrow = Bar(render(), NarrowPxPerDp)

        // then
        assertEquals("the name's width (dp)", wide.name.width, narrow.name.width, Whole)
        assertTrue("room after the name: ${narrow.afterName} dp", narrow.afterName >= MinRoomAfterName)
        assertEquals("icons after Accounts'", 2, narrow.icons.size)
        wide.icons.zip(narrow.icons).forEachIndexed { index, (before, after) ->
            val tab = MainTab.entries[index + 2]
            assertEquals("$tab's icon's width (dp)", before.width, after.width, Whole)
            assertEquals("$tab's icon's height (dp)", before.height, after.height, Whole)
        }
        val home = narrow.home
        assertEquals("Home's icon's width (dp)", wide.home.width, home.width, Whole)
        assertEquals("Home's icon's height (dp)", wide.home.height, home.height, Whole)
    }

    private fun render(): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                tint = MainTab.ACCOUNTS.bottomBarColor.tinted(MaterialTheme.colorScheme.surface).fill.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    SampleBottomBar(tab = MainTab.ACCOUNTS)
                }
            }
        }
        return frame!!
    }

    // A drawing's size, in dp.
    private class Size(val width: Double, val height: Double)

    // What's measured on a frame drawn at [pxPerDp].
    private inner class Bar(image: BufferedImage, private val pxPerDp: Double) {
        private fun px(dp: Int) = (dp * pxPerDp).toInt()

        private val row =
            image.height - px(IslandMargin + BarHeight - Inset) until image.height - px(IslandMargin + Inset)
        private val tabsEnd = image.width - px(BlockMargin + Inset + PlusSize + Inset)
        private val block = image.bounds(0 until tabsEnd, row) { it == tint }!!
        private val inBlock = image.inkRuns(block.left..block.right, row, background = tint, join = px(JoinGap))
        private val beforeBlock = image.inkRuns(
            xs = px(BlockMargin + Inset) until block.left,
            ys = row,
            background = surface,
            join = px(IconJoinGap),
            tallerThan = px(LettersHeight),
        )
        private val afterBlock = image.inkRuns(
            xs = block.right + 1 until tabsEnd,
            ys = row,
            background = surface,
            join = px(IconJoinGap),
            tallerThan = px(LettersHeight),
        )

        val name = inBlock.last().let { Size(it.width / pxPerDp, it.height / pxPerDp) }
        val afterName = (block.right - inBlock.last().last) / pxPerDp
        val home = beforeBlock.single().let { Size(it.width / pxPerDp, it.height / pxPerDp) }
        val icons = afterBlock.map { Size(it.width / pxPerDp, it.height / pxPerDp) }
    }
}

// A phone 360 dp wide, at 2 px a dp.
private val NarrowPhone = DeviceConfig.PIXEL_6_PRO.copy(
    screenWidth = 720,
    screenHeight = 1600,
    xdpi = 320,
    ydpi = 320,
    density = Density.XHIGH,
)
private const val NarrowPxPerDp = 2.0

// In dp: the blocks' margin, the island's from the bottom, its height, what's inside it 8 dp in,
// the +.
private const val BlockMargin = 16
private const val IslandMargin = 8
private const val BarHeight = 80
private const val Inset = 8
private const val PlusSize = 64

// A name's letters are under 10 dp tall, an icon's drawing over 16 dp: runs of ink taller than 12
// dp are icons. A name's letters are under 3 dp apart; a drawing's columns all have ink.
private const val LettersHeight = 12
private const val JoinGap = 3
private const val IconJoinGap = 1

// Drawn whole, a drawing is as big on either phone, but for a pixel's blend at each edge, half a dp
// at 2 px a dp; the name keeps its 12 dp after it, less its last letter's side bearing.
private const val Whole = 1.0
private const val MinRoomAfterName = 10.5
