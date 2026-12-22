package com.nivy.settings

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp
import com.nivy.base.model.ColorStrength
import com.nivy.design.system.colors.ColorMode
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** The phone's ticks under a finger on the settings' two sliders, from one end to the other. */
class SettingsSliderTicksTest : FingerTest() {
    @After
    fun putSettingsBack() {
        ColorMode.strength = ColorStrength.SOFT
        AppCornerRadius.setting = null
    }

    @Test
    fun `the color strength ticks at each of its stops, Medium, Strong and Full`() {
        // given
        ColorMode.strength = ColorStrength.SOFT

        // when
        slide("Color strength") { ChooseColorStrengthModal(visible = true, dismiss = {}, onSet = {}) }

        // then
        felt shouldBe ticks(3)
    }

    @Test
    fun `the corner radius ticks as its word changes, at Slight and at Round, not at every dp`() {
        // given
        AppCornerRadius.setting = 0.dp

        // when
        slide("Corner radius") { ChooseCornerRadiusModal(visible = true, dismiss = {}, onSet = {}) }

        // then
        felt shouldBe ticks(2)
    }

    @Test
    fun `a slider opened, or pressed where it is, is silent`() {
        // when
        touch({ NivyPreview { ChooseColorStrengthModal(visible = true, dismiss = {}, onSet = {}) } }) {
            listOf(part("Color strength").at(NearStart))
        }

        // then
        felt shouldBe emptyList()
    }

    private fun slide(slider: String, dialog: @Composable BoxWithConstraintsScope.() -> Unit) =
        touch({ NivyPreview(content = dialog) }) { listOf(part(slider).at(NearStart), part(slider).at(NearEnd)) }

    private fun ticks(count: Int) = List(count) { HapticFeedbackType.SegmentTick }

    private companion object {
        // Of a slider's width: over its first stop and its last, inside what a finger can touch.
        const val NearStart = 0.05f
        const val NearEnd = 0.95f
    }
}
