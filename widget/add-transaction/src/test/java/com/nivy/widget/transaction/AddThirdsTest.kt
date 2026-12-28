package com.nivy.widget.transaction

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.nivy.widget.look.AddForm
import com.nivy.widget.look.WidgetAdd
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetRuler
import com.nivy.widget.look.WidgetTextSize
import com.nivy.widget.look.WidgetTextSize.Sp12
import com.nivy.widget.look.WidgetTextSize.Sp14
import com.nivy.widget.look.WidgetWeight
import com.nivy.widget.look.sizeOf
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThanOrEqual
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.math.hypot

class AddThirdsTest {
    @Test
    fun `they add an expense, an income and a transfer, in the order of every widget`() {
        thirds(DpSize(360.dp, 102.dp)).map { it.add } shouldContainExactly WidgetAdd.entries
    }

    @Test
    fun `the blocks show the first form that fits, from its size on`() {
        val over14 = listOf(AddForm.Over("Expense", Sp14), AddForm.Over("Income", Sp14), AddForm.Over("Transfer", Sp14))
        val over12 = listOf(AddForm.Over("Expense", Sp12), AddForm.Over("Income", Sp12), AddForm.Over("Transfer", Sp12))
        val beside14 = over14.map { AddForm.Beside(it.word, Sp14) }
        val beside12 = over12.map { AddForm.Beside(it.word, Sp12) }
        val glyphs = List(3) { AddForm.Glyph }
        listOf(
            // Wide enough for the longest word, with 8 dp of the block on each side of it.
            DpSize(282.dp, 84.dp) to over14,
            DpSize(281.dp, 84.dp) to over12,
            DpSize(253.dp, 84.dp) to over12,
            DpSize(252.dp, 84.dp) to glyphs,
            // Tall enough for the glyph over it, then only for the one beside it.
            DpSize(400.dp, 83.dp) to over12,
            DpSize(400.dp, 76.dp) to over12,
            DpSize(400.dp, 75.dp) to beside14,
            DpSize(366.dp, 75.dp) to beside14,
            DpSize(365.dp, 75.dp) to beside12,
            DpSize(337.dp, 52.dp) to beside12,
            DpSize(336.dp, 52.dp) to glyphs,
            DpSize(400.dp, 51.dp) to glyphs,
        ).forEach { (size, forms) ->
            withClue(size) { thirds(size).map { it.form } shouldBe forms }
        }
    }

    @Test
    fun `two cells wide it shows glyphs, and four cells wide words, on the grids of most phones`() {
        listOf(130, 145, 172, 203).forEach { width ->
            withClue("$width dp") { thirds(DpSize(width.dp, 102.dp)).first().form shouldBe AddForm.Glyph }
        }
        listOf(276, 312, 360, 411).forEach { width ->
            withClue("$width dp") {
                thirds(DpSize(width.dp, 102.dp)).first().form::class shouldBe AddForm.Over::class
            }
        }
    }

    @Test
    fun `where a block is smaller than a glyph is, the glyph is smaller too, not cut`() {
        // one cell wide, and in cells as low as they get
        thirds(DpSize(60.dp, 102.dp)).map { it.form } shouldBe List(3) { AddForm.SmallGlyph(12.dp) }
        thirds(DpSize(110.dp, 40.dp)).map { it.form } shouldBe List(3) { AddForm.SmallGlyph(16.dp) }
        thirds(DpSize(110.dp, 102.dp)).map { it.form } shouldBe List(3) { AddForm.Glyph }
    }

    @Test
    fun `all three show the same, even where only one has a word too long`() {
        // when
        val thirds = thirds(DpSize(360.dp, 102.dp)) { if (it == WidgetAdd.INCOME) "Einnahmen, einmalig" else "Neu" }

        // then
        thirds.map { it.form } shouldBe List(3) { AddForm.Glyph }
    }

    @Test
    fun `at a larger font size the words give way once they no longer fit`() {
        thirds(DpSize(360.dp, 102.dp), fontScale = 1.3f).first().form shouldBe AddForm.Over("Expense", Sp14)
        thirds(DpSize(360.dp, 102.dp), fontScale = 1.5f).first().form shouldBe AddForm.Over("Expense", Sp12)
        thirds(DpSize(360.dp, 102.dp), fontScale = 2f).first().form shouldBe AddForm.Glyph
    }

    @Test
    fun `the blocks are 8 dp apart with words and 4 without, and as far in as the widget's corners have them`() {
        thirds(DpSize(360.dp, 102.dp)).run {
            gaps(density = 3f).forEach { it shouldBeInRange 23..25 }
            first().start.pixels(3f) shouldBe 24
            last().end.pixels(3f) shouldBe 24
            first().inset.pixels(3f) shouldBe 24
        }
        thirds(DpSize(172.dp, 102.dp)).run {
            gaps(density = 3f) shouldBe listOf(12, 12)
            first().start.pixels(3f) shouldBe 24
            last().end.pixels(3f) shouldBe 24
        }
    }

