package com.nivy.wallet.ui.theme.modal

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PhoneWindow
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * Where a dialog that a finger left scrolled is as it opens again: at its top. The phone is a small one: on
 * a taller one so little of the period's sheet is out of sight that it goes back to its top by itself.
 */
class ModalOpeningTest : FingerTest() {
    override val phone = NarrowPhone

    private var open by mutableStateOf(true)

    @Test
    fun `a dialog opens at its top again`() = opensAtItsTop("Title") {
        NivyModal(visible = open, dismiss = {}, primaryAction = {}) {
            ModalTitle("Title")
            Spacer(Modifier.height(1_000.dp))
        }
    }

    @Test
    fun `so does the period's, which goes to its end for what's typed there`() = opensAtItsTop("Choose month") {
        ChoosePeriodModal(
            modal = remember(open) { ChoosePeriodModalData(period = December).takeIf { open } },
            dismiss = {},
        ) {}
    }

    private fun opensAtItsTop(title: String, dialog: @Composable BoxWithConstraintsScope.() -> Unit) =
        touches({ PhoneWindow { NivyPreview(content = dialog) } }) {
            // given
            val top = part(title).top
            touch(listOf(Offset(Middle, Low), Offset(Middle, High)), legFrames = 10)
            rest()
            part(title).top shouldBeLessThan top

            // when
            open = false
            rest()
            open = true
            rest()

            // then
            part(title).top shouldBe top
        }

    private companion object {
        val December = TimePeriod(month = Month.fromMonthValue(12), year = 2026)

        // Down the screen's middle, in pixels, two a dp.
        const val Middle = 360f
        const val Low = 1_200f
        const val High = 400f
    }
}
