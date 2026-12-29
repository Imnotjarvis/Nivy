package com.nivy.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

    @Test
    fun `blocked by Android the daily reminder says it won't come, and the row under it asks`() {
        // when
        onSettings(SampleSettingsState.copy(showsReminder = false), tap("Allow notifications"))

        // then
        words shouldContain "Android blocks Nivy's reminder, so it won't come"
        words.none { it.endsWith(ReminderLine) } shouldBe true
        sent.single().shouldBeInstanceOf<SettingsEvent.AllowReminder>()

        // when it's allowed
        onSettings(SampleSettingsState.copy(showsReminder = true))

        // then
        words.any { it.endsWith(ReminderLine) } shouldBe true
        words shouldNotContain "Allow notifications"
    }

    @Test
    fun `turned off while it's blocked, the daily reminder is as it always was, and the row under it closes`() {
        // given
        var state by mutableStateOf(SampleSettingsState.copy(showsReminder = false))

        // when
        tapThrough(tap("Daily reminder"), phone = phoneAt2x(height = 6_700)) {
            Settings(state) {
                sent += it
                state = state.copy(showNotifications = false)
            }
        }

        // then
        sent.single().shouldBeInstanceOf<SettingsEvent.SetShowNotifications>().showNotifications shouldBe false
        words.any { it.endsWith(ReminderLine) } shouldBe true
        words shouldNotContain "Allow notifications"
        // Not at once: it's still there as the switch is off already.
        read.any { page -> "Allow notifications" in page && page.any { it.endsWith(ReminderLine) } } shouldBe true
    }

    private fun onSettings(state: SettingsState, vararg steps: () -> Unit) =
        tapThrough(*steps, phone = phoneAt2x(height = 6_700)) { Settings(state) { sent += it } }

    @Composable
    private fun Settings(state: SettingsState, onEvent: (SettingsEvent) -> Unit) = NivyPreview {
        val box = this
        CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
            box.UI(state, onEvent)
        }
    }

    private companion object {
        const val LockAppLine = "Asks for your fingerprint, face or screen lock"

        // After the hour it comes at.
        const val ReminderLine = "on days without a transaction"
    }
}
