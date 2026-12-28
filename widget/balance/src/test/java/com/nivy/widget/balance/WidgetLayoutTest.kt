package com.nivy.widget.balance

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import com.nivy.widget.look.AddForm
import com.nivy.widget.look.WidgetAdd
import com.nivy.widget.look.WidgetCorners
import com.nivy.widget.look.WidgetTextSize
import com.nivy.widget.look.WidgetTextSize.Sp12
import com.nivy.widget.look.WidgetTextSize.Sp14
import com.nivy.widget.look.WidgetTextSize.Sp16
import com.nivy.widget.look.WidgetTextSize.Sp20
import com.nivy.widget.look.WidgetTextSize.Sp24
import com.nivy.widget.look.WidgetTextSize.Sp32
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.Test

class WidgetLayoutTest {
    @Test
    fun `how much shows goes by the room there is, whatever cells it's in`() {
        val looks = mapOf(
            // Under 240 dp wide: the balance alone, then with the month and a button once there's room for them.
            (110 to 40) to WidgetLayout.Small::class,
            (239 to 139) to WidgetLayout.Small::class,
            (239 to 140) to WidgetLayout.Column::class,
            (130 to 140) to WidgetLayout.Column::class,
            (239 to 420) to WidgetLayout.Column::class,
            // Wider, the same as a line and as a page.
            (240 to 40) to WidgetLayout.Short::class,
            (600 to 185) to WidgetLayout.Short::class,
            (240 to 186) to WidgetLayout.Page::class,
            (600 to 420) to WidgetLayout.Page::class,
        )
        for ((size, look) in looks) {
            withClue(size) { layOut(size.first, size.second)::class shouldBe look }
        }
    }

    @Test
    fun `under 198 dp tall a page has its buttons at the foot only where the month's tiles have room over them`() {
        // As at the usual height of two cells, but for the size of what's in the tiles.
        page(360, 190).balance shouldBeDrawn (Sp32 to 1)
        page(360, 190).tiles.shouldNotBeNull()

        // In larger text they have none.
        layOut(360, 197, fontScale = 1.5f).shouldBeInstanceOf<WidgetLayout.Short>()
        page(360, 198, fontScale = 1.5f).tiles shouldBe null
    }

    @Test
    fun `a narrow widget from 140 dp tall has a button, and what was spent before the month's tile has room`() {
        // On one line where it's wide enough, on two where it's tall enough.
        val spentAt = mapOf((239 to 140) to 1, (203 to 140) to null, (203 to 160) to 2, (172 to 185) to 2)
        for ((size, lines) in spentAt) {
            withClue(size) {
                val low = column(size.first, size.second)
                low.balance shouldBeDrawn (Sp20 to 1)
                low.tile shouldBe null
                low.spent?.lines?.size shouldBe lines
                low.button shouldBe AddForm.Beside("Add expense", Sp14)
            }
        }
        column(203, 190).balance shouldBeDrawn (Sp20 to 1)
        column(203, 190).tile.shouldBeInstanceOf<WidgetLayout.MonthTile.Figures>()

        // Where no button has room at the foot, the balance is alone.
        layOut(130, 140, fontScale = 2f).shouldBeInstanceOf<WidgetLayout.Small>()
    }

    @Test
    fun `what was spent is its label over the amount where a sentence with both is too wide`() {
        // On either side of the width from which there are no tiles in large text.
        for (width in listOf(240, 276)) {
            withClue(width) {
                val page = page(width, 338, fontScale = 2f)
                page.tiles shouldBe null
                page.spent?.lines?.map { line -> line.joinToString("") { it.text } } shouldBe
                    listOf("Spent in Dec", "1,187.65 EUR")
            }
        }
    }

    @Test
    fun `whatever the room, the balance is there whole with its label, and nothing is cut or over its edges`() {
        val wrong = mutableListOf<String>()
        everyWidget { size, corners, words, fontScale ->
            // when
            val ruler = FakeRuler(fontScale)
            val layout = layOut(size, corners, words, ruler)

            // then
            val drawn = DrawnLayout(layout, size, corners, ruler)
            val saysIt = drawn.label.whole == "Active balance" &&
                drawn.balance.whole == words.balance.whole &&
                drawn.balance.lines.first().first().text == words.balance.number
            if (!saysIt || !drawn.fits || drawn.cutByATile.isNotEmpty()) {
                wrong += "$size, corners ${corners.radius}, font size $fontScale, ${words.balance.whole}: $layout"
            }
        }
        wrong.take(3).shouldBeEmpty()
    }

