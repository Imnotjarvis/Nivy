package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.TestLock
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The list that accounts, categories, budgets, loans and quick adds are put in another order with, each
 * row moved by its handle: what the phone plays meanwhile, and what Done saves, the order it shows.
 */
class ReorderModalTest : FingerTest() {
    private data class Row(val name: Char, val amount: Int)

    // The dialog as its page has it: open until it's dismissed, with the amounts the page has loaded.
    private var open by mutableStateOf(true)
    private var names = "ABCDE"
    private var amount by mutableIntStateOf(0)

    // What each tap on Done saved.
    private val saved = mutableListOf<List<Row>>()

    @Test
    fun `a row clicks as it's picked up, then ticks at each row it passes and as it's let go`() {
        // when: past the next two
        touch({ Rows() }) { listOf(handle(row = 0f), handle(row = 2.2f)) }

        // then
        felt shouldBe listOf(
            HapticFeedbackType.LongPress,
            HapticFeedbackType.SegmentTick,
            HapticFeedbackType.SegmentTick,
            HapticFeedbackType.GestureEnd,
        )
    }

    @Test
    fun `a row let go where it was passes none`() {
        // when
        touch({ Rows() }) { listOf(handle(row = 0f)) }

        // then
        felt shouldBe listOf(HapticFeedbackType.LongPress, HapticFeedbackType.GestureEnd)
    }

    @Test
    fun `a row dragged down past three others at once is saved after them`() {
        // when: so fast that it's seen where it was, then past all three
        touches({ Rows() }) {
            touch(listOf(handle(row = 0f), handle(row = 3.2f)), legFrames = 2)
            rest()
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("BCDAE")
    }

    @Test
    fun `a row dragged up past three others at once is saved before them`() {
        // when
        touches({ Rows() }) {
            touch(listOf(handle(row = 4f), handle(row = 0.8f)), legFrames = 2)
            rest()
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("AEBCD")
    }

    @Test
    fun `a row dragged past the next one is saved after it`() {
        // when
        touches({ Rows() }) {
            touch(listOf(handle(row = 0f), handle(row = 1.2f)))
            rest()
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("BACDE")
    }

    @Test
    fun `Done tapped as soon as a row is let go saves where it is`() {
        // when: before it has settled in its place
        touches({ Rows() }) {
            touch(listOf(handle(row = 0f), handle(row = 2.2f)))
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("BCADE")
    }

    @Test
    fun `a page that loads its items again meanwhile loses no move`() {
        // when
        touches({ Rows() }) {
            touch(listOf(handle(row = 0f), handle(row = 2.2f)))
            amount++
            rest()
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("BCADE")
    }

    @Test
    fun `a row moved stays there as the app is locked and unlocked, for the next move to go on from`() {
        // given
        val lock = TestLock()

        // when: the first row past the next two, then the one that's first by then past its next
        touches({ lock.Under { Rows() } }) {
            touch(listOf(handle(row = 0f), handle(row = 2.2f)), legFrames = 5)
            for (step in lock.steps) {
                step()
                rest()
            }
            touch(listOf(handle(row = 0f), handle(row = 1.2f)), legFrames = 5)
            rest()
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("CBADE")
    }

    @Test
    fun `a second tap on Done, as the dialog closes, saves nothing more`() {
        // when
        touches({ Rows() }) {
            touch(listOf(handle(row = 0f), handle(row = 2.2f)))
            rest()
            touch(listOf(done()))
            touch(listOf(done()))
        }

        // then
        saved.names() shouldBe listOf("BCADE")
    }

    @Test
    fun `Done with no row moved saves nothing`() {
        // when
        touch({ Rows() }) { listOf(done()) }

        // then
        open shouldBe false
        saved.shouldBeEmpty()
    }

    @Test
    fun `a finger that goes on up past the list's end, then down, is the list's, not the sheet's`() {
        // given: a few more rows than fit
        names = "ABCDEFGHIJKLMNOP"

        // when
        touches({ Rows() }) {
            val row = Offset(x = 400f, y = 1400f)
            touch(listOf(row, row - Offset(x = 0f, y = 1000f)), legFrames = 5)
            rest()
            touch(listOf(row, row - Offset(x = 0f, y = 200f), row + Offset(x = 0f, y = 200f)), legFrames = 10)
        }

        // then
        open shouldBe true
    }

    @Test
    fun `the sheet its list pulls down closes, though the finger rests before it lifts`() {
        // when: 120 dp down, past where it closes
        touch({ Rows() }) { listOf(row(), row() + Offset(x = 0f, y = 240f)) }

        // then
        open shouldBe false
    }

    @Test
    fun `one pulled down less goes back to its place`() {
        var before = 0f
        var after = 0f

        // when: 60 dp down
        touches({ Rows() }) {
            before = part(Title).top
            touch(listOf(row(), row() + Offset(x = 0f, y = 120f)))
            rest()
            after = part(Title).top
        }

        // then
        open shouldBe true
        after shouldBe before
    }

    @Composable
    private fun Rows() = NivyPreview {
        ReorderModal(
            visible = open,
            initialItems = names.map { Row(name = it, amount = amount) },
            dismiss = { open = false },
            onReordered = { saved += it },
        ) { _, _ -> Box(Modifier.fillMaxWidth().height(RowHeight.dp)) }
    }

    // The middle of the handle of the [row]-th from the top, at 2 pixels a dp: it's 24 dp in and 24 dp
    // wide, and the list starts 24 dp under its title.
    private fun handle(row: Float) = Offset(x = 72f, y = part(Title).bottom + 48f + (row + 0.5f) * RowHeight * 2)

    // A row, off its handle.
    private fun row() = handle(row = 1f) + Offset(x = 300f, y = 0f)

    private fun done() = part("reorder_done").center

    private fun List<List<Row>>.names() = map { rows -> rows.joinToString("") { it.name.toString() } }

    private companion object {
        const val Title = "Reorder"
        const val RowHeight = 56
    }
}
