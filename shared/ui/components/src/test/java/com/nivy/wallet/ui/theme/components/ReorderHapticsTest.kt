package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.Reorderable
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What the phone plays as a row is moved by its handle, in the list accounts, budgets and the others share. */
class ReorderHapticsTest : FingerTest() {
    private data class Row(val order: Double) : Reorderable {
        override fun getItemOrderNum() = order
        override fun withNewOrderNum(newOrderNum: Double) = copy(order = newOrderNum)
    }

    @Test
    fun `a row clicks as it's picked up, then ticks at each row it passes and as it's let go`() {
        // when: past the next two
        touch({ Rows() }) { listOf(handle(row = 0f), handle(row = 2.2f)) }

        // then
        felt shouldBe listOf(
            HapticFeedbackType.LongPress,
            HapticFeedbackType.SegmentTick,
            HapticFeedbackType.SegmentTick,
            HapticFeedbackType.GestureEnd,
        )
    }

    @Test
    fun `a row let go where it was passes none`() {
        // when
        touch({ Rows() }) { listOf(handle(row = 0f)) }

        // then
        felt shouldBe listOf(HapticFeedbackType.LongPress, HapticFeedbackType.GestureEnd)
    }

    @Composable
    private fun Rows() = NivyPreview {
        ReorderModalSingleType(
            visible = true,
            initialItems = List(5) { Row(order = it.toDouble()) },
            dismiss = {},
            titleContent = { Box(Modifier.fillMaxWidth().height(TitleHeight.dp).testTag(Title)) },
        ) { _, _ -> Box(Modifier.fillMaxWidth().height(RowHeight.dp)) }
    }

    // The middle of the handle of the [row]-th from the top, at 2 pixels a dp: it's 24 dp in and 24 dp
    // wide, and the list starts 24 dp under its title.
    private fun handle(row: Float) = Offset(x = 72f, y = part(Title).bottom + 48f + (row + 0.5f) * RowHeight * 2)

    private companion object {
        const val Title = "title"
        const val TitleHeight = 32
        const val RowHeight = 56
    }
}
