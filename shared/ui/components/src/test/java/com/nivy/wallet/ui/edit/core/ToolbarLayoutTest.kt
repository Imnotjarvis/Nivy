package com.nivy.wallet.ui.edit.core

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.TransactionType
import com.nivy.ui.R
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.theme.components.CircleButton
import io.kotest.assertions.withClue
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/**
 * An editor's top row: where its buttons are, on one row or, with no room for that, the type under the
 * others. In dp.
 */
class ToolbarLayoutTest {
    private lateinit var root: RootForTest

    // Each button by what it reads.
    private var buttons = emptyMap<String, Rect>()

    @get:Rule
    val paparazzi = measuringPaparazzi {
        buttons = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).mapNotNull { node ->
            val name = node.config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: node.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text
            name?.let { it to node.boundsInRoot.inDp() }
        }.toMap()
    }

    @Test
    fun `the buttons are on one row, 24 dp from the sides, the type before the ones at the end`() {
        // when
        draw(Wide, TransactionType.TRANSFER)

        // then
        button("Close").left shouldBe (24f plusOrMinus Pixel)
        button(Type).right shouldBe (button(Menu).left - 12f plusOrMinus Pixel)
        button(Menu).right shouldBe (button("Delete").left - 12f plusOrMinus Pixel)
        button("Delete").right shouldBe (420f - 24f plusOrMinus Pixel)
        buttons.values.forEach { it.center.y shouldBe (button("Close").center.y plusOrMinus Pixel) }
    }

    @Test
    fun `a new item's type is the last button, 24 dp from the side too`() {
        // when
        draw(Wide, TransactionType.TRANSFER, item = null)

        // then
        button(Menu).right shouldBe (420f - 24f plusOrMinus Pixel)
        button(Type).right shouldBe (button(Menu).left - 12f plusOrMinus Pixel)

        // when
        draw(Wide, TransactionType.TRANSFER, item = null, hasMenu = false)

        // then
        button(Type).right shouldBe (420f - 24f plusOrMinus Pixel)
    }

    @Test
    fun `on a narrow phone they stay on one row, each of them whole, sharing the room there is`() {
        // when
        draw(Narrower, TransactionType.TRANSFER)

        // then: as much between each two as at the screen's edge
        buttons.values.forEach { it.center.y shouldBe (button("Close").center.y plusOrMinus Pixel) }
        val room = 352f - button("Delete").right
        room shouldBeGreaterThan 8f
        room shouldBeLessThan 12f
        button(Type).left - button("Close").right shouldBe (room plusOrMinus Pixel * 2)
        button(Menu).left - button(Type).right shouldBe (room plusOrMinus Pixel * 2)
        button("Delete").left - button(Menu).right shouldBe (room plusOrMinus Pixel * 2)
        shouldBeWhole()
    }

    @Test
    fun `a little short of room, it's the screen's edge that gives way first`() {
        // when
        draw(Narrow, TransactionType.EXPENSE)

        // then
        button("Expense").left shouldBeGreaterThan button("Close").right + 12f - Pixel
        button(Menu).left - button("Expense").right shouldBe (12f plusOrMinus Pixel)
        button("Delete").left - button(Menu).right shouldBe (12f plusOrMinus Pixel)
        button("Delete").right shouldBeGreaterThan 360f - 24f
        button("Delete").right shouldBeLessThan 360f - 12f + Pixel
    }

    @Test
    fun `where it has no room between them, the type goes under the buttons, each of them whole`() {
        // when
        draw(Narrow.copy(fontScale = 2f), TransactionType.EXPENSE)

        // then
        button("Expense").left shouldBe (24f plusOrMinus Pixel)
        button("Expense").top shouldBe (button("Delete").bottom + 8f plusOrMinus Pixel)
        button("Close").left shouldBe (24f plusOrMinus Pixel)
        button("Delete").right shouldBe (360f - 24f plusOrMinus Pixel)
        shouldBeWhole()
    }

    // The round buttons are as wide as they're tall, and in the screen.
    private fun shouldBeWhole() = listOf("Close", Menu, "Delete").forEach { name ->
        withClue(name) {
            button(name).width shouldBe (button(name).height plusOrMinus Pixel)
            button(name).right shouldBeLessThan 360f
        }
    }

    private fun draw(
        phone: DeviceConfig,
        type: TransactionType,
        item: UUID? = UUID(0, 1),
        hasMenu: Boolean = true,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                Toolbar(
                    type = type,
                    initialTransactionId = item,
                    onDeleteTrnModal = {},
                    onChangeTransactionTypeModal = {},
                    menu = if (hasMenu) ({ MenuButton() }) else null,
                )
            }
        }
    }

    @Composable
    private fun MenuButton() = CircleButton(
        modifier = Modifier.size(48.dp),
        icon = R.drawable.ic_more_vertical,
        contentDescription = Menu,
        onClick = {},
    )

    private fun button(name: String) = buttons.getValue(name)

    private fun Rect.inDp() = PxPerDp.toFloat().let { Rect(left / it, top / it, right / it, bottom / it) }

    private companion object {
        const val Type = "Transfer"
        const val Menu = "More options"

        // 420 and 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp, and 352, where the longest type
        // has less than 12 dp around it.
        val Wide = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_470)
        val Narrow = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)
        val Narrower = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_232)

        // Rounded to a whole pixel here and there.
        const val Pixel = 0.6f
    }
}
