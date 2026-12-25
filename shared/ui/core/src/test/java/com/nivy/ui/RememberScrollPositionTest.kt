package com.nivy.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

class RememberScrollPositionTest {
    // Screens as the back stack holds them: a data class, as theirs are.
    private data class Page(val name: String)

    private val food = Page("Food")

    @Test
    fun `a screen opened anew starts at its top`() {
        show(food) { it.requestScrollToItem(index = 5) }

        show(Page("Transport")) { it.firstVisibleItemIndex shouldBe 0 }
        // The same page opened again: a new screen, equal to the first.
        show(food.copy()) { it.firstVisibleItemIndex shouldBe 0 }
    }

    @Test
    fun `a screen gone back to is where it was left`() {
        show(food) { it.requestScrollToItem(index = 5) }

        // Uncovered by going back to it: the same screen, from the back stack.
        show(food) { it.firstVisibleItemIndex shouldBe 5 }
    }

    @Test
    fun `a page covered by one opened from it is where it was left`() {
        var covered = false
        showPage(covered = { covered }) {
            it.scrolledTo(300)
            covered = true
        }

        showPage(covered = { false }) { it.value shouldBe 300 }
        // Left for good that time, it starts at its top.
        showPage(covered = { false }) { it.value shouldBe 0 }
    }

    @Test
    fun `a list covered by a page opened from it is where it was left`() {
        var covered = false
        showList(covered = { covered }) {
            it.requestScrollToItem(index = 5, scrollOffset = 40)
            covered = true
        }

        showList(covered = { false }) {
            it.firstVisibleItemIndex shouldBe 5
            it.firstVisibleItemScrollOffset shouldBe 40
        }
        // Left for good that time, it starts at its top.
        showList(covered = { false }) { it.firstVisibleItemIndex shouldBe 0 }
    }

    // Shows [screen]'s list while [block] runs, then leaves it.
    private fun show(screen: Page, block: (LazyListState) -> Unit) =
        shown({ rememberScrollPositionListState(key = "page_list", screen = screen) }, block)

    // Shows a page that isn't a list while [block] runs, then leaves it.
    private fun showPage(covered: () -> Boolean, block: (ScrollState) -> Unit) =
        shown({ rememberPageScrollState(key = "page", covered = covered) }, block)

    // Shows a list whose screen is always the same object while [block] runs, then leaves it.
    private fun showList(covered: () -> Boolean, block: (LazyListState) -> Unit) =
        shown({ rememberPageListState(key = "list", covered = covered) }, block)

    // Without a layout there's nothing to scroll: a scroll as far as asked.
    private fun ScrollState.scrolledTo(value: Int) = Snapshot.withMutableSnapshot { dispatchRawDelta(value.toFloat()) }

    private fun <T : Any> shown(state: @Composable () -> T, block: (T) -> Unit) {
        val recomposer = Recomposer(EmptyCoroutineContext)
        val composition = Composition(NoNodes, recomposer)
        lateinit var remembered: T
        composition.setContent { remembered = state() }
        try {
            block(remembered)
        } finally {
            composition.dispose()
            recomposer.cancel()
        }
    }

    // The list's state alone is composed: no layout nodes.
    private object NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
