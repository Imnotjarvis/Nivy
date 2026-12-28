package com.nivy.wallet.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import app.cash.paparazzi.DeviceConfig
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/** Where a panel's row has its name, its amount and its share, at any text size on a narrow phone. In dp. */
class InfoRowLayoutTest {
    private lateinit var root: RootForTest
    private var nodes = emptyList<SemanticsNode>()
    private var places = emptyMap<Int, Rect>()
    private var texts = emptyMap<Int, TextLayoutResult>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        // Read while the frame is up.
        nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        places = nodes.associate { it.id to it.place() }
        texts = nodes.mapNotNull { node -> node.laidOut()?.let { node.id to it } }.toMap()
    }

    @Test
    fun `a name that fits is beside its amount, the share at the end`() {
        // when
        draw(textSize = 1f) { Category("Groceries", "130.30 EUR") }

        // then
        text("130.30 EUR").center.y shouldBe (text("Groceries").center.y plusOrMinus Pixel)
        text("25.4%").right shouldBe (row().width - 8f plusOrMinus Pixel)
        row().height shouldBe (48f plusOrMinus Pixel)
    }

    @Test
    fun `a name whose words fit goes on onto a second line, beside its amount`() {
        // when
        draw(textSize = 1f) { Category("Eating out with friends", "130.30 EUR") }

        // then
        lines("Eating out with friends") shouldBe 2
        text("130.30 EUR").top shouldBe (text("Eating out with friends").top plusOrMinus Pixel)
    }

    @Test
    fun `a word with no room beside the amount is whole, and the amount goes under it`() {
        listOf(1f to "1,250.00 EUR", 1.5f to "130.30 EUR").forEach { (textSize, amount) ->
            // when
            draw(textSize) { Category("Entertainment", amount) }

            // then
            lines("Entertainment") shouldBe 1
            text(amount).top shouldBe (text("Entertainment").bottom + 4f plusOrMinus Pixel)
            text(amount).right shouldBeLessThan text("25.4%").left + Pixel
            text("25.4%").right shouldBe (row().width - 8f plusOrMinus Pixel)
            nothingIsCut()
        }
    }

    @Test
    fun `in larger text the share keeps 8 dp from the amount, beside the name and under it`() {
        listOf("Gas", "Entertainment").forEach { name ->
            // when
            draw(textSize = 1.5f) { Category(name, "30.30 EUR") }

            // then
            text("25.4%").left - text("30.30 EUR").right shouldBe (8f plusOrMinus Pixel)
            text("25.4%").top shouldBe (text("30.30 EUR").top plusOrMinus Pixel)
            nothingIsCut()
        }
    }

    @Test
    fun `in the largest text the share goes under the amount`() {
        // when
        draw(textSize = 2f) { Category("Entertainment", "1,250.00 EUR") }

        // then
        text("25.4%").top shouldBe (text("1,250.00 EUR").bottom plusOrMinus Pixel)
        text("25.4%").right shouldBe (row().width - 8f plusOrMinus Pixel)
        nothingIsCut()
    }

    @Test
    fun `a note is on two lines at most, but one that's to be whole takes as many as it needs`() {
        val note = "Shopping a month at 200.00 EUR, Groceries a month at 150.00 EUR and Eating out at 80.00 EUR"
        listOf(false to 2, true to 4).forEach { (whole, lines) ->
            // when
            draw(textSize = 1f) { InfoRow(title = "Asked", value = "550.00 EUR", note = note, wholeNote = whole) }

            // then: a note on several lines has the row line up at its top
            lines(note) shouldBe lines
            text("550.00 EUR").top shouldBe (text("Asked").top plusOrMinus Pixel)
        }
        nothingIsCut()
    }

    @Test
    fun `a note of one line leaves the row's amount in the middle, also when it's to be whole`() {
        listOf(false, true).forEach { whole ->
            // when
            draw(textSize = 1f) {
                InfoRow(
                    title = "Asked",
                    value = "550.00 EUR",
                    note = "Last year",
                    wholeNote = whole,
                    wrapsTitle = whole,
                )
            }

            // then
            text("550.00 EUR").center.y shouldBe (row().center.y plusOrMinus Pixel)
        }
    }

    @Test
    fun `a value with no room on a line goes on onto more under a name that wraps, at the row's end`() {
        val days = "Nov 25, 2025 - Dec 24, 2025"
        listOf(1f to 1, 2f to 2).forEach { (textSize, lines) ->
            val (alone, inBlock) = listOf(Modifier, Modifier.height(IntrinsicSize.Min)).map { height ->
                // when
                draw(textSize) { Column(height) { InfoRow(title = "Overview", value = days, wrapsTitle = true) } }

                // then
                lines(days) shouldBe lines
                text(days).top shouldBe (text("Overview").bottom + 4f plusOrMinus Pixel)
                text(days).right shouldBe (row().width - 8f plusOrMinus Pixel)
                endsOfLines(days).forEach { it shouldBe (endsOfLines(days).first() plusOrMinus Pixel) }
                nothingIsCut()
                row().height
            }
            inBlock shouldBe (alone plusOrMinus Pixel)
        }
    }

    @Test
    fun `a date before the name is whole, in larger text and with its year`() {
        listOf(1f to "Jan 5, 2027", 1.3f to "Nov 14").forEach { (textSize, date) ->
            // when
            draw(textSize) { InfoRow(title = "Rent", value = "550.00 EUR", lead = date, wrapsTitle = true) }

            // then
            text("Rent").left shouldBeGreaterThanOrEqual text(date).right + 8f - Pixel
            nothingIsCut()
        }
    }

    @Test
    fun `short dates line the names up`() {
        val left = listOf("Nov 5", "Nov 14").map { date ->
            draw(textSize = 1f) { InfoRow(title = "Rent", value = "550.00 EUR", lead = date) }
            text("Rent").left
        }
        left.distinct() shouldBe listOf(64f)
    }

    @Test
    fun `a date stands by the first line of a name on two as it does by a name on one`() {
        listOf(1f, 1.3f).forEach { textSize ->
            // when
            val (one, two) = listOf("Rent" to 1, "Home and car insurance" to 2).map { (name, on) ->
                draw(textSize) { InfoRow(title = name, value = "5 EUR", lead = "Nov 14", wrapsTitle = true) }
                lines(name) shouldBe on
                baseline(name) - baseline("Nov 14")
            }

            // then
            two shouldBe (one plusOrMinus Pixel)
        }
    }

    @Test
    fun `among rows that open, one with nothing to open is as tall, its text in the same place`() {
        val (opens, still) = listOf<(() -> Unit)?>({}, null).map { onOpen ->
            draw(textSize = 1f) { Category("Subscriptions and memberships", "0.00 EUR", onOpen) }
            row().height to text("Subscriptions and memberships").top
        }
        still shouldBe opens
        opens.first shouldBeGreaterThan 48f
    }

    @Test
    fun `rows that open keep the room any row has over the first text and under the last`() {
        val rows = listOf("Gas" to null, "Rent" to "Last year")
        listOf(1f, 1.5f).forEach { textSize ->
            listOf(rows, rows.reversed()).forEach { shown ->
                // when
                draw(textSize) {
                    TallRows {
                        shown.forEach { (name, note) ->
                            InfoRow(title = name, value = "30.30 EUR", note = note, wrapsTitle = true, onOpen = {})
                        }
                    }
                }

                // then
                val (first, last) = shown.map { (name, note) -> name to (note ?: name) }
                text(first.first).top shouldBe (row().top plusOrMinus Pixel)
                text(last.second).bottom shouldBe (row().bottom plusOrMinus Pixel)
            }
        }
    }

    @Test
    fun `a block as tall as its rows leaves no room under them`() {
        listOf("Gas" to 1f, "Eating out with friends" to 1f, "Entertainment" to 1.5f, "Entertainment" to 2f)
            .forEach { (name, textSize) ->
                val (alone, inBlock) = listOf(Modifier, Modifier.height(IntrinsicSize.Min)).map { height ->
                    // when
                    draw(textSize) { Column(height) { Category(name, "1,250.00 EUR") } }
                    row().height
                }

                // then
                inBlock shouldBe (alone plusOrMinus Pixel)
            }
    }

    @Composable
    private fun Category(name: String, amount: String, onOpen: (() -> Unit)? = {}) {
        InfoRow(
            title = name,
            value = amount,
            dot = Color.Red,
            trailing = "25.4%",
            wrapsTitle = true,
            onOpen = onOpen,
            tall = true,
        )
    }

    // The [row] as in a panel of a phone 360 dp wide: 280 dp for its text.
    private fun draw(textSize: Float, row: @Composable () -> Unit) {
        paparazzi.unsafeUpdateConfig(
            deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260, fontScale = textSize),
        )
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                ChartPanel(title = "Where it goes", legend = {}) {
                    Column(Modifier.fillMaxWidth().testTag("row")) { row() }
                }
            }
        }
    }

    // Each text ends with its last word, inside its own width: a line cut short ends before, or runs out.
    private fun nothingIsCut() = texts.values.forEach { laid ->
        val words = laid.layoutInput.text.text
        words.take(laid.getLineEnd(laid.lineCount - 1)) shouldBe words
        repeat(laid.lineCount) { line ->
            laid.getLineRight(line) - laid.getLineLeft(line) shouldBeLessThan laid.size.width + 1f
        }
    }

    private fun row() = places.getValue(
        nodes.single { it.config.getOrNull(SemanticsProperties.TestTag) == "row" }.id,
    )

    private fun text(words: String) = places.getValue(node(words).id).let { place ->
        // From the row's own left edge.
        place.translate(-row().left, 0f)
    }

    private fun lines(words: String) = texts.getValue(node(words).id).lineCount

    private fun baseline(words: String) =
        text(words).top + texts.getValue(node(words).id).firstBaseline / PxPerDp.toFloat()

    // Where the last letter of each line of a text ends.
    private fun endsOfLines(words: String): List<Float> = texts.getValue(node(words).id).let { laid ->
        List(laid.lineCount) { line ->
            laid.getBoundingBox(laid.getLineEnd(line, visibleEnd = true) - 1).right / PxPerDp.toFloat()
        }
    }

    private fun node(words: String) = nodes.single { node ->
        node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == words }
    }

    private fun SemanticsNode.place() = Rect(positionInRoot / PxPerDp.toFloat(), size.toSize() / PxPerDp.toFloat())

    private fun SemanticsNode.laidOut(): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()
    }

    private companion object {
        // Rounded to a whole pixel here and there.
        const val Pixel = 0.6f
    }
}
