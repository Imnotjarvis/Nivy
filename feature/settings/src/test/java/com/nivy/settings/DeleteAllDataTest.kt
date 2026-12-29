package com.nivy.settings

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What Settings asks, twice, before it deletes everything. */
class DeleteAllDataTest : PageTapTest() {
    private val sent = mutableListOf<SettingsEvent>()

    @Test
    fun `the first question says Continue, not Delete, and only leads to the second, which deletes`() {
        // when
        tapThrough(
            tap("Delete all data"),
            {
                words shouldContainAll listOf(
                    "Delete all data?",
                    "This deletes everything in Nivy, settings too. The backups already saved stay in their folders.",
                )
                words shouldNotContain "Delete"
                tap("Continue")()
            },
            {
                words shouldNotContain "Delete all data?"
                words shouldContain "Confirm permanent deletion for all of your data"
                sent shouldBe emptyList()
                tap("Delete")()
            },
            phone = phoneAt2x(height = WholePage),
        ) {
            NivyPreview {
                val box = this
                CompositionLocalProvider(LocalContext provides ActivityStandIn(LocalContext.current)) {
                    box.UI(state = SampleSettingsState, onEvent = { sent += it })
                }
            }
        }

        // then
        sent shouldBe listOf(SettingsEvent.DeleteAllUserData)
    }

    private companion object {
        // 3,350 dp: taller than the whole page.
        const val WholePage = 6_700
    }
}
