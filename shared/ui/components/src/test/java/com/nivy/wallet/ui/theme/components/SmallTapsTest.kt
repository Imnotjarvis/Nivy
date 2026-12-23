package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.nivy.ui.R
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.theme.modal.edit.ChooseCategoryModal
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * A small control in a button, or a row, with a tap of its own takes the taps just over and under it,
 * which would otherwise be the row's: a month's ×, a switch, and a chosen category's Remove.
 */
class SmallTapsTest : FingerTest() {
    private val tapped = mutableListOf<String>()

    @Test
    fun `over and under a month's ×, a tap goes back to this month`() {
        // when
        tapAround("This month") {
            Column(Modifier.padding(48.dp)) {
                NivyOutlinedButton(
                    text = "Jan 2023",
                    iconStart = R.drawable.ic_calendar,
                    onClear = { tapped += "this month" },
                    clearLabel = "This month",
                ) { tapped += "another month" }
            }
        }

        // then
        tapped shouldBe listOf("this month", "this month")
    }

    @Test
    fun `over and under a row's switch, a tap switches it`() {
        // when
        tapAround("switch") {
            Row(
                Modifier
                    .padding(vertical = 48.dp)
                    .fillMaxWidth()
                    .clickable { tapped += "row" }
                    .padding(vertical = 4.dp)
            ) {
                NivySwitch(
                    enabled = true,
                    modifier = Modifier.testTag("switch"),
                    onEnabledChange = { tapped += if (it) "on" else "off" },
                )
            }
        }

        // then
        tapped shouldBe listOf("off", "off")
    }

    @Test
    fun `over and under a chosen category's Remove, a tap removes it`() {
        // given
        val gifts = previewCategory("Gifts")

        // when
        tapAround("Remove", taps = 1) {
            ChooseCategoryModal(
                visible = true,
                initialCategory = gifts,
                categories = listOf(gifts),
                mostUsed = emptyList(),
                showCategoryModal = {},
                onCategoryChanged = { tapped += it?.name?.value ?: "none" },
                dismiss = {},
            )
        }

        // then
        tapped shouldBe listOf("none")
    }

    // Taps 22 dp over the middle of the part named [name], then as far under it.
    private fun tapAround(name: String, taps: Int = 2, page: @Composable BoxWithConstraintsScope.() -> Unit) =
        touches({ NivyPreview { page() } }) {
            val middle = part(name).center
            listOf(-Near, Near).take(taps).forEach {
                touch(listOf(middle + Offset(0f, it)))
                rest()
            }
        }

    private companion object {
        // 22 dp at 2 pixels a dp.
        const val Near = 44f
    }
}
