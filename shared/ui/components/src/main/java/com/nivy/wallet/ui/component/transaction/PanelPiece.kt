package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.nivy.design.system.glass.glassPiece
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.design.system.shapes.ShapeBottom
import com.nivy.design.system.shapes.ShapeTop
import com.nivy.design.system.shapes.smoothCorners
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem

/**
 * Where a row sits on its panel, a day's rows or a due section's drawn one under the other as one
 * surface, each its own item of the list: the [first] rounds the panel's top corners, the [last]
 * its bottom ones, a row alone all four, and the rows between none, with neither a gap nor a line
 * between them.
 */
@Immutable
data class PanelPiece(val first: Boolean, val last: Boolean) {
    companion object {
        /** A row alone on its panel. */
        val Alone = PanelPiece(first = true, last = true)

        /** A row between others. */
        val Middle = PanelPiece(first = false, last = false)

        /**
         * The piece of the entry at [index] of a [history]: a day's rows are the entries between two
         * of its dates.
         */
        fun of(history: List<TransactionHistoryItem>, index: Int) = PanelPiece(
            first = history.getOrNull(index - 1) !is TransactionHistoryEntry,
            last = history.getOrNull(index + 1) !is TransactionHistoryEntry,
        )
    }
}

/** The piece's outline: the app's corners where the panel has them. */
internal val PanelPiece.shape: Shape
    get() = when {
        first && last -> smoothCorners(AppCornerRadius.value)
        first -> ShapeTop
        last -> ShapeBottom
        else -> RectangleShape
    }

/**
 * Draws [piece] of a panel in [color], the panels' surfaceVariant, 16 dp from the screen's sides:
 * what's drawn after it, a tap's ripple too, is clipped to the piece. Rows other than transactions
 * make a panel this way too, as the loans do.
 */
fun Modifier.panelPiece(piece: PanelPiece, color: Color): Modifier = this
    .fillMaxWidth()
    .padding(horizontal = 16.dp)
    .clip(piece.shape)
    .glassPiece(color, piece.shape, opens = piece.first, closes = piece.last)

/** How far a row's content is from its panel's sides. */
internal val RowSide = 16.dp
