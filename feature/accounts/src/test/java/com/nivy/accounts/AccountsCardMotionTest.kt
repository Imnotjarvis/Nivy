package com.nivy.accounts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.AccountData
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.util.Locale
import java.util.UUID

/**
 * The tab's cards come and go in a fifth of a second: a card that leaves fades out where it was,
 * and the cards and the line under it slide to their new places. Measured on frames 20 ms apart,
 * the tab changing once the first frame is drawn, its compact cards told apart by their headers'
 * colors.
 */
class AccountsCardMotionTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setup() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `a type picked, the other cards fade out and the rest slide up`() {
        // given
        val before = atRest(All)
        val after = atRest(Banks)

        // when
        animate(from = All, to = Banks)

        // then
        val page = before.page()
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the tab changes", change > 0)
        val at = frames.after(change, 100)
        val (cash, cashTop) = before.headers()[1]
        val shown = at.drawn(cashTop + Inside, cash, page)
        assertTrue("100 ms in, the card that leaves is partly drawn: %.2f".format(shown), shown in Partly)
        val (revolut, from) = before.headers()[2]
        val to = after.headers().first { it.color == revolut }.top
        val now = at.top(revolut)
        assertTrue(
            "100 ms in, the card that stays lies between its places: $to < $now < $from",
            now in to + 1 until from,
        )
        assertTrue("300 ms in, the tab is drawn as at rest", frames.after(change, 300).same(after))
    }

    @Test
    fun `the line under the cards slides with them`() {
        // given
        val before = atRest(ArchivedShown)
        val after = atRest(All)

        // when
        animate(from = ArchivedShown, to = All)

        // then
        val page = before.page()
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the tab changes", change > 0)
        val end = frames.after(change, 100).lastInk(page)
        val from = before.lastInk(page)
        val to = after.lastInk(page)
        assertTrue("100 ms in, the line lies between its places: $to < $end < $from", end in to + 1 until from)
        assertTrue("300 ms in, the tab is drawn as at rest", frames.after(change, 300).same(after))
    }

    @Test
    fun `with their animations, the cards rest as the screenshots draw them`() {
        // when
        val animated = atRest(All)
        val still = atRest(All, animated = false)

        // then
        assertTrue("the tab is drawn the same", animated.same(still))
    }

    // [from], then [to], once the first frame is drawn.
    private fun animate(from: AccountsState, to: AccountsState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                state = to
            }
            Tab(state, animated = true)
        }
    }

    // [state] drawn as it rests, the frames taken so far dropped.
    private fun atRest(state: AccountsState, animated: Boolean = true): BufferedImage {
        paparazzi.snapshot { Tab(state, animated) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Tab(state: AccountsState, animated: Boolean) {
        NivyPreview(theme = Theme.LIGHT) {
            UI(state = state, animated = animated)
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

    // The page's color, at the bottom of the frame.
    private fun BufferedImage.page(): Int = getRGB(0, height - 1)

    // The last row anything is drawn on.
    private fun BufferedImage.lastInk(page: Int): Int =
        (height - 1 downTo 0).first { y -> (0 until width).any { x -> getRGB(x, y) != page } }

    // Whether this frame is [other], pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage): Boolean =
        getRGB(0, 0, width, height, null, 0, width).contentEquals(other.getRGB(0, 0, width, height, null, 0, width))

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]

    private companion object {
        val Dsk = account(1, "DSK", Palette.Blue, AccountType.BANK)
        val Cash = account(2, "Cash", Palette.Orange3, AccountType.CASH)
        val Revolut = account(3, "Revolut", Palette.Purple1, AccountType.BANK)
        val Phyre = account(4, "Phyre", Palette.Green, AccountType.OTHER, archived = true)

        // Every unarchived card; the banks only; and with the archived one shown.
        val All = state(listOf(Dsk, Cash, Revolut))
        val Banks = state(listOf(Dsk, Revolut), typeFilter = AccountType.BANK)
        val ArchivedShown = state(listOf(Dsk, Cash, Revolut, Phyre), showArchived = true)

        fun state(shown: List<AccountData>, typeFilter: AccountType? = null, showArchived: Boolean = false) =
            AccountsState(
                baseCurrency = "USD",
                accountsData = persistentListOf(Dsk, Cash, Revolut, Phyre),
                shownAccountsData = shown.toImmutableList(),
                accountTypes = persistentListOf(AccountType.BANK, AccountType.CASH),
                typeFilter = typeFilter,
                archivedCount = 1,
                showArchived = showArchived,
                totalBalanceWithExcluded = "14270.21",
                totalBalanceWithoutExcluded = "14270.21",
                reorderVisible = false,
                compactAccountsModeEnabled = true,
                hideTotalBalance = false,
                loaded = true,
            )

        fun account(n: Long, name: String, color: Color, type: AccountType, archived: Boolean = false) = AccountData(
            account = Account(
                id = AccountId(UUID(0, n)),
                name = NotBlankTrimmedString.unsafe(name),
                color = ColorInt(color.toArgb()),
                asset = AssetCode.unsafe("USD"),
                icon = null,
                includeInBalance = true,
                type = type,
                archived = archived,
                orderNum = n.toDouble(),
            ),
            balance = 1200.0 * n,
            balanceBaseCurrency = null,
            monthlyExpenses = 340.0,
            monthlyIncome = 400.0,
            creditCards = persistentListOf(),
        )
    }
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// The column, in px, the headers are measured on: inside the cards, left of their icons.
private const val Column = (28 * PxPerDp).toInt()

// The fewest rows, in px, a run of one color takes to be a header: more than a chip's.
private const val HeaderRun = 250

// How far, in px, into the card that leaves its color is read.
private const val Inside = 4

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 3

// How much of the color counts as part of it.
private val Partly = 0.05..0.95
