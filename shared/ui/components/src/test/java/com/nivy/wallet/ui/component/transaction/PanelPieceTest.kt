package com.nivy.wallet.ui.component.transaction

import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * A history's rows are pieces of their day's panel, the rows between two of its dates: the first
 * starts the panel, the last ends it, a row alone is all of it and the rows between are neither.
 */
class PanelPieceTest {
    @Test
    fun `a row alone between two dates is a panel of its own`() {
        // given
        val history = listOf(date(7), row(1), date(6), row(2), row(3), date(5), row(4))

        // when
        val piece = PanelPiece.of(history, index = 1)

        // then
        piece shouldBe PanelPiece.Alone
    }

    @Test
    fun `a day's first row starts its panel, its last ends it, and those between do neither`() {
        // given
        val history = listOf(date(7), row(1), date(6), row(2), row(3), row(4), date(5), row(5))

        // when
        val pieces = (3..5).map { PanelPiece.of(history, it) }

        // then
        pieces shouldBe listOf(
            PanelPiece(first = true, last = false),
            PanelPiece.Middle,
            PanelPiece(first = false, last = true),
        )
    }

    @Test
    fun `the list's first day starts its panel with the row after the list's first date`() {
        // given
        val history = listOf(date(7), row(1), row(2), date(6), row(3))

        // when
        val pieces = (1..2).map { PanelPiece.of(history, it) }

        // then
        pieces shouldBe listOf(PanelPiece(first = true, last = false), PanelPiece(first = false, last = true))
    }

    @Test
    fun `the list's last day ends its panel with the list's last row`() {
        // given
        val history = listOf(date(7), row(1), date(6), row(2), row(3))

        // when
        val pieces = (3..4).map { PanelPiece.of(history, it) }

        // then
        pieces shouldBe listOf(PanelPiece(first = true, last = false), PanelPiece(first = false, last = true))
    }

    @Test
    fun `a day of one row at the end of the list is a panel of its own`() {
        // given
        val history = listOf(date(7), row(1), row(2), date(6), row(3))

        // when
        val piece = PanelPiece.of(history, index = 4)

        // then
        piece shouldBe PanelPiece.Alone
    }

    private fun date(day: Int) =
        TransactionHistoryDateDivider(date = LocalDate.of(2026, 11, day), income = 0.0, expenses = 0.0)

    private fun row(n: Long) = TransactionHistoryEntry(
        previewTransaction(
            type = TransactionType.EXPENSE,
            account = Bank,
            amount = 10.0,
            time = Instant.parse("2026-11-05T12:00:00Z"),
            title = "Row $n",
            id = UUID(0, n),
        )
    )

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 100))
    }
}
