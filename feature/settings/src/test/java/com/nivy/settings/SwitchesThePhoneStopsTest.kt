package com.nivy.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.Test

/** Settings' switches that are on while the phone keeps them from doing anything: why, and the row that helps. */
class SwitchesThePhoneStopsTest : PageTapTest() {
    private val sent = mutableListOf<SettingsEvent>()

    @Test
    fun `without a screen lock Lock app says it doesn't ask, and the row under it sets one`() {
        // when
        onSettings(SampleSettingsState.copy(lockApp = true, hasScreenLock = false), tap("Set a screen lock"))

        // then
        words shouldContain "Your phone has no screen lock, so Nivy doesn't ask"
        words.shouldNotContainAnyOf(LockAppLine, "Lock after leaving")
        sent.single().shouldBeInstanceOf<SettingsEvent.OpenScreenLock>()

        // when it's there
        onSettings(SampleSettingsState.copy(lockApp = true, hasScreenLock = true))

        // then
        words shouldContainAll listOf(LockAppLine, "Lock after leaving")
        words shouldNotContain "Set a screen lock"
    }

    @Test
    fun `with Lock app off nothing speaks of a screen lock`() {
        onSettings(SampleSettingsState.copy(lockApp = false, hasScreenLock = false))

        words shouldContain LockAppLine
        words.shouldNotContainAnyOf("Set a screen lock", "Lock after leaving")
        sent shouldBe emptyList()
    }

    private fun onSettings(state: SettingsState, vararg steps: () -> Unit) =
        tapThrough(*steps, phone = phoneAt2x(height = 6_700)) {
            NivyPreview {
                val box = this
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    box.UI(state = state, onEvent = { sent += it })
                }
            }
        }

    private companion object {
        const val LockAppLine = "Asks for your fingerprint, face or screen lock"
    }
}
