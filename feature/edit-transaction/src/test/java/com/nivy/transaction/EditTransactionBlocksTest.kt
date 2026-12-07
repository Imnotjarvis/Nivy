package com.nivy.transaction

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Tag
import com.nivy.data.model.TagId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.domain.data.CustomExchangeRateState
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * The editor's blocks that come and go with what the transaction is open and close in 200 ms: a
 * block grows from nothing as it fades in, or shrinks as it fades out, what's under it following.
 * Measured on frames 20 ms apart, on a screen tall enough to show what's under a block above the
 * amount's panel, the editor changed once the first frame is drawn.
 */
@OptIn(ExperimentalFoundationApi::class)
class EditTransactionBlocksTest {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = ScreenHeight) { frames += it }

    @Test
    fun `the card choice opens under the date, what's under it sliding down`() {
        // given
        val withCards = Expense.copy(creditCards = persistentListOf(Visa))
        val from = atRest(Expense)
        val rest = atRest(withCards)

        // when
        animate(from = Expense, to = withCards)

        // then
        moving(from = from, rest = rest, block = rest)
    }

    @Test
    fun `the due date closes, keeping its date while it goes`() {
        // given
        val planned = Expense.copy(dateTime = null, dueDate = Due, repeatable = false)
        val plain = Expense.copy(repeatable = false)
        val from = atRest(planned)
        val rest = atRest(plain)

        // when
        animate(from = planned, to = plain)

        // then
        moving(from = from, rest = rest, block = from)
    }

    @Test
    fun `a block there from the start is drawn at once`() {
        // given
        val planned = Expense.copy(
            dateTime = null,
            dueDate = Due,
            repeatable = false,
            creditCards = persistentListOf(Visa),
            creditCard = Visa,
            chargeDate = Charge,
        )
        val rest = atRest(planned)

        // when
        animate(from = planned, to = planned)

        // then
        assertTrue("the first frame is drawn as at rest", frames.first().same(rest))
    }

    @Test
    fun `as the transaction is read, a block that comes is drawn at once`() {
        // given
        val withCards = Expense.copy(creditCards = persistentListOf(Visa))
        val rest = atRest(withCards)

        // when
        animate(from = Expense.copy(loaded = false), to = withCards)

        // then
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the editor changes", change > 0)
        assertTrue(
            "from the frame the block comes in, the editor is drawn as at rest",
            frames.drop(change).all { it.same(rest) },
        )
    }

    // What a block coming or going does, checked against [from] and [rest], the editor at rest before
    // and after, and [block], the one of them the block is drawn in: the first frame is drawn as at
    // rest; 80 ms in, what's under the block lies between its places, and what shows of the block above
    // it is the block partly faded; 300 ms in, the frame is drawn as at rest.
    private fun moving(from: BufferedImage, rest: BufferedImage, block: BufferedImage) {
        assertTrue("the editor is drawn as at rest as it shows", frames.first().same(from))
        val change = frames.indexOfFirst { !it.same(frames.first()) }
        assertTrue("the editor changes", change > 0)
        val at = frames.after(change, 80)
        val top = (0 until from.height).first { !from.row(it).contentEquals(rest.row(it)) }
        val page = from.getRGB(0, top)
        // What's under the block, drawn at rest where the block isn't, from where the frame 80 ms in
        // draws otherwise.
        val without = if (block === rest) from else rest
        val changed = (0 until at.height).firstOrNull { !at.row(it).contentEquals(without.row(it)) } ?: top
        val under = without.band(without.drawnFrom(changed, page))
        val (old, new) = from.find(under, changed) to rest.find(under, changed)
        val now = at.find(under, changed)
        assertTrue(
            "80 ms in, what's under the block lies between its places: $old, $now, $new",
            now in minOf(old, new) + 1 until maxOf(old, new),
        )
        val shown = at.faded(block, changed until now, page)
        assertTrue("80 ms in, the block is drawn partly: %.2f".format(shown), shown in Partly)
        assertTrue("300 ms in, the frame is drawn as at rest", frames.after(change, 300).same(rest))
    }

    // The editor drawn with [from], then [to] once the first frame is drawn.
    private fun animate(from: EditTransactionViewState, to: EditTransactionViewState) {
        paparazzi.gif(start = 0, end = Duration, fps = Fps) {
            var state by remember { mutableStateOf(from) }
            LaunchedEffect(Unit) {
                withFrameNanos {}
                state = to
            }
            Editor(state)
        }
    }

    // The editor drawn as it rests with [state], the frames taken so far dropped.
    private fun atRest(state: EditTransactionViewState): BufferedImage {
        paparazzi.snapshot { Editor(state) }
        return frames.removeAt(frames.lastIndex).also { frames.clear() }
    }

    @Composable
    private fun Editor(state: EditTransactionViewState) {
        NivyPreview(theme = Theme.LIGHT, timeProvider = FixedTime) {
            UI(
                // An existing transaction: a new one opens the amount panel at once.
                screen = EditTransactionScreen(initialTransactionId = UUID(0, 1), type = state.transactionType),
                state = state,
                onEvent = {},
            )
        }
    }

    // The first row from [top] on that draws something on [background].
    private fun BufferedImage.drawnFrom(top: Int, background: Int): Int =
        (top until height).first { y -> row(y).any { it != background } }

    // The rows from [top] on, Band of them.
    private fun BufferedImage.band(top: Int): List<IntArray> = (top until top + Band).map { row(it) }

    // The first row from [top] on where [band] is drawn, or -1: text moved to another row can be drawn
    // a few pixels off.
    private fun BufferedImage.find(band: List<IntArray>, top: Int): Int =
        (top..height - band.size).firstOrNull { y -> misses(band, y) <= Misses } ?: -1

    // How many pixels of [band] this frame draws otherwise from row [y] on, counted up to past Misses.
    private fun BufferedImage.misses(band: List<IntArray>, y: Int): Int {
        var misses = 0
        for (i in band.indices) {
            val drawn = row(y + i)
            misses += drawn.indices.count { drawn[it] != band[i][it] }
            if (misses > Misses) break
        }
        return misses
    }

    // How much of [block] this frame draws on [rows], over [background]: every pixel lies between the
    // two, and of the ones drawn at all, the middle share; NaN when a pixel is something else.
    private fun BufferedImage.faded(block: BufferedImage, rows: IntRange, background: Int): Double {
        val shares = mutableListOf<Double>()
        for (y in rows) {
            val drawn = row(y)
            val full = block.row(y)
            for (x in drawn.indices) {
                val whole = colorDistance(full[x], background)
                val between = colorDistance(drawn[x], background) + colorDistance(drawn[x], full[x])
                if (between > whole + Rounding) return Double.NaN
                val share = colorDistance(drawn[x], background).toDouble() / whole
                if (whole > Strong && share > Faint) shares += share
            }
        }
        return shares.sorted().getOrElse(shares.size / 2) { Double.NaN }
    }

    // Row [y].
    private fun BufferedImage.row(y: Int): IntArray = getRGB(0, y, width, 1, null, 0, width)

    // Whether this frame is [other], pixel for pixel.
    private fun BufferedImage.same(other: BufferedImage): Boolean =
        (0 until height).all { row(it).contentEquals(other.row(it)) }

    // The frame [millis] after the one at [index].
    private fun List<BufferedImage>.after(index: Int, millis: Int) =
        this[(index - 1 + millis / FrameMillis).coerceAtMost(lastIndex)]
}

