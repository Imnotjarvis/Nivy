package com.nivy.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Settings' one switch for the app's amounts, and Settings itself with them hidden. */
class SettingsHiddenAmountsTest : HiddenAmountsTest() {
    private val events = mutableListOf<SettingsEvent>()

    @Test
    fun `no amount can be read on Settings`() {
        amountsLeftOn { Page() } shouldBe emptySet()

        said shouldContain "Hide amounts"
    }

    @Test
    fun `nor what Insights' key was charged`() {
        val state = SampleSettingsState.copy(insightsKeyAdded = true, insightsSpent = InsightsSpent.Known(0.012))

        amountsLeftOn { Page(state) } shouldBe emptySet()

        said shouldContain "****\u00A0USD"
    }

    @Test
    fun `with only some amounts hidden, what the key was charged is spending`() {
        val state = SampleSettingsState.copy(insightsKeyAdded = true, insightsSpent = InsightsSpent.Known(0.012))

        for (group in AmountGroup.entries) {
            withClue(group) {
                amountsLeftOn(hiding = setOf(group)) { Page(state) } shouldBe
                    if (group == AmountGroup.SPENDING) emptySet() else setOf("0.012 USD")
            }
        }
    }

    @Test
    fun `one switch in Privacy hides every amount and shows them again`() {
        // when
        tapThrough(tap("Hide amounts"), phone = WholePage) { Page() }

        // then
        words shouldContain "Everywhere in the app and in the widget. The eye beside Home's balance does the same"
        listOf("Hide balance", "Hide income").forEach { words shouldNotContain it }
        events shouldBe listOf(SettingsEvent.SetHideAmounts(true))

        // when
        tapThrough(tap("Hide amounts"), phone = WholePage) { Page(SampleSettingsState.copy(hideAmounts = true)) }

        // then
        events.last() shouldBe SettingsEvent.SetHideAmounts(false)
    }

    @Composable
    private fun Page(state: SettingsState = SampleSettingsState) = NivyPreview {
        val box = this
        CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
            box.UI(state = state, onEvent = { events += it })
        }
    }

    private companion object {
        // 3,000 dp: taller than the whole page.
        val WholePage = phoneAt2x(height = 6_000)
    }
}
