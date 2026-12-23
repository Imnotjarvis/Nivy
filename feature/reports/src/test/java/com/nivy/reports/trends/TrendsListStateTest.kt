package com.nivy.reports.trends

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import io.kotest.matchers.shouldBe
import org.junit.Test
import kotlin.coroutines.EmptyCoroutineContext

/** Where Trends starts: where it was left as a page opened from it covered it, or its top. */
class TrendsListStateTest {
    @Test
    fun `covered by a page opened from it, it's where it was left`() {
        // given
        var covered = false
        show(covered = { covered }) {
            it.requestScrollToItem(index = 5, scrollOffset = 120)
            covered = true
        }

        // then
        show(covered = { false }) { it.place shouldBe (5 to 120) }
    }

    @Test
    fun `left for another tab, it starts at its top`() {
        // given: back from a page, then left
        show(covered = { true }) { it.requestScrollToItem(index = 5, scrollOffset = 120) }
        show(covered = { false }) { it.place shouldBe (5 to 120) }

        // then
        show(covered = { false }) { it.place shouldBe (0 to 0) }
    }

    private val LazyListState.place get() = firstVisibleItemIndex to firstVisibleItemScrollOffset

    // Shows Trends while [block] runs, then leaves it: its list's state alone, without a layout.
    private fun show(covered: () -> Boolean, block: (LazyListState) -> Unit) {
        val recomposer = Recomposer(EmptyCoroutineContext)
        val composition = Composition(NoNodes, recomposer)
        lateinit var state: LazyListState
        composition.setContent { state = rememberTrendsListState(covered) }
        try {
            block(state)
        } finally {
            composition.dispose()
            recomposer.cancel()
        }
    }

    private object NoNodes : AbstractApplier<Unit>(Unit) {
        override fun insertTopDown(index: Int, instance: Unit) = Unit
        override fun insertBottomUp(index: Int, instance: Unit) = Unit
        override fun remove(index: Int, count: Int) = Unit
        override fun move(from: Int, to: Int, count: Int) = Unit
        override fun onClear() = Unit
    }
}
