package com.nivy.transactions

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A category's dialog on its own page, opened with Edit. */
class CategoryDialogTest : PageTapTest() {
    private val state = PageSample.State.copy(
        content = PageSample.Content.copy(account = null, category = previewCategory("Food")),
    )
    private val saved = mutableListOf<String>()
    private val lock = TestLock()

    @Test
    fun `half changed as the app locks, it's there once it's unlocked, and is saved as typed`() {
        // when
        onPage(tap("Edit"), type("Eating out", field = 0), *lock.steps, tap("Save"))

        // then
        saved shouldBe listOf("Eating out")
    }

    @Test
    fun `closed after the unlock, it's opened again on what the category has`() {
        // when
        onPage(tap("Edit"), type("Eating out", field = 0), *lock.steps, closeSheet(), tap("Edit"))

        // then
        words shouldContain "Edit category"
        words shouldNotContain "Eating out"
    }

    @Test
    fun `closed before the app locks, it stays closed`() {
        // when
        onPage(tap("Edit"), closeSheet(), *lock.steps)

        // then
        words shouldContain "Coffee"
        words shouldNotContain "Edit category"
    }

    private fun onPage(vararg steps: () -> Unit) = tapThrough(*steps) {
        lock.Under {
            NivyPreview(timeProvider = PageSample.Today24) {
                BoxWithConstraints {
                    SamplePage(state) { event ->
                        if (event is TransactionsEvent.EditCategory) saved += event.updatedCategory.name.value
                    }
                }
            }
        }
    }
}
