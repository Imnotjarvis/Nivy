package com.nivy.piechart

import com.nivy.wallet.ui.component.transaction.PanelPiece
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The chart's parts as rows of one panel: a part with nothing in it has no row, wherever it is in the
 * list, and the first and last rows shown take the panel's ends, a row alone both.
 */
class PanelRowsTest {
    @Test
    fun `parts with nothing in them at the start, in the middle and at the end have no row`() {
        // given
        val amounts = listOf(0.0, 120.0, 0.0, 80.0, 40.0, 0.0)

        // when
        val rows = panelRows(amounts)

        // then: the second part starts the panel and the fifth ends it
        rows shouldBe listOf(
            PanelRow(index = 1, piece = PanelPiece(first = true, last = false)),
            PanelRow(index = 3, piece = PanelPiece.Middle),
            PanelRow(index = 4, piece = PanelPiece(first = false, last = true)),
        )
    }

    @Test
    fun `with every part shown, the first and last rows take the panel's ends`() {
        // given
        val amounts = listOf(486.20, 352.75, 214.30)

        // when
        val rows = panelRows(amounts)

        // then
        rows shouldBe listOf(
            PanelRow(index = 0, piece = PanelPiece(first = true, last = false)),
            PanelRow(index = 1, piece = PanelPiece.Middle),
            PanelRow(index = 2, piece = PanelPiece(first = false, last = true)),
        )
    }

    @Test
    fun `a row alone is the whole panel`() {
        // given: one part with something in it, between two without
        val amounts = listOf(0.0, 64.10, 0.0)

        // when
        val rows = panelRows(amounts)

        // then
        rows shouldBe listOf(PanelRow(index = 1, piece = PanelPiece.Alone))
    }

    @Test
    fun `with nothing in any part, there are no rows`() {
        // given
        val amounts = listOf(0.0, 0.0, 0.0)

        // when
        val rows = panelRows(amounts)

        // then
        rows.shouldBeEmpty()
    }
}
