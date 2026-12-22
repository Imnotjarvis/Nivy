package com.nivy.design.system.haptics

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.nivy.base.SaveHaptics
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import org.junit.Test

class SaveClicksTest {
    private val saves = SaveHaptics()
    private val felt = mutableListOf<HapticFeedbackType>()

    @Test
    fun `a save clicks once as it ends, and one refused clicks twice`() {
        // when
        onScreen {
            saves.ended(saved = true)
            saves.ended(saved = false)
        }

        // then
        felt shouldBe listOf(HapticFeedbackType.Confirm, HapticFeedbackType.Reject)
    }

    @Test
    fun `a save that ended with the app off the screen isn't felt later`() {
        // given
        saves.ended(saved = true)

        // when
        onScreen {}

        // then
        felt shouldBe emptyList()
    }

    @Test
    fun `nothing clicks once the app is off the screen`() {
        // given
        onScreen {}

        // when
        saves.ended(saved = true)

        // then
        felt shouldBe emptyList()
    }

    // The clicks are listening while [block] runs, as they are while the app is on screen.
    private fun onScreen(block: () -> Unit) {
        val recomposer = Recomposer(Dispatchers.Unconfined)
        val composition = Composition(NoNodes, recomposer)
        composition.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides Felt()) { SaveClicks(saves) }
        }
        try {
            block()
        } finally {
            composition.dispose()
            recomposer.cancel()
        }
    }

    private inner class Felt : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    // The clicks draw nothing: no layout nodes.
    private object NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
