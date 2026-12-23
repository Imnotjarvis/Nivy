package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.cash.paparazzi.DeviceConfig
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test

/**
 * A row of an editor's panel: how tall it is, and where its icon, its name, its note and what it ends in
 * are, side by side or, with no room for that, under each other. In dp.
 */
class EditorRowsLayoutTest {
    private lateinit var root: RootForTest
    private lateinit var icon: Rect
    private var parts = emptyMap<String, Rect>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        // Where each is, read while the frame is up.
        parts = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
            .mapNotNull { node -> node.name()?.let { it to place(node.positionInRoot, node.size) } }
            .toMap()
    }

    @Test
    fun `a row is 56 dp tall, its icon, its name and its value level with each other`() {
        // when
        draw { EditorRow(name = "Category", value = "Groceries", modifier = TheRow, onClick = {}, icon = { Icon() }) }

        // then
        row().height shouldBe Tallness
        icon.center.x shouldBe (28f plusOrMinus Pixel)
        part("Category").left shouldBe (NameStart plusOrMinus Pixel)
        part("Groceries").right shouldBe (row().right - 16f plusOrMinus Pixel)
        listOf(icon, part("Category"), part("Groceries")).forEach { it.center.y shouldBe (28f plusOrMinus Pixel) }
    }

    @Test
    fun `a note is 4 dp under the name, the row growing for the two`() {
        // when
        draw {
            EditorRow(name = "Pay with", value = "Visa", modifier = TheRow, note = OnCard, icon = { Icon() })
        }

        // then
        val (name, note) = part("Pay with") to part(OnCard)
        row().height shouldBeGreaterThan Tallness
        name.top shouldBe (12f plusOrMinus Pixel)
        note.topLeft.shouldBeAt(Offset(name.left, name.bottom + 4f))
        note.bottom shouldBe (row().bottom - 12f plusOrMinus Pixel)
        listOf(icon, part("Visa")).forEach { it.center.y shouldBe (row().center.y plusOrMinus Pixel) }
    }

    @Test
    fun `a value with no room beside the name goes under it whole, and the note after it`() {
        // given
        draw { EditorRow(name = "Category", value = "Groceries", icon = { Icon() }) }
        val line = part("Groceries").height

        // when
        draw(Narrow) {
            EditorRow(name = "Pay with", value = LongName, modifier = TheRow, note = OnCard, icon = { Icon() })
        }

        // then
        val (name, value, note) = listOf("Pay with", LongName, OnCard).map(::part)
        value.topLeft.shouldBeAt(Offset(name.left, name.bottom + 4f))
        value.right shouldBeLessThan row().right - 16f + Pixel
        // On two lines, as it's longer than the row.
        value.height shouldBe (2 * line plusOrMinus Pixel)
        note.topLeft.shouldBeAt(Offset(name.left, value.bottom + 4f))
        note.bottom shouldBe (row().bottom - 12f plusOrMinus Pixel)
        icon.center.y shouldBe (row().center.y plusOrMinus Pixel)
    }

    @Test
    fun `a name isn't wrapped to make room for its value, which goes under it`() {
        // when
        draw(Narrow.copy(fontScale = 2f)) {
            EditorRow(name = "Add money to", value = "Savings", modifier = TheRow, icon = { Icon() })
        }

        // then
        part("Savings").topLeft.shouldBeAt(Offset(NameStart, part("Add money to").bottom + 4f))
        // Both on one line.
        part("Add money to").height shouldBe (part("Savings").height plusOrMinus Pixel)
    }

    @Test
    fun `chips are 8 dp apart at the end, or under the name where they don't fit`() {
        // given
        val date: @Composable () -> Unit = {
            EditorChipsRow(name = "Date", modifier = TheRow, icon = { Icon() }) {
                PanelChip(text = "Nov 3", onClick = {}, modifier = Modifier.testTag("day"))
                PanelChip(text = "5:30 PM", onClick = {}, modifier = Modifier.testTag("time"))
            }
        }

        // when
        draw(Narrow, date)

        // then
        row().height shouldBe Tallness
        part("time").right shouldBe (row().right - 16f plusOrMinus Pixel)
        part("day").right shouldBe (part("time").left - 8f plusOrMinus Pixel)
        part("day").center.y shouldBe (part("Date").center.y plusOrMinus Pixel)

        // when
        draw(Narrow.copy(fontScale = 2f), date)

        // then
        part("day").left shouldBe (part("Date").left plusOrMinus Pixel)
        part("day").top shouldBe (part("Date").bottom + 4f plusOrMinus Pixel)
        part("time").right shouldBeLessThan row().right - 16f + Pixel
        part("time").bottom shouldBeLessThan row().bottom
    }

    @Test
    fun `a switch stays at the end, the name wrapping beside it`() {
        // when
        draw(Narrow.copy(fontScale = 2f)) {
            EditorSwitchRow(name = Switched, on = true, onChange = {}, modifier = TheRow, icon = { Icon() })
        }

        // then
        val name = part(Switched)
        name.left shouldBe (NameStart plusOrMinus Pixel)
        // The switch is 52 dp wide, and 16 dp from the name and from the row's end.
        name.right shouldBeLessThan row().right - 16f - 52f - 16f + Pixel
        name.top shouldBe (12f plusOrMinus Pixel)
        name.bottom shouldBe (row().bottom - 12f plusOrMinus Pixel)
        icon.center.y shouldBe (row().center.y plusOrMinus Pixel)
    }

    @Test
    fun `right to left, a row is turned round`() {
        // when
        draw(direction = LayoutDirection.Rtl) {
            EditorRow(name = "Category", value = "Groceries", modifier = TheRow, icon = { Icon() })
        }

        // then
        icon.center.x shouldBe (row().right - 28f plusOrMinus Pixel)
        part("Category").right shouldBe (row().right - NameStart plusOrMinus Pixel)
        part("Groceries").left shouldBe (16f plusOrMinus Pixel)
    }

    // As big as the app's own on a row.
    @Composable
    private fun Icon() = Box(Modifier.size(24.dp).onPlaced { icon = place(it.positionInRoot(), it.size) })

    private fun draw(
        phone: DeviceConfig = DeviceConfig.PIXEL_6_PRO,
        direction: LayoutDirection,
        row: @Composable () -> Unit,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Column { row() }
                }
            }
        }
    }

    private fun draw(phone: DeviceConfig = DeviceConfig.PIXEL_6_PRO, row: @Composable () -> Unit) =
        draw(phone, LayoutDirection.Ltr, row)

    private fun row() = part("row")
    private fun part(name: String) = parts.getValue(name)

    private fun SemanticsNode.name(): String? = config.getOrNull(SemanticsProperties.TestTag)
        ?: config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text

    private fun place(at: Offset, size: IntSize) = Rect(at / PxPerDp.toFloat(), size.toSize() / PxPerDp.toFloat())

    private fun Offset.shouldBeAt(place: Offset) {
        x shouldBe (place.x plusOrMinus Pixel)
        y shouldBe (place.y plusOrMinus Pixel)
    }

    private companion object {
        val TheRow = Modifier.testTag("row")

        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val Narrow = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)

        const val OnCard = "Charged to Bank"
        const val LongName = "Joint account at the savings bank"
        const val Switched = "Leave out of statistics"

        const val Tallness = 56f
        const val NameStart = 56f

        // Rounded to a whole pixel here and there.
        const val Pixel = 0.3f
    }
}
