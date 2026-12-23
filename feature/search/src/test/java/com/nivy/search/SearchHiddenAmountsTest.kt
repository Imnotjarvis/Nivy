package com.nivy.search

import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Search's results with their amounts hidden: none can be read in their totals or their rows. */
class SearchHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read in the results or their totals`() {
        listOf(SearchSample.Salary, SearchSample.Restaurant).forEach { results ->
            // when
            val left = amountsLeftOn {
                NivyPreview(timeProvider = SearchSample.November18) {
                    SearchUi(uiState = results, focusSearch = false, onEvent = {})
                }
            }

            // then
            left shouldBe emptySet()
            said shouldContain "**** EUR"
        }
    }
}
