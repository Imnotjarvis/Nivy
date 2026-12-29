package com.nivy.home

import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What Home asks before it skips every overdue payment. */
class HomeSkipAllTest : PageTapTest() {
    private val home = FullHome.copy(overdue = FullHome.overdue.copy(expanded = true))
    private val sent = mutableListOf<HomeEvent>()

    @Test
    fun `its button says Skip all, not Delete, and skips them`() {
        // when
        tapThrough(
            tap("Skip all"),
            {
                words shouldContain "Confirm skipping all"
                words shouldContain "Are you sure you want to skip the 2 overdue payments listed?"
                words shouldNotContain "Delete"
                sent shouldBe emptyList()
                // The question's, over the page's.
                tap("Skip all")()
            },
        ) {
            NivyPreview(timeProvider = FullHomeDay) {
                HomeUi(uiState = home, onEvent = { sent += it })
            }
        }

        // then
        sent shouldBe listOf(HomeEvent.SkipAllPlanned(home.overdue.trns))
        words shouldNotContain "Confirm skipping all"
    }
}
