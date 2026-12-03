package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.nivy.base.model.Theme
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.data.model.MainTab
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs

/**
 * The + at the bar's end stays as it is when it opens the add menu, only turning into an x: the
 * same place, size and corners. Measured on its outline, each row's leftmost and rightmost pixel
 * of the button, as the + and the x inside it differ.
 */
class AddButtonLayoutTest {
    private var frame: BufferedImage? = null
    private var surface = 0
    private var hairline = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the + keeps its place, size and corners as the add menu opens`() {
        // given
        val closed = outline(expanded = false)

        // when
        val open = outline(expanded = true)

        // then
        assertEquals("rows of the button", closed.size, open.size)
        closed.zip(open).forEachIndexed { row, (before, after) ->
            assertEquals("row $row: the button's top (px)", before.y.toDouble(), after.y.toDouble(), Tolerance)
            assertEquals("row $row: its left edge (px)", before.first.toDouble(), after.first.toDouble(), Tolerance)
            assertEquals("row $row: its right edge (px)", before.last.toDouble(), after.last.toDouble(), Tolerance)
        }
    }

    private fun outline(expanded: Boolean): List<Row> {
        paparazzi.snapshot(name = if (expanded) "open" else "closed") {
            NivyPreview(theme = Theme.LIGHT) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                hairline = MaterialTheme.colorScheme.surfaceVariant.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    BottomBar(
                        tab = MainTab.HOME,
                        selectTab = {},
                        expanded = expanded,
                        setExpanded = {},
                        onAddIncome = {},
                        onAddExpense = {},
                        onAddTransfer = {},
                        onAddPlannedPayment = {},
                        quickAdds = QuickAddsMenu(
                            quickAdds = persistentListOf(),
                            baseData = AppBaseData("EUR", persistentListOf(), persistentListOf()),
                            onQuickAdd = {},
                            onEditQuickAdd = {},
                            onEdit = {},
                        ),
                        showAddAccountModal = {},
                        onAddBudget = {},
                    )
                }
            }
        }
        val image = frame!!
        // The bottom right corner, right of the bar's tabs and of the menu's buttons: the + and the
        // bar's or the menu's surface around it, and the bar's hairline above it while it's closed.
        val left = image.width - (Region * Px).toInt()
        val top = image.height - (Region * Px).toInt()
        return (top until image.height).mapNotNull { y ->
            val xs = (left until image.width).filter { x -> button(image.getRGB(x, y)) }
            if (xs.isEmpty()) null else Row(y, xs.first()..xs.last())
        }
    }

    // A pixel of the button, its fill or the edge's blend: far from the surface and the hairline.
    private fun button(pixel: Int) = distance(pixel, surface) > Far && distance(pixel, hairline) > Far

    private fun distance(a: Int, b: Int) =
        listOf(16, 8, 0).sumOf { shift -> abs((a shr shift and 0xFF) - (b shr shift and 0xFF)) }

    private class Row(val y: Int, range: IntRange) {
        val first = range.first
        val last = range.last
    }
}

// measuringPaparazzi's Pixel 6 Pro: 3.5 px a dp.
private const val Px = 3.5f

// The corner the + sits in, with room around it: it's 64 dp, 16 dp from the edge.
private const val Region = 90

// A channel's sum away from a color that an edge's blend can still be; and the room for it.
private const val Far = 90
private const val Tolerance = 1.0
