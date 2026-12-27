package com.nivy.categories

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.Theme
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.IconAsset
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.SortOrder
import com.nivy.wallet.ui.PreviewDarkGreen
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.Locale
import java.util.UUID

/**
 * The categories come and go in 200 ms: a row that leaves fades out where it was, and
 * the rows under it, or in another order, slide to their new places. Measured on frames 20 ms
 * apart, the screen changing once the first frame is drawn, its cards told apart by their headers'
 * colors.
 */
class CategoryRowMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a search narrowed, the rows that leave fade out and the rest slide up`() {
        // given
        val all = state(Categories, searchBar = true)
        val found = state(Categories.matching("s"), searchBar = true)
        val before = atRest(all)
        val after = atRest(found)

        // when
        animate(from = all, to = found)

        // then
        val page = before.page()
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the screen changes", change > 0)
        val at = frames.after(change, 80)
        val (funColor, funTop) = before.headers()[1]
        val shown = at.drawn(funTop + Inside, funColor, page)
        assertTrue("80 ms in, the row that leaves is partly drawn: %.2f".format(shown), shown in Partly)
        val (groceries, from) = before.headers()[2]
        val to = after.headers().first { it.color == groceries }.top
        val now = at.top(groceries)
        assertTrue(
            "80 ms in, the row that stays lies between its places: $to < $now < $from",
            now in to + 1 until from,
        )
        assertTrue("300 ms in, the screen is drawn as at rest", frames.after(change, 300).same(after))
    }

    @Test
    fun `another order, the rows slide to their places`() {
        // given
        val chosen = state(Categories)
        val alphabetical = state(Categories.inOrder(SortOrder.ALPHABETICAL))
        val before = atRest(chosen)
        val after = atRest(alphabetical)

        // when
        animate(from = chosen, to = alphabetical)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the screen changes", change > 0)
        // Shisha, first, goes last: the list draws it over the rows it passes.
        val (shisha, from) = before.headers().first()
        val to = after.headers().last().also { assertTrue("Shisha goes last", it.color == shisha) }.top
        val now = frames.after(change, 80).top(shisha)
        assertTrue("80 ms in, the row lies between its places: $from < $now < $to", now in from + 1 until to)
        assertTrue("300 ms in, the screen is drawn as at rest", frames.after(change, 300).same(after))
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: CategoriesScreenState, to: CategoriesScreenState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                state = to
            }
            Screen(state)
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: CategoriesScreenState): BufferedImage {
        paparazzi.snapshot { Screen(state) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Screen(state: CategoriesScreenState) {
        NivyPreview(theme = Theme.LIGHT) {
            UI(state = state)
        }
    }

    // A card's header: its color, and its first row in the [Column] the headers are measured on.
    private data class Header(val color: Int, val top: Int)

    // The cards' headers, top to bottom: the long runs of one color in the [Column], the page's aside.
    private fun BufferedImage.headers(): List<Header> {
        val page = page()
        val headers = mutableListOf<Header>()
        var y = 0
        while (y < height) {
            val color = getRGB(Column, y)
            var end = y
            while (end + 1 < height && getRGB(Column, end + 1) == color) end++
            if (color != page && end - y + 1 >= HeaderRun) headers += Header(color, y)
            y = end + 1
        }
        return headers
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
        // Three of the screenshots' categories, in the order chosen for them.
        val Categories = listOf(
            category(1, "Shisha", PreviewDarkGreen, "drink", order = 0),
            category(2, "Fun", Palette.Orange, "game", order = 1),
            category(3, "Groceries", Palette.Green, "groceries", order = 2),
        ).inOrder(SortOrder.DEFAULT)

        fun state(categories: List<CategoryData>, searchBar: Boolean = false) = CategoriesScreenState(
            baseCurrency = "BGN",
            categories = categories.toImmutableList(),
            allCategories = Categories.toImmutableList(),
            compactCategoriesModeEnabled = false,
            showCategorySearchBar = searchBar,
        )

        fun category(n: Long, name: String, color: Color, icon: String, order: Int) = CategoryData(
            category = Category(
                id = CategoryId(UUID(0, n)),
                name = NotBlankTrimmedString.unsafe(name),
                color = ColorInt(color.toArgb()),
                icon = IconAsset.unsafe(icon),
                orderNum = order.toDouble(),
            ),
            monthlyBalance = 820.0,
            monthlyExpenses = 340.0,
            monthlyIncome = 400.0,
        )
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// The column, in px, the headers are measured on: inside the cards, left of their icons.
private const val Column = (28 * PxPerDp).toInt()

// The fewest rows, in px, a run of one color takes to be a header.
private const val HeaderRun = 250

// How far, in px, into the row that leaves its color is read.
private const val Inside = 4

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 3

// How much of the color counts as part of it.
private val Partly = 0.05..0.95