    @Test
    fun `whatever the room, a locked widget says so, whole`() {
        val wrong = mutableListOf<String>()
        everyRoom { size, corners, fontScale ->
            // when
            val ruler = FakeRuler(fontScale)
            val layout = layOut(size, corners, WidgetWords.Locked("App locked"), ruler) as WidgetLayout.Locked

            // then: in the middle, clear of the corners' curve at its first line and its last
            val text = ruler.at(layout.textScale).let { DpSize(it.width(layout.text), it.height(layout.text)) }
            val beside = (size.width - text.width) / 2
            val over = (size.height - text.height) / 2
            val fits = over >= 0.dp - Rounding && beside >= max(12.dp, corners.curveAt(over)) - Rounding
            if (layout.text.whole != "App locked" || !fits) {
                wrong += "$size, corners ${corners.radius}, font size $fontScale: $layout"
            }
        }
        wrong.take(3).shouldBeEmpty()
    }

    @Test
    fun `whatever the room, a button is as large as a finger, holds its words and says no more than fits`() {
        val wrong = mutableListOf<String>()
        everyWidget { size, corners, words, fontScale ->
            // when
            val ruler = FakeRuler(fontScale)
            val layout = layOut(size, corners, words, ruler)

            // then
            val buttons = DrawnLayout(layout, size, corners, ruler).buttons
            if (buttons.any { !it.isFingerSized || !it.holdsItsWords(ruler) }) {
                wrong += "$size, corners ${corners.radius}, font size $fontScale: $layout"
            }
        }
        wrong.take(3).shouldBeEmpty()
    }

    @Test
    fun `an amount that doesn't fit has its code on the next line before it's any smaller`() {
        // when
        val ways = WidgetMoney("4,812.35", "EUR").ways(listOf(Sp20, Sp16))

        // then
        ways.map { it.size to it.lines.map { line -> line.joinToString("") { piece -> piece.text } } } shouldBe listOf(
            Sp20 to listOf("4,812.35 EUR"),
            Sp20 to listOf("4,812.35", "EUR"),
            Sp16 to listOf("4,812.35 EUR"),
            Sp16 to listOf("4,812.35", "EUR"),
        )
        // To TalkBack it's one amount on either.
        ways.map { it.whole }.distinct() shouldBe listOf("4,812.35 EUR")
    }

    @Test
    fun `words break once, at the space that leaves the shortest lines, never in a date`() {
        fun linesOf(words: String) = words.ways(listOf(Sp12)).map { way -> way.lines.map { it.single().text } }

        linesOf("Active balance") shouldBe listOf(listOf("Active balance"), listOf("Active", "balance"))
        linesOf("December") shouldBe listOf(listOf("December"))
        linesOf("Nov${NoBreakSpace}25$NoBreakSpace- Dec${NoBreakSpace}24") shouldBe
            listOf(listOf("Nov 25 - Dec 24"), listOf("Nov 25 -", "Dec 24"))
        linesOf("Left a day: 34.72${NoBreakSpace}EUR") shouldBe
            listOf(listOf("Left a day: 34.72 EUR"), listOf("Left a day:", "34.72 EUR"))
    }

    @Test
    fun `alone, the balance is as large as it fits, first with its code under it`() {
        small(172, 102).balance shouldBeDrawn (Sp20 to 1)
        small(130, 102).balance shouldBeDrawn (Sp20 to 2)
        // Too low for two lines.
        small(130, 56).balance shouldBeDrawn (Sp14 to 1)
        small(172, 102, amounts = SampleAmounts.Crypto).balance shouldBeDrawn (Sp20 to 2)
        small(130, 102, amounts = SampleAmounts.Crypto).balance shouldBeDrawn (Sp14 to 2)
    }

    @Test
    fun `at the largest font size, a widget too small for its smallest text draws it smaller, and only then`() {
        small(172, 102).textScale shouldBe 1f
        small(210, 102, fontScale = 2f).textScale shouldBe 1f
        val tiny = small(130, 102, fontScale = 2f)
        tiny.balance shouldBeDrawn (Sp12 to 2)
        // As large as fits, and never smaller than at the usual font size.
        (tiny.textScale < 1f && tiny.textScale * 2 > 1f) shouldBe true
    }

