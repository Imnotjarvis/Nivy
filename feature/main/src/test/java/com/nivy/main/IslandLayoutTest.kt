package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.colors.tinted
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.components.BottomBarMessage
import com.nivy.wallet.ui.theme.components.bottomBarColor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * The island: one block the blocks' margin from the screen's sides, 8 dp above its bottom, as tall
 * as the other bars, the + inside it 8 dp from its end and bottom. Home's tab, selected, is a block
 * as tall as the +, 8 dp inside the island's start, as wide as its icon and name with 12 dp before
 * and after them; the other three share what's left before the + equally. Measured on the bar as
 * it's drawn: the island is its fill's pixels inside its 1 dp edge, the + and the selected tab
 * their fills', the other tabs their icons' ink.
 */
class IslandLayoutTest {
    private var frame: BufferedImage? = null
    private var surface = 0
    private var tint = 0
    private var message = 0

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
    fun `the island floats above the screen's bottom, the + nested in it`() {
        // when
        val image = render { SampleBottomBar() }

        // then
        val island = image.island()
        assertDp("the island's start", BlockMargin, dp(island.left) - Edge)
        assertDp("its end", BlockMargin, dp(image.width - (island.right + 1)) - Edge)
        assertDp("its room to the bottom", IslandMargin, dp(image.height - (island.bottom + 1)) - Edge)
        assertDp("its height", BarHeight, dp(island.height) + 2 * Edge)
        val plus = image.plus()
        assertDp("the +'s room to the screen's end", BlockMargin + Inset, dp(image.width - (plus.right + 1)))
        assertDp("its room to the bottom", IslandMargin + Inset, dp(image.height - (plus.bottom + 1)))
        assertDp("its width", PlusSize, dp(plus.width))
        assertDp("its height", PlusSize, dp(plus.height))
    }

    @Test
    fun `the selected tab is a block as wide as its icon and name, nested in the island`() {
        // when
        val image = render { SampleBottomBar() }

        // then
        val block = image.selectedBlock()
        val plus = image.plus()
        assertDp("the block's start", BlockMargin + Inset, dp(block.left))
        assertDp("its top, the +'s", dp(plus.top), dp(block.top))
        assertDp("its bottom, the +'s", dp(plus.bottom), dp(block.bottom))
        // Its icon is centered in a 24 dp box, the drawing a little narrower than the box; the
        // name's letters stand up to their side bearing in from where the text ends.
        val runs = image.inkRuns(
            xs = block.left..block.right,
            ys = block.top..block.bottom,
            background = tint,
            join = px(JoinGap),
        )
        val icon = runs.first()
        val name = runs.last()
        assertDp("before the icon's box", ContentRoom, dp(icon.first - block.left) - (IconBox - dp(icon.width)) / 2)
        assertEquals("after the name (dp)", ContentRoom, dp(block.right - name.last), SideBearing)
    }

    @Test
    fun `the other tabs share the rest equally`() {
        // when
        val image = render { SampleBottomBar() }

        // then: each icon in the middle of a third of what's between the block and the tabs' end
        val block = image.selectedBlock()
        val island = image.island()
        val end = image.width - px(BlockMargin + Inset + PlusSize + Inset)
        val icons = image.inkRuns(
            xs = block.right + 1 until end,
            ys = island.top..island.bottom,
            background = surface,
            join = px(JoinGap),
        )
        assertEquals("icons after the selected tab", 3, icons.size)
        val share = (end - (block.right + 1)) / 3.0
        icons.forEachIndexed { index, icon ->
            val expected = block.right + 1 + share * (index + 0.5)
            val tab = MainTab.entries[index + 1]
            assertEquals("$tab's icon's middle (dp)", expected / PxPerDp, icon.center / PxPerDp, Centered)
        }
    }

    @Test
    fun `the message sits 12 dp above the island`() {
        // given the island alone: the message's shadow falls on its top
        val island = render { SampleBottomBar() }.island()

        // when
        val image = render {
            SampleBottomBar()
            BottomBarMessage(visible = true, text = "Added Coffee, 1.20 EUR", action = "Undo", onAction = {})
        }

        // then
        val box = image.bounds(0 until image.width, 0 until island.top) { it == message }!!
        assertDp("from the message to the island", MessageGap, dp(island.top - (box.bottom + 1)) - Edge)
    }

    private fun render(content: @Composable BoxWithConstraintsScope.() -> Unit): BufferedImage {
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                tint = MainTab.HOME.bottomBarColor.tinted(MaterialTheme.colorScheme.surface).fill.toArgb()
                message = MaterialTheme.colorScheme.onSurface.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize(), content = content)
            }
        }
        return frame!!
    }

    // The island's fill, at the screen's bottom: the page around it is a shade apart; the message's
    // text, above it, is the same color.
    private fun BufferedImage.island() =
        bounds(0 until width, height - px(IslandMargin + BarHeight + 2) until height) { it == surface }!!

    // The +: its fill, the accent, at the screen's end.
    private fun BufferedImage.plus() =
        bounds(width - px(PlusRegion) until width, height - px(Lower) until height) {
            colorDistance(it, Accent) < Near
        }!!

    // Home's block: its tint's pixels, in the island's first half.
    private fun BufferedImage.selectedBlock() =
        bounds(0 until width / 2, height - px(Lower) until height) { it == tint }!!

    private fun assertDp(message: String, expected: Int, actual: Double) =
        assertEquals("$message (dp)", expected.toDouble(), actual, Tolerance)

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("$message (dp)", expected, actual, Tolerance)

    private fun px(dp: Int) = (dp * PxPerDp).toInt()

    private fun dp(px: Int) = px / PxPerDp
}

// In dp: the blocks' margin from the screen's sides; the island's from its bottom and its height;
// what sits inside it, 8 dp in; the +; the selected tab's room before its icon's box and after its
// name, the box, and the message's gap above the island.
private const val BlockMargin = 16
private const val IslandMargin = 8
private const val BarHeight = 80
private const val Inset = 8
private const val PlusSize = 64
private const val ContentRoom = 12.0
private const val IconBox = 24.0
private const val MessageGap = 12

// The island's edge, outside its fill, in dp.
private const val Edge = 1.0

// Where to look: the screen's lower part, and its end for the +, in dp.
private const val Lower = 200
private const val PlusRegion = 100

// The accent, the + on Home, and how near its fill's pixels are to it.
private val Accent = Nivy.toArgb()
private const val Near = 40

// Columns of a drawing closer than this are one, in dp: a name's letters, an icon's parts.
private const val JoinGap = 3

// Room on a measured edge, in dp: a pixel's blend either side. A name's last letter stands up to this
// far in from where its text ends; a drawing is centered in its box within this.
private const val Tolerance = 0.5
private const val SideBearing = 1.5
private const val Centered = 1.0
