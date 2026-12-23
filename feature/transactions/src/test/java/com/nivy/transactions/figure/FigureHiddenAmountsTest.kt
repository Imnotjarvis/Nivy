package com.nivy.transactions.figure

import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A figure's transactions with the amounts hidden: none can be read in its total, what's under it or a row. */
class FigureHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on a figure's page`() {
        listOf(
            FigureSample.Expenses to FigureSample.ExpensesState,
            FigureSample.Average to FigureSample.AverageState,
            FigureSample.Fixed to FigureSample.FixedState,
        ).forEach { (screen, state) ->
            // when
            val left = amountsLeftOn {
                NivyPreview(timeProvider = FigureSample.November9) { FigureUi(screen = screen, state = state) }
            }

            // then
            left shouldBe emptySet()
            said shouldContain "Hidden"
        }
        // the last, with some still planned
        said shouldContainAll listOf("****\u00A0EUR of it is still planned", "**** EUR")
    }
}
