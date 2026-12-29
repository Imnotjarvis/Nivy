package com.nivy.search

import com.nivy.design.utils.hideKeyboard
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.junit.After
import org.junit.Before
import org.junit.Test

/** What Search asks before it skips every overdue payment it found. */
class SearchSkipAllTest : PageTapTest() {
    private val sent = mutableListOf<SearchEvent>()

    @Before
    fun setUp() = mockkStatic(Keyboard)

    @After
    fun tearDown() = unmockkStatic(Keyboard)

    @Test
    fun `it says how many it skips, and skips them only then`() {
        // when
        onTheResults(
            tap("Skip all"),
            {
                words shouldContainAll listOf(
                    "Confirm skipping all",
                    "Are you sure you want to skip the 3 overdue payments listed?",
                )
                sent shouldBe emptyList()
                // The question's, over the page's.
                tap("Skip all")()
            },
        )

        // then
        sent shouldBe listOf(SearchEvent.Skip(SearchSample.Cleaning.overdue.trns))
        words shouldNotContain "Confirm skipping all"
    }

    @Test
    fun `closed with ×, it skips none`() {
        // when
        onTheResults(tap("Skip all"), closeSheet())

        // then
        sent shouldBe emptyList()
        read.flatten() shouldContain "Confirm skipping all"
        words shouldNotContain "Confirm skipping all"
    }

    @Test
    fun `the keyboard is put away before it asks`() {
        // when
        onTheResults({ verify(exactly = 0) { hideKeyboard(any()) } }, tap("Skip all"))

        // then
        verify(exactly = 1) { hideKeyboard(any()) }
        words shouldContain "Confirm skipping all"
    }

    private fun onTheResults(vararg steps: () -> Unit) = tapThrough(*steps) {
        NivyPreview(timeProvider = SearchSample.November18) {
            SearchUi(uiState = SearchSample.Cleaning, focusSearch = false, onEvent = { sent += it })
        }
    }

    private companion object {
        // The file of hideKeyboard.
        const val Keyboard = "com.nivy.design.utils.KeyboardKt"
    }
}