    @Test
    fun `text on a widget with round corners starts where they've ended, and never nearer than on a square one`() {
        small(172, 102, cornerRadius = 0).start shouldBe 12.dp
        small(172, 102, cornerRadius = 28).start shouldBe 12.dp
        // Low, its text is beside its ends' curve.
        val low = small(172, 48, cornerRadius = 48)
        (low.start > 12.dp) shouldBe true
        // Over tiles, it's in line with what they say.
        page(360, 220, cornerRadius = 28).start shouldBe 20.dp
        page(360, 220, cornerRadius = 0).start shouldBe 20.dp
        column(172, 220).start shouldBe 16.dp
    }

    @Test
    fun `beside the balance there are two buttons, then one, then none, as it needs the room`() {
        val both = listOf(WidgetAdd.EXPENSE, WidgetAdd.INCOME)
        val buttonsAt = mapOf(360 to both, 345 to both, 344 to both.take(1), 276 to both.take(1), 244 to both.take(1))
        for ((width, buttons) in buttonsAt) {
            withClue(width) { short(width, 102).buttons.map { it.add } shouldBe buttons }
        }
        short(243, 102).buttons.shouldBeEmpty()
        short(260, 102, amounts = SampleAmounts.BelowZero).buttons.shouldBeEmpty()
        // Nor where they'd be too low for a finger.
        short(360, 63).buttons.shouldBeEmpty()
        short(360, 64).buttonHeight shouldBe 48.dp
        short(360, 102).buttonHeight shouldBe 64.dp
    }

    @Test
    fun `two buttons don't make the balance smaller, and one hardly does`() {
        short(360, 102).balance shouldBeDrawn (Sp24 to 1)
        short(345, 102).balance shouldBeDrawn (Sp24 to 1)
        short(276, 102).balance shouldBeDrawn (Sp24 to 1)
        short(260, 72).balance shouldBeDrawn (Sp20 to 1)
    }

    @Test
    fun `beside a button the balance stays on one line, so that what was spent has room under it`() {
        for ((width, amounts) in listOf(260 to SampleAmounts.Usual, 276 to SampleAmounts.Large)) {
            withClue(width) {
                val layout = short(width, 102, amounts = amounts)
                layout.buttons.size shouldBe 1
                layout.balance shouldBeDrawn (Sp20 to 1)
                layout.spent shouldBeDrawn (Sp12 to 2)
            }
        }
        // With none it's as large as fits, its code on the next line if need be.
        short(240, 102, amounts = SampleAmounts.Crypto).balance shouldBeDrawn (Sp24 to 2)
    }

    @Test
    fun `under the balance is what was spent, on a line or two, or not at all, before a button goes`() {
        short(360, 102).spent?.whole shouldBe "Spent 1,187.65 EUR in Dec"
        short(276, 102).spent shouldBeDrawn (Sp12 to 2)
        short(276, 102).spent?.whole shouldBe "Spent 1,187.65 EUR in December"
        short(360, 102, month = SampleMonth.From25th).spent?.lines?.size shouldBe 2
        val low = short(360, 72)
        low.spent shouldBe null
        low.buttons.size shouldBe 2
    }

    @Test
    fun `in a larger font the buttons beside the balance keep their glyphs, both without their words`() {
        fun formsAt(fontScale: Float) = short(420, 102, fontScale = fontScale).buttons.map { it.form }

        formsAt(1f) shouldBe listOf(AddForm.Over("Expense", Sp12), AddForm.Over("Income", Sp12))
        formsAt(1.15f) shouldBe listOf(AddForm.Glyph, AddForm.Glyph)
    }

    @Test
    fun `in a column the month's tile says both totals, then what was spent, as the room gets less`() {
        fun figures(width: Int, amounts: SampleAmounts = SampleAmounts.Usual) =
            column(width, 220, amounts = amounts).tile.shouldBeInstanceOf<WidgetLayout.MonthTile.Figures>()

        fun spent(width: Int, height: Int = 220, amounts: SampleAmounts = SampleAmounts.Usual) =
            column(width, height, amounts = amounts).tile.shouldBeInstanceOf<WidgetLayout.MonthTile.Spent>()

        figures(172).income shouldBeDrawn (Sp14 to 1)
        figures(172).glyph shouldBe 20.dp
        figures(150).income shouldBeDrawn (Sp12 to 1)
        figures(150).glyph shouldBe 16.dp
        // The balance's second line leaves the tile less.
        figures(172, SampleAmounts.Large).income shouldBeDrawn (Sp12 to 1)
        spent(172, height = 204, amounts = SampleAmounts.Large).label.whole shouldBe "Spent in December"
        spent(130).label.whole shouldBe "Spent in Dec"
        spent(130).amount shouldBeDrawn (Sp14 to 1)
        spent(120).amount shouldBeDrawn (Sp12 to 1)
        spent(130, amounts = SampleAmounts.Crypto).amount shouldBeDrawn (Sp14 to 2)
    }