    @Test
    fun `the thirds are equal, and so are their blocks, at any size, in any corners, on any screen`() = everywhere {
        // when: the widget's pixels shared out as the launcher does, a rest of one or two to the last thirds
        val width = corners.size.width.pixels(density)
        val columns = listOf(width / 3, (width - width / 3) / 2, width - width / 3 - (width - width / 3) / 2)
        val blocks = thirds.zip(columns) { third, column ->
            column - third.start.pixels(density) - third.end.pixels(density)
        }

        // then
        thirds shouldHaveSize 3
        columns.max() - columns.min() shouldBeLessThanOrEqual 1
        blocks.max() - blocks.min() shouldBeLessThanOrEqual 1
        thirds.gaps(density).let { (before, after) -> before shouldBe after }
        thirds.forEach { third ->
            third.start.pixels(density) shouldBeGreaterThanOrEqual 0
            third.end.pixels(density) shouldBeGreaterThanOrEqual 0
        }
    }

    @Test
    fun `what a block shows is whole and inside its round corners, a word with 8 dp of it on each side`() = everywhere {
        thirds.forEach { third ->
            // given: the block, and in its middle what it shows
            val block = DpSize(corners.size.width / 3 - third.start - third.end, corners.size.height - third.inset * 2)
            val shown = ruler.sizeOf(third.form)
            val beside = ((block.width - shown.width) / 2).value
            val above = ((block.height - shown.height) / 2).value

            // then: to the pixel
            val pixel = 1 / density
            val around = if (third.form is AddForm.Over || third.form is AddForm.Beside) 8f else 0f
            beside shouldBeGreaterThanOrEqual around - pixel
            above shouldBeGreaterThanOrEqual around - pixel
            val radius = minOf(corners.block, block.width / 2, block.height / 2).value
            if (beside < radius && above < radius) {
                hypot(radius - beside, radius - above) shouldBeLessThanOrEqual radius + pixel
            }
        }
    }

    /** The thirds of a widget with [corners], measured by [ruler], on a screen of [density] pixels a dp. */
    private data class Case(val corners: WidgetCorners, val density: Float, val ruler: WidgetRuler) {
        val thirds = addThirds(corners, ruler, density, ::english)
    }

    private fun everywhere(check: Case.() -> Unit) {
        for (size in Sizes) {
            for (radius in listOf(0, 16, 28, 33, 40, 48, 200)) {
                val corners = WidgetCorners(radius.dp, size)
                val cases = Densities.flatMap { density ->
                    listOf(1f, 1.3f, 2f).map { fontScale -> Case(corners, density, FakeRuler(fontScale)) }
                }
                cases.forEach { withClue(it) { it.check() } }
            }
        }
    }

    private fun thirds(
        size: DpSize,
        fontScale: Float = 1f,
        word: (WidgetAdd) -> String = ::english,
    ): List<AddThird> = addThirds(WidgetCorners(28.dp, size), FakeRuler(fontScale), pixelsPerDp = 3f, word)

    // What's between the first two blocks, and between the last two.
    private fun List<AddThird>.gaps(density: Float): List<Int> =
        zipWithNext { third, next -> third.end.pixels(density) + next.start.pixels(density) }

    // As Glance turns dp into pixels.
    private fun Dp.pixels(density: Float): Int = (value * density).toInt()

    /** The app's font: each character is 0.6 of its size wide. */
    private data class FakeRuler(private val fontScale: Float) : WidgetRuler {
        override fun width(text: String, size: WidgetTextSize, weight: WidgetWeight): Dp =
            (text.length * 0.6f * size.size * fontScale).dp

        override fun lineHeight(size: WidgetTextSize): Dp = (size.line * fontScale).dp

        override fun at(scale: Float): WidgetRuler = FakeRuler(fontScale * scale)
    }

    private companion object {
        // From one cell wide to a tablet's row, and from the lowest cells to two of a phone's.
        val Sizes = (71..610 step 7).flatMap { width ->
            listOf(40, 52, 60, 76, 84, 102, 220).map { height -> DpSize(width.dp, height.dp) }
        }
        val Densities = listOf(1.5f, 2.625f, 2.8125f, 3f, 3.5f)

        fun english(add: WidgetAdd): String = when (add) {
            WidgetAdd.EXPENSE -> "Expense"
            WidgetAdd.INCOME -> "Income"
            WidgetAdd.TRANSFER -> "Transfer"
        }
    }
}
