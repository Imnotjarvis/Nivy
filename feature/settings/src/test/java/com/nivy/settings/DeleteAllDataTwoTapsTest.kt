package com.nivy.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalContext
import com.nivy.ui.testing.FingerTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Two taps on the first question's Continue, where the last one's Delete then comes. */
class DeleteAllDataTwoTapsTest : FingerTest() {
    // 3,350 dp: taller than the whole page.
    override val phone = phoneAt2x(height = 6_700)

    private val sent = mutableListOf<SettingsEvent>()

    @Test
    fun `two quick taps on Continue delete nothing, and leave the last question open`() {
        // when
        tapContinueTwice(framesBetween = 0)

        // then
        sent shouldBe emptyList()
    }

    @Test
    fun `nor do two slower ones, once the last question is there`() {
        // when
        tapContinueTwice(framesBetween = 5)

        // then
        sent shouldBe emptyList()
    }

    @Test
    fun `nor two slower still`() {
        // when
        tapContinueTwice(framesBetween = 8)

        // then
        sent shouldBe emptyList()
    }

    @Test
    fun `a tap there half a second later deletes`() {
        // when
        tapContinueTwice(framesBetween = 14)

        // then
        sent shouldBe listOf(SettingsEvent.DeleteAllUserData)
    }

    private fun tapContinueTwice(framesBetween: Int) = touches({ Page() }) {
        touch(listOf(part("Delete all data").center))
        // The time a question takes no touches for, and more.
        repeat(2) { rest() }
        val button = listOf(part("Continue").center)
        touch(button)
        repeat(framesBetween) { withFrameNanos {} }
        touch(button)
        rest()
        // It's still there to answer.
        part("Confirm permanent deletion for all of your data")
    }

    @Composable
    private fun Page() = NivyPreview {
        val box = this
        CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
            box.UI(state = SampleSettingsState, onEvent = { sent += it })
        }
    }
}
