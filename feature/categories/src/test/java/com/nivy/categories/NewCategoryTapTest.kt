package com.nivy.categories

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A category added from the Categories page, which its view model holds the dialog of. */
class NewCategoryTapTest : PageTapTest() {
    private var state by mutableStateOf(
        CategoriesScreenState(compactCategoriesModeEnabled = false, showCategorySearchBar = false)
    )
    private val added = mutableListOf<String>()
    private val lock = TestLock()

    @Test
    fun `half filled in as the app locks, it's there once it's unlocked, and the next one starts empty`() {
        // when
        tapThrough(
            tap("Add category"),
            type("Groceries", field = 0),
            *lock.steps,
            tap("Add"),
            tap("Add category"),
            type("Pets", field = 0),
            tap("Add"),
        ) {
            lock.Under { NivyPreview { UI(state = state, onEvent = ::onEvent) } }
        }

        // then
        added shouldBe listOf("Groceries", "Pets")
    }

    // What the view model makes of an event, for the page to show it.
    private fun onEvent(event: CategoriesScreenEvent) {
        when (event) {
            is CategoriesScreenEvent.OnCategoryModalVisible ->
                state = state.copy(categoryModalData = event.categoryModalData)
            is CategoriesScreenEvent.OnCreateCategory -> added += event.createCategoryData.name
            else -> Unit
        }
    }
}