    @Test
    fun `a column's tile goes before the balance is any smaller than 16 sp`() {
        // The tile would have room under a balance no larger than its label.
        val large = column(172, 220, fontScale = 1.5f)
        large.tile shouldBe null
        large.balance shouldBeDrawn (Sp20 to 2)
        column(150, 220, fontScale = 1.3f).balance shouldBeDrawn (Sp20 to 2)

        // Down to that, the balance leaves it room.
        val narrow = column(130, 192)
        narrow.tile shouldNotBe null
        narrow.balance shouldBeDrawn (Sp16 to 2)

        // Too narrow for even that, it's as large as fits across.
        val crypto = column(113, 260, amounts = SampleAmounts.Crypto)
        crypto.tile shouldNotBe null
        crypto.balance shouldBeDrawn (Sp12 to 2)
    }

    @Test
    fun `a column's button says what it adds, in fewer words as it gets narrower`() {
        column(172, 220).button shouldBe AddForm.Beside("Add expense", Sp14)
        column(130, 220).button shouldBe AddForm.Beside("Expense", Sp14)
        column(120, 220).button shouldBe AddForm.Glyph
    }

    @Test
    fun `on a page the balance is as large as on Home where it's wide enough`() {
        page(312, 200).balance shouldBeDrawn (Sp32 to 1)
        page(311, 200).balance shouldBeDrawn (Sp24 to 1)
        page(276, 220, amounts = SampleAmounts.Crypto).balance shouldBeDrawn (Sp24 to 1)
        // Its code's next line would leave the tiles no room.
        page(320, 220, amounts = SampleAmounts.Crypto).balance shouldBeDrawn (Sp24 to 1)
        page(320, 270, amounts = SampleAmounts.Crypto).balance shouldBeDrawn (Sp32 to 2)
    }

    @Test
    fun `a page's two totals are alike, the wider one saying how`() {
        for (width in 240..600 step 12) {
            for (height in listOf(198, 220, 260, 320)) {
                withClue("$width by $height") {
                    val tiles = page(width, height, amounts = SampleAmounts.Large).tiles.shouldNotBeNull()
                    tiles.income.size shouldBe tiles.expenses.size
                    tiles.income.lines.size shouldBe tiles.expenses.lines.size
                }
            }
        }
        page(360, 220).tiles?.income shouldBeDrawn (Sp16 to 1)
        page(276, 220).tiles?.income shouldBeDrawn (Sp16 to 2)
        page(276, 200).tiles?.income shouldBeDrawn (Sp14 to 1)
        page(360, 338).tiles?.income shouldBeDrawn (Sp20 to 1)
        page(360, 338, amounts = SampleAmounts.Large).tiles?.income shouldBeDrawn (Sp20 to 2)
    }

    @Test
    fun `the month is at the end of the label's line, or, too long for it, on its own over the tiles`() {
        page(276, 220).monthAtEnd?.whole shouldBe "December"
        page(276, 220, month = SampleMonth.From25th).monthAtEnd?.whole shouldBe "Nov 25 - Dec 24"

        val narrow = page(240, 220, month = SampleMonth.From25th)
        narrow.monthAtEnd shouldBe null
        narrow.monthOverTiles?.whole shouldBe "Nov 25 - Dec 24"
        page(312, 200, month = SampleMonth.FromTheYearBefore).monthOverTiles?.lines?.size shouldBe 1

        // Until the worker has read it, it's not there.
        val unknown = page(360, 220, words = wordsIn().copy(month = "", spent = null))
        listOf(unknown.monthAtEnd, unknown.monthOverTiles) shouldBe listOf(null, null)
        unknown.tiles shouldNotBe null
    }

