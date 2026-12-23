package com.nivy.transaction

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Where the editor's page has its amount, its text and its rows, in dp: the text at one edge, and the
 * rows under each other on one panel, with nothing between them, also where a row the transaction
 * doesn't have lies between two of them.
 */
class TransactionRowsLayoutTest {
    private lateinit var root: RootForTest
    private lateinit var frame: BufferedImage

    // Each text, and the row it's read on, the whole of which takes the tap.
    private var texts = emptyMap<String, Rect>()
    private var rows = emptyMap<String, Rect>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        frame = it
        texts = places(merged = false)
        rows = places(merged = true)
    }

    @Test
    fun `rows are 56 dp tall with nothing between them, also across one the transaction doesn't have`() {
        // when: no other account, rate or loan before the category, and no due date after it
        draw(SampleExpense)

        // then
        val names = listOf("Pay with", "Category", "Date", "Tags", "Leave out of statistics")
        names.zipWithNext { name, next ->
            withClue("$next, under $name") {
                text(next).center.y - text(name).center.y shouldBe (56f plusOrMinus Pixel)
            }
        }
        (names - "Date").forEach { name -> withClue(name) { row(name).height shouldBe (56f plusOrMinus Pixel) } }
    }

    @Test
    fun `names are at one edge, 72 dp from the page's, and values end 32 dp from it`() {
        // when
        draw(HolidayMoney)

        // then
        val width = frame.width.toDp()
        val values = mapOf(
            "From" to "Bank",
            "To" to "Travel card",
            "Rate" to "1\u00A0EUR =\u00A01.08\u00A0USD",
            "Category" to "Add",
            "Date" to "5:30 PM",
        )
        values.keys.forEach { name -> withClue(name) { text(name).left shouldBe (72f plusOrMinus Pixel) } }
        // The time is on a chip of its own.
        (values - "Date").values.forEach { value ->
            withClue(value) { text(value).right shouldBe (width - 32f plusOrMinus Pixel) }
        }
        row("5:30 PM").right shouldBe (width - 32f plusOrMinus Pixel)
    }

    @Test
    fun `the panel is 16 dp from the sides, 8 dp under the description, and ends with its last row`() {
        // when
        draw(SampleExpense)

        // then
        val (first, last) = row("Pay with") to row("Leave out of statistics")
        listOf(first, last).forEach {
            it.left shouldBe (16f plusOrMinus Pixel)
            it.right shouldBe (frame.width.toDp() - 16f plusOrMinus Pixel)
        }
        first.top - row("Weekly shop").bottom shouldBe (8f plusOrMinus Pixel)
        // Down the middle of the page, past what's on the rows, the panel's color is there as long as they are.
        val panel = colorAt(first.top + 4f)
        val page = colorAt(first.top - 4f)
        panel shouldNotBe page
        colorAt(last.bottom - 4f) shouldBe panel
        colorAt(last.bottom + 4f) shouldBe page
    }

    @Test
    fun `the amount, the title and the description are at the page's text edge`() {
        // when
        draw(SampleExpense)

        // then
        listOf("42.50 EUR", "Groceries at Lidl", "Weekly shop").forEach { text ->
            withClue(text) { text(text).left shouldBe (24f plusOrMinus Pixel) }
        }
    }

    private fun draw(state: EditTransactionViewState) = paparazzi.snapshot {
        root = LocalView.current as RootForTest
        OnPhone { Editor(state) }
    }

    private fun text(text: String) = texts.getValue(text)

    /** Where the row that reads [text] takes a tap. */
    private fun row(text: String) = rows.getValue(text)

    private fun places(merged: Boolean): Map<String, Rect> =
        root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = merged).flatMap { node ->
            val words = node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
                listOfNotNull(node.config.getOrNull(SemanticsProperties.EditableText)?.text)
            words.map { it to node.boundsInRoot.inDp() }
        }.toMap()

    // What's drawn in the middle of the page, [down] from its top.
    private fun colorAt(down: Float): Int = frame.getRGB(frame.width / 2, (down * PxPerDp).toInt())

    private fun Rect.inDp() = Rect(left.toDp(), top.toDp(), right.toDp(), bottom.toDp())
    private fun Number.toDp(): Float = (toDouble() / PxPerDp).toFloat()

    private companion object {
        // Rounded to a whole pixel here and there.
        const val Pixel = 0.6f
    }
}
