package com.nivy.budgets.page

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.ui.testing.FingerTest
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The slice picked on a budget's donut. */
class OneBudgetPickTest : FingerTest() {
    @Test
    fun `a slice picked shows until another month's donut comes`() {
        // given
        val october = loadedPage(period = month(10))
        var shown by mutableStateOf(loadedPage())
        lateinit var picked: List<Boolean>

        // when: on the largest slice, right of the hole; then October is picked, and its content comes
        touches({ OnNovember12 { UI(state = shown) } }) {
            touch(listOf(part("pie_chart").at(across = 0.85f)))
            rest()
            val before = showsAll()
            shown = october
            rest()
            picked = listOf(before, showsAll())
        }

        // then
        picked shouldBe listOf(true, false)
    }

    // Whether "Show all" is on the page, as it is while a slice is picked.
    private fun showsAll(): Boolean = runCatching { part("Show all") }.isSuccess
}