    @Test
    fun `a page's other buttons get narrower before Add expense loses a word`() {
        page(360, 220).buttons shouldBe WidgetLayout.PageButtons(AddForm.Beside("Add expense", Sp14), others = 64.dp)
        page(276, 220).buttons shouldBe WidgetLayout.PageButtons(AddForm.Beside("Add expense", Sp14), others = 48.dp)
        page(240, 220).buttons shouldBe WidgetLayout.PageButtons(AddForm.Beside("Expense", Sp14), others = 48.dp)
        page(276, 260, fontScale = 2f).buttons.expense shouldBe AddForm.Glyph
    }

    @Test
    fun `a page tall enough has the month's lines under its tiles, and the tiles the room where there's none`() {
        page(360, 297).lines.shouldBeEmpty()
        val tall = page(360, 298)
        tall.lines.map { it.whole } shouldBe listOf("Cashflow: +1,212.35 EUR", "Left a day: 34.72 EUR")
        tall.tiles?.height shouldBe 84.dp

        // As tall as its total's second line makes it.
        page(360, 338, amounts = SampleAmounts.Large).tiles?.height shouldBe 104.dp

        // Its look doesn't change with what there is to say.
        val quiet = page(360, 298, words = wordsIn(lines = emptyList()))
        quiet.tiles?.height shouldBe null
        quiet.tiles?.income shouldBeDrawn (Sp20 to 1)
        page(360, 298, words = wordsIn(lines = wordsIn().monthLines.take(1))).lines.size shouldBe 1
    }

    @Test
    fun `in the largest text the tiles go before the buttons, and the balance keeps its size`() {
        // when
        val page = page(360, 220, fontScale = 2f)
        val column = column(172, 220, fontScale = 2f)

        // then
        page.tiles shouldBe null
        page.balance shouldBeDrawn (Sp20 to 1)
        page.buttons.expense shouldBe AddForm.Beside("Expense", Sp14)
        column.tile shouldBe null
        column.balance shouldBeDrawn (Sp14 to 2)

        // In a little smaller one, what was spent takes their place.
        page(360, 220, fontScale = 1.8f).spent?.whole shouldBe "Spent 1,187.65 EUR in Dec"
    }

    @Test
    fun `without tiles, what there is to say is in the middle of the room over the buttons`() {
        fun inTheMiddle(top: Dp, texts: List<WidgetLines?>, height: Int, fontScale: Float) {
            val said = texts.filterNotNull()
            val lines = said.fold(0.dp) { sum, text -> sum + FakeRuler(fontScale).height(text) }
            val text = lines + 4.dp * (said.size - 2)
            // The buttons are 48 dp tall, 8 dp over the foot.
            val under = (height - 48 - 8).dp - top - text
            withClue(said.map { it.whole }) { under.value shouldBe (top.value plusOrMinus Rounding.value) }
        }

        // The balance alone, or with what was spent, 4 dp under it.
        val alone = page(360, 220, fontScale = 2f)
        listOf(alone.tiles, alone.spent) shouldBe listOf(null, null)
        inTheMiddle(alone.top, listOf(alone.label, alone.balance), 220, 2f)
        val withSpent = page(360, 220, fontScale = 1.8f)
        withSpent.tiles shouldBe null
        withSpent.spent shouldNotBe null
        inTheMiddle(withSpent.top, listOf(withSpent.label, withSpent.balance, withSpent.spent), 220, 1.8f)
        val narrow = column(172, 260, fontScale = 2f)
        listOf(narrow.tile, narrow.spent) shouldBe listOf(null, null)
        inTheMiddle(narrow.top, listOf(narrow.label, narrow.balance), 260, 2f)

        // Never nearer to the top than over tiles.
        column(172, 220, fontScale = 2f).top shouldBe 12.dp
    }

    @Test
    fun `what the month comes to isn't there where it would make the balance smaller`() {
        // Its code on the next line leaves the lines no room.
        val page = page(320, 320, amounts = SampleAmounts.Crypto)
        page.balance shouldBeDrawn (Sp32 to 2)
        page.tiles shouldNotBe null
        page.lines.shouldBeEmpty()
        page(320, 360, amounts = SampleAmounts.Crypto).lines.size shouldBe 2
    }

    @Test
    fun `the button at a column's foot goes before the balance is any smaller than 16 sp`() {
        // With it, the balance would be at 14 sp, though 20 has room across.
        small(230, 203, fontScale = 2f).balance shouldBeDrawn (Sp20 to 2)
        column(230, 205, fontScale = 2f).balance shouldBeDrawn (Sp16 to 2)
    }

