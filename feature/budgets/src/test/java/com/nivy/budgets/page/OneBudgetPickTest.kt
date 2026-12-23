package com.nivy.budgets.page

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The slice picked on a budget's donut. */
class OneBudgetPickTest : FingerTest() {
    @Test
    fun `a slice picked shows until another month's donut comes`() {
        // when
        val picked = pickThenShow(loadedPage(period = month(10)))

        // then
        picked shouldBe listOf(true, false)
    }

    @Test
    fun `a slice picked is let go of as the month splits by account`() {
        // given
        val byCategory = loadedPage(PaidFromTwo)

        // when
        val picked = pickThenShow(loadedPage(PaidFromTwo, breakdown = Breakdown.Accounts), from = byCategory)

        // then
        picked shouldBe listOf(true, false)
    }

    // Whether a slice is picked, after a tap on the largest one of [from], right of the hole, and then as
    // [next] takes its place.
    private fun pickThenShow(next: BudgetPageState, from: BudgetPageState = loadedPage()): List<Boolean> {
        var shown by mutableStateOf(from)
        val picked = mutableListOf<Boolean>()
        touches({ OnNovember12 { UI(state = shown) } }) {
            touch(listOf(part("pie_chart").at(across = 0.85f)))
            rest()
            picked += showsAll()
            shown = next
            rest()
            picked += showsAll()
        }
        return picked
    }

    // Whether "Show all" is on the page, as it is while a slice is picked.
    private fun showsAll(): Boolean = runCatching { part("Show all") }.isSuccess
}
