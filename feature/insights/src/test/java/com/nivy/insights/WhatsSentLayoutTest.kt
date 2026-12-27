package com.nivy.insights

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.insights.SavedSet
import com.nivy.data.insights.SavedTurn
import com.nivy.insights.scene.sampleChat
import com.nivy.insights.scene.totalsId
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeGreaterThanOrEqual
import io.kotest.matchers.floats.shouldBeLessThan
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test

/** What What's sent lists, on narrow phones and in large text: all of it can be read, as all of it is sent. */
class WhatsSentLayoutTest {
    private lateinit var root: RootForTest
    private var texts = emptyList<Laid>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        texts = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).mapNotNull { node ->
            val laid = mutableListOf<TextLayoutResult>()
                .also { node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }
            laid.firstOrNull()?.let { Laid(it, node.boundsInRoot) }
        }
    }

    @Test
    fun `no name, amount or note is cut, on a narrow phone or in large text, however many sliders went along`() {
        listOf(720 to 1f, 720 to 2f, 640 to 1f, 640 to 2f).forEach { (width, textSize) ->
            // when
            draw(width, textSize)

            // then
            withClue("$width pixels wide, text $textSize times as large") {
                texts.filter { it.isCut }.map { it.words }.shouldBeEmpty()
                texts.map { it.words } shouldContainAll listOf(
                    ThreeSliders,
                    "Last month by the same day",
                    "Of 1,577.42\u00A0EUR, over in 3 of 4 finished months",
                    InNumbers,
                    InPastYears,
                )
            }
        }
    }

    @Test
    fun `an amount is beside its name, or under it where one of its words has no room there`() {
        // when
        draw(width = 720, textSize = 1f)

        // then
        text("Purchases by choice").run { text("62").place.top shouldBeLessThan place.bottom }

        // when
        draw(width = 640, textSize = 2f)

        // then
        val name = text("Investments").place
        val amount = texts[texts.indexOf(text("Investments")) + 1].place
        amount.top shouldBeGreaterThanOrEqual name.bottom
        amount.right shouldBeGreaterThan name.right
    }

    private fun text(words: String): Laid = texts.first { it.words == words }

    // The sheet's list over the sample's totals, on a phone so [wide][width], in pixels, and as tall as it needs.
    private fun draw(width: Int, textSize: Float) {
        paparazzi.unsafeUpdateConfig(phoneAt2x(width = width, height = AllOfIt).copy(fontScale = textSize))
        val payload = InsightsSample.Payload
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview(timeProvider = FixedTimeProvider(InsightsSample.Now)) {
                Column {
                    WhatsSent(payload, "Last 12 months", GoesAlong(chat, payload.totalsId()))
                }
            }
        }
    }

    // A text as it's laid out, and where.
    private class Laid(laid: TextLayoutResult, val place: Rect) {
        val words = laid.layoutInput.text.text

        // Its last line ends before its last word, or a line is wider than what it's in.
        val isCut = laid.didOverflowHeight || laid.getLineEnd(laid.lineCount - 1) < words.length ||
            (0 until laid.lineCount).any { laid.getLineRight(it) - laid.getLineLeft(it) > laid.size.width + 1f }
    }

    private companion object {
        // 10,000 dp, at 2 pixels a dp.
        const val AllOfIt = 20_000
        const val ThreeSliders =
            "Shopping a month at 200.00\u00A0EUR, Groceries a month at 150.00\u00A0EUR, Eating out at 80.00\u00A0EUR"

        // The longest periods a question is asked over: days with their year, in two of the date formats.
        const val InNumbers = "25/11/2026 - 24/12/2026"
        const val InPastYears = "Nov 25, 2025 - Dec 24, 2025"

        // The last question went with three sliders of the answer before.
        val chat: List<SavedTurn> = runBlocking { sampleChat(3) }.let { (first, second, last) ->
            listOf(first.copy(period = InNumbers), second.copy(period = InPastYears)) + last.copy(
                set = listOf(
                    SavedSet("shopping", "Shopping a month", 200.0),
                    SavedSet("groceries", "Groceries a month", 150.0),
                    SavedSet("eating", "Eating out", 80.0),
                ),
            )
        }
    }
}