    @Test
    fun `while the app is locked it says so, as large as fits, and nothing else`() {
        fun locked(width: Int, height: Int, fontScale: Float = 1f) =
            layOut(width, height, fontScale = fontScale, words = WidgetWords.Locked("App locked"))
                .shouldBeInstanceOf<WidgetLayout.Locked>()

        locked(360, 220).text shouldBeDrawn (Sp20 to 1)
        locked(130, 102).text shouldBeDrawn (Sp20 to 2)
        locked(110, 40).text shouldBeDrawn (Sp14 to 1)
        locked(130, 102, fontScale = 2f).text shouldBeDrawn (Sp14 to 2)

        // Smaller than the font size makes it only where its smallest doesn't fit.
        locked(130, 102, fontScale = 2f).textScale shouldBe 1f
        val tiny = locked(110, 40, fontScale = 2f)
        tiny.text shouldBeDrawn (Sp12 to 2)
        (tiny.textScale < 1f && tiny.textScale * 2 > 1f) shouldBe true
    }

    private infix fun WidgetLines?.shouldBeDrawn(sizeAndLines: Pair<WidgetTextSize, Int>) {
        this?.let { it.size to it.lines.size } shouldBe sizeAndLines
    }

    private fun small(
        width: Int,
        height: Int,
        amounts: SampleAmounts = SampleAmounts.Usual,
        cornerRadius: Int = 28,
        fontScale: Float = 1f,
    ) = layOut(width, height, cornerRadius, fontScale, wordsIn(amounts = amounts))
        .shouldBeInstanceOf<WidgetLayout.Small>()

    private fun short(
        width: Int,
        height: Int,
        amounts: SampleAmounts = SampleAmounts.Usual,
        month: SampleMonth = SampleMonth.December,
        fontScale: Float = 1f,
    ) = layOut(width, height, fontScale = fontScale, words = wordsIn(month, amounts))
        .shouldBeInstanceOf<WidgetLayout.Short>()

    private fun column(
        width: Int,
        height: Int,
        amounts: SampleAmounts = SampleAmounts.Usual,
        fontScale: Float = 1f,
    ) = layOut(width, height, fontScale = fontScale, words = wordsIn(amounts = amounts))
        .shouldBeInstanceOf<WidgetLayout.Column>()

    private fun page(
        width: Int,
        height: Int,
        amounts: SampleAmounts = SampleAmounts.Usual,
        month: SampleMonth = SampleMonth.December,
        cornerRadius: Int = 28,
        fontScale: Float = 1f,
        words: WidgetWords = wordsIn(month, amounts),
    ) = layOut(width, height, cornerRadius, fontScale, words).shouldBeInstanceOf<WidgetLayout.Page>()

    private fun layOut(
        width: Int,
        height: Int,
        cornerRadius: Int = 28,
        fontScale: Float = 1f,
        words: WidgetWords = wordsIn(),
    ): WidgetLayout {
        val size = DpSize(width.dp, height.dp)
        return layOut(size, WidgetCorners(cornerRadius.dp, size), words, FakeRuler(fontScale))
    }

    // Every size a launcher can make it, in steps, with each amount and month, corner radius and font size.
    private fun everyWidget(check: (DpSize, WidgetCorners, WidgetWords.Open, Float) -> Unit) {
        val said = SampleAmounts.entries.map { wordsIn(amounts = it) } +
            SampleMonth.entries.map { wordsIn(month = it) } +
            wordsIn(SampleMonth.FromTheYearBefore, SampleAmounts.Crypto)
        everyRoom { size, corners, fontScale -> said.forEach { check(size, corners, it, fontScale) } }
    }

    private fun everyRoom(check: (DpSize, WidgetCorners, Float) -> Unit) {
        val sizes = (110..600 step 7).flatMap { width -> (40..420 step 9).map { DpSize(width.dp, it.dp) } }
        // The settings' own go up to 48 dp, and a phone's screen can have rounder ones.
        val cornersAndFonts = listOf(0, 16, 28, 48, 60)
            .flatMap { radius -> listOf(1f, 1.3f, 2f).map { radius.dp to it } }
        for (size in sizes) {
            for ((radius, fontScale) in cornersAndFonts) {
                check(size, WidgetCorners(radius, size), fontScale)
            }
        }
    }
}
