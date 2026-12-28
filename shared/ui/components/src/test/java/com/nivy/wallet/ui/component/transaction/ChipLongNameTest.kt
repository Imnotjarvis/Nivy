package com.nivy.wallet.ui.component.transaction

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.TransactionType
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.ui.theme.components.NivyButton
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** A chip whose name goes on onto a second line, alone and beside an amount: the room it keeps, in dp. */
class ChipLongNameTest {
    private lateinit var root: RootForTest
    private lateinit var chip: Rect
    private lateinit var name: Rect
    private var amount: Rect? = null

    @get:Rule
    val paparazzi = measuringPaparazzi {
        // Where both are, read while the frame is up.
        val nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false)
        val text = nodes.single { it.reads(LongName) }
        name = text.place()
        chip = checkNotNull(text.parent).place()
        amount = nodes.singleOrNull { it.reads("-1,250.00 EUR") }?.place()
    }

    @Test
    fun `a transaction's category beside its amount has as much room as a short one`() {
        // when
        draw { EatingOut() }

        // then
        keepsItsRoom()
        checkNotNull(amount).top shouldBeLessThan chip.bottom
    }

    @Test
    fun `where a word of it has no room beside the amount, the amount goes under, at the row's end`() {
        // given: a phone 360 dp wide, its text at 130%
        paparazzi.unsafeUpdateConfig(DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260, fontScale = 1.3f))

        // when
        draw { EatingOut() }

        // then
        keepsItsRoom()
        checkNotNull(amount).top shouldBeGreaterThan chip.bottom
        checkNotNull(amount).right shouldBe (360f - 32f plusOrMinus Pixel)
    }

    // As a planned payment's chips are.
    @Test
    fun `a button as wide as its text has as much room as with a short one`() {
        // when
        draw {
            Column(Modifier.width(200.dp)) {
                NivyButton(text = LongName, padding = 8.dp, textEdgePadding = 14.dp) {}
            }
        }

        // then
        keepsItsRoom()
    }

    // A transaction without a title, its category in the title's place.
    @Composable
    private fun EatingOut() {
        val bank = previewAccount("Bank", color = Color.Blue, currency = "EUR")
        val eatingOut = previewCategory(LongName)
        TransactionCard(
            baseData = AppBaseData("EUR", persistentListOf(bank), persistentListOf(eatingOut)),
            transaction = previewTransaction(
                type = TransactionType.EXPENSE,
                account = bank,
                amount = 1_250.0,
                time = Instant.parse("2026-11-20T12:00:00Z"),
                category = eatingOut.id,
            ),
            shouldShowAccountSpecificColorInTransactions = false,
            onPayOrGet = {},
            onClick = {},
        )
    }

    private fun draw(content: @Composable () -> Unit) {
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview { Column { content() } }
        }
    }

    private fun keepsItsRoom() {
        // Two lines of 16 dp at least.
        name.height shouldBeGreaterThan 31f
        chip.right - name.right shouldBe (14f plusOrMinus Pixel)
        name.top - chip.top shouldBe (8f plusOrMinus Pixel)
        chip.bottom - name.bottom shouldBe (8f plusOrMinus Pixel)
    }

    private fun SemanticsNode.reads(words: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == words }

    private fun SemanticsNode.place() = Rect(positionInRoot / PxPerDp.toFloat(), size.toSize() / PxPerDp.toFloat())

    private companion object {
        const val LongName = "Restaurants, bars and takeaways"

        // Rounded to a whole pixel here and there.
        const val Pixel = 0.6f
    }
}
