package com.nivy.quickadd

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.data.model.QuickAdd
import com.nivy.design.system.colors.Palette
import com.nivy.quickadd.list.QuickAddsState
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewQuickAdd
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.Locale
import java.util.UUID
import com.nivy.quickadd.list.UI as QuickAddList

/**
 * The quick adds come and go in a fifth of a second: one deleted fades out where it was, and in
 * another order they slide to their new places. Measured on frames 20 ms apart, the list changing
 * once the first frame is drawn, its rows told apart by their icons' colors.
 */
class QuickAddRowMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `another order, the rows slide to their places`() {
        // given
        val before = atRest(listOf(Metro, Coffee, Lunch))
        val after = atRest(listOf(Coffee, Metro, Lunch))

        // when
        animate(from = listOf(Metro, Coffee, Lunch), to = listOf(Coffee, Metro, Lunch))

        // then
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the list changes", change > 0)
        // The metro, first, goes second: the list draws it over the coffee it passes.
        val (metro, from) = before.icons().first()
        val to = after.icons()[1].also { assertTrue("the metro goes second", it.color == metro) }.top
        val now = frames.after(change, 100).top(metro)
        assertTrue("100 ms in, the row lies between its places: $from < $now < $to", now in from + 1 until to)
        assertTrue("300 ms in, the list is drawn as at rest", frames.after(change, 300).same(after))
    }

    @Test
    fun `a quick add deleted fades out`() {
        // given
        val before = atRest(listOf(Metro, Coffee, Lunch))
        val after = atRest(listOf(Metro, Coffee))

        // when
        animate(from = listOf(Metro, Coffee, Lunch), to = listOf(Metro, Coffee))

        // then
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the list changes", change > 0)
        val (lunch, top) = before.icons().last()
        val shown = frames.after(change, 100).drawn(top + Inside, lunch, before.page())
        assertTrue("100 ms in, the row deleted is partly drawn: %.2f".format(shown), shown in Partly)
        assertTrue("300 ms in, the list is drawn as at rest", frames.after(change, 300).same(after))
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: List<QuickAdd>, to: List<QuickAdd>) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var quickAdds by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                quickAdds = to
            }
            Screen(quickAdds)
        }
    }

    // [quickAdds] drawn as they rest, the frames taken so far dropped.
    private fun atRest(quickAdds: List<QuickAdd>): BufferedImage {
        paparazzi.snapshot { Screen(quickAdds) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Screen(quickAdds: List<QuickAdd>) {
        NivyPreview(theme = Theme.LIGHT) {
            QuickAddList(
                state = QuickAddsState(quickAdds.toImmutableList(), BaseData, reorderVisible = false),
                onEvent = {},
            )
        }
    }

    // A row's icon: its color, and its first row in the [Column] the icons are measured on.
    private data class Icon(val color: Int, val top: Int)

    // The rows' icons, top to bottom: the runs of one tint in the [Column], long enough to be one.
    private fun BufferedImage.icons(): List<Icon> {
        val icons = mutableListOf<Icon>()
        var y = 0
        while (y < height) {
            val color = getRGB(Column, y)
            var end = y
            while (end + 1 < height && getRGB(Column, end + 1) == color) end++
            if (color.tinted() && end - y + 1 >= IconRun) icons += Icon(color, y)
            y = end + 1
        }
        return icons
    }

    // Whether this color has a hue: the page and the text are grey.
    private fun Int.tinted(): Boolean {
        val channels = listOf(shr(16) and 0xFF, shr(8) and 0xFF, and(0xFF))
        return channels.max() - channels.min() > Hue
    }

    // How much of [color] is drawn over the [page] on the [Column]'s row [y]; NaN when another color is.
    private fun BufferedImage.drawn(y: Int, color: Int, page: Int): Double {
        val pixel = getRGB(Column, y)
        val whole = colorDistance(color, page)
        val between = colorDistance(pixel, page) + colorDistance(pixel, color) <= whole + Rounding
        return if (between) colorDistance(pixel, page).toDouble() / whole else Double.NaN
    }

    // The first row the [color] is drawn on in the [Column], or -1.
    private fun BufferedImage.top(color: Int): Int = (0 until height).firstOrNull { getRGB(Column, it) == color } ?: -1

    // The page's color, above the title.
    private fun BufferedImage.page(): Int = getRGB(0, 0)

    // Whether this frame is [other], pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage): Boolean =
        getRGB(0, 0, width, height, null, 0, width).contentEquals(other.getRGB(0, 0, width, height, null, 0, width))

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private companion object {
        val Bank = previewAccount("Main Bank", Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Cash = previewAccount("Cash", Palette.Green, icon = "cash", currency = "EUR", id = UUID(0, 11))
        val Transport = category("Transport", Palette.Blue, "transport", 20)
        val Bar = category("Bar", Palette.Orange3, "coffee", 21)
        val EatingOut = category("Eating out", Palette.Red3, "restaurant", 22)

        val BaseData = AppBaseData(
            baseCurrency = "EUR",
            accounts = persistentListOf(Bank, Cash),
            categories = persistentListOf(Transport, Bar, EatingOut),
        )

        // Three of the screenshots' quick adds, each its category's tint.
        val Metro = previewQuickAdd("Metro", TransactionType.EXPENSE, Bank, 2.2, Transport)
        val Coffee = previewQuickAdd("Coffee", TransactionType.EXPENSE, Cash, 1.3, Bar)
        val Lunch = previewQuickAdd("Lunch", TransactionType.EXPENSE, Bank, null, EatingOut)

        fun category(name: String, color: Color, icon: String, id: Long) =
            previewCategory(name, color, icon, id = UUID(0, id))
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// The column, in px, the icons are measured on: in their circles, left of the symbols in them.
private const val Column = (28 * PxPerDp).toInt()

// The fewest rows, in px, a run of one tint takes to be an icon: most of its circle's height there.
private const val IconRun = 40

// How far apart, out of 255, a tint's channels lie at least: the icons' tints are light.
private const val Hue = 4

// How far, in px, into the row deleted its color is read.
private const val Inside = 4

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 3

// How much of the color counts as part of it.
private val Partly = 0.05..0.95
