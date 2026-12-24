package com.nivy.insights

import androidx.compose.foundation.layout.Column
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedPanel
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.answer.answerWith
import com.nivy.insights.answer.item
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.readPanels
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import kotlinx.serialization.json.JsonObject
import org.junit.After
import org.junit.Test

/** A kept answer's panels, read in one number format and looked at in the other: each value in that one. */
class AnswerPanelsFormatTest : PageTapTest() {
    @After
    fun restoreFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `the split's slider, a share and a count to its tenth go by the format chosen now`() {
        // given: read with a point, and November went over
        val panels = read(
            NumberDisplayFormat.POINT,
            panel("split", rate = 0.4),
            panel(
                "rows",
                title = "Saved",
                finding = "So far",
                items = listOf(
                    item("Of the income", "{savedShare.avg}"),
                    item("Months to go", "{calcCount:5000/saved.avg}"),
                    item("Purchases", "{purchases.2026-11}"),
                ),
            ),
        )

        // when
        show(panels, NumberDisplayFormat.COMMA)

        // then
        words shouldContainAll listOf(
            "2.400,00\u00A0EUR",
            "960,00\u00A0EUR",
            "240,00\u00A0EUR now",
            "486,84\u00A0EUR now\nCounting 100,00\u00A0EUR over in\u00A0Nov",
            "25,8%",
            "7,9",
            "62",
        )
        words.filter(WithPoint::containsMatchIn).shouldBeEmpty()
    }

    @Test
    fun `a panel of any kind the model fills has one format throughout`() {
        // given: the samples' panels, one of every kind, and bars of figures, without the model's words,
        // which stay as they were written
        val figures = panel(
            "bars",
            title = "Saved",
            finding = "So far",
            items = listOf(item("October", "{savedShare.2026-10}"), item("November", "{savedShare.2026-11}")),
        )
        fun readIn(format: NumberDisplayFormat) = read(format, figures) +
            listOf(InsightsSample.Answer, InsightsSample.SpendingAnswer, InsightsSample.MonthsAnswer)
                .flatMap { it.panels }
                .map { it.withoutWords() }

        listOf(
            Triple(NumberDisplayFormat.POINT, NumberDisplayFormat.COMMA, WithPoint),
            Triple(NumberDisplayFormat.COMMA, NumberDisplayFormat.POINT, WithComma),
        ).forEach { (before, now, writtenBefore) ->
            // when
            show(readIn(before), now)

            // then
            withClue("read in $before, shown in $now") { words.filter(writtenBefore::containsMatchIn).shouldBeEmpty() }
        }
    }

    // The panels a model writes, [json], as an answer read in [format] keeps them.
    private fun read(format: NumberDisplayFormat, vararg json: JsonObject): List<SavedPanel> {
        AppNumberFormat.chosen = format
        val payload = InsightsSample.Payload.copy(split = InsightsSample.SplitAfterOver)
        return readPanels(answerWith(*json), payload, "Can I set aside 40% and save 5000 EUR?", ModelsKinds)
    }

    private fun SavedPanel.withoutWords() =
        copy(title = "", finding = "", notes = emptyList(), items = items.map { it.copy(label = "", note = "") })

    // Draws the [panels] one under the other, whole, in [format].
    private fun show(panels: List<SavedPanel>, format: NumberDisplayFormat) {
        AppNumberFormat.chosen = format
        tapThrough(phone = phoneAt2x(height = AllPanels)) {
            NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                Column { AnswerPanels(panels, InsightsSample.Payload.currency, lentBy()) }
            }
        }
    }

    private companion object {
        // 4,000 dp, at 2 pixels a dp.
        const val AllPanels = 8_000

        // A number with one or two decimals after a point, or thousands set apart by a comma; and the other
        // way round.
        val WithPoint = Regex("""\d\.\d{1,2}(?!\d)|\d,\d{3}(?!\d)""")
        val WithComma = Regex("""\d,\d{1,2}(?!\d)|\d\.\d{3}(?!\d)""")
    }
}