// 20 ms a frame, over most of a second.
private const val Fps = 50
private const val FrameMillis = 1000 / Fps
private const val Duration = 600L

// A screen 1,200 dp tall, in px: what's under a block shows above the amount's panel.
private const val ScreenHeight = 4200

// How many rows of what's under a block are looked for: enough to take in its text.
private const val Band = 100

// How many of its pixels a band found elsewhere may be drawn otherwise.
private const val Misses = 200

// How far, in the sum of its channels, a color blended over another may lie off the line between them.
private const val Rounding = 6

// How far from the page, in the sum of its channels, a pixel of the block lies to be weighed, and how
// much of it must show to count as drawn.
private const val Strong = 60
private const val Faint = 0.02

// How much of the block counts as partly drawn.
private val Partly = 0.05..0.95

/** November 7, 2026, noon, in UTC. */
private val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

private val Bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR")
private val Revolut = previewAccount("Revolut", color = Palette.Nivy, icon = "revolut", currency = "USD")
private val Groceries = previewCategory("Groceries", Palette.Green, "groceries")
private val Holiday = Tag(
    id = TagId(UUID.nameUUIDFromBytes("Holiday".toByteArray())),
    name = NotBlankTrimmedString.unsafe("Holiday"),
    creationTimestamp = Instant.parse("2026-01-01T00:00:00Z"),
)

// A credit card of the bank's, the day a purchase on it is charged, and a planned payment's due date.
private val Visa = CreditCard(
    id = CreditCardId(UUID(0, 7)),
    account = Bank.id,
    name = NotBlankTrimmedString.unsafe("Visa"),
    chargeDay = 5,
    statementClosingDay = null,
    creditLimit = null,
)
private val Charge = LocalDateTime.of(2026, 12, 5, 12, 0)
private val Due = Instant.parse("2026-11-20T12:00:00Z")

// The expense of the screenshot tests, saved and paid.
private val Expense = EditTransactionViewState(
    transactionType = TransactionType.EXPENSE,
    initialTitle = "Groceries at Lidl",
    titleSuggestions = persistentListOf(),
    currency = "EUR",
    description = "Weekly shop",
    dateTime = Instant.parse("2026-11-03T17:30:00Z"),
    dueDate = null,
    creditCards = persistentListOf(),
    creditCard = null,
    chargeDate = null,
    canMoveChargeEarlier = false,
    accounts = persistentListOf(Bank, Revolut),
    categories = persistentListOf(Groceries),
    mostUsedCategories = persistentListOf(),
    account = Bank,
    toAccount = null,
    category = Groceries,
    amount = 42.5,
    canSave = true,
    hasChanges = false,
    displayLoanHelper = EditTransactionDisplayLoan(),
    repeatable = true,
    backgroundProcessingStarted = false,
    customExchangeRateState = CustomExchangeRateState(),
    tags = persistentListOf(Holiday),
    transactionAssociatedTags = persistentListOf(Holiday.id),
    leftOut = false,
    loaded = true,
)
