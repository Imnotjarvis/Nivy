package com.nivy.piechart

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.nivy.base.model.TransactionType
import com.nivy.navigation.PieChartStatisticScreen
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** Income opened after expenses, and the other way round, while what it shows is on its way. */
class PieChartWaitingTest : PageTapTest() {
    private val expenses = PieChartStatisticScreen(type = TransactionType.EXPENSE)
    private val income = PieChartStatisticScreen(type = TransactionType.INCOME)

    @Test
    fun `income opened after expenses says nothing of theirs, nor that there's none`() {
        // given: a month with nothing spent, then one with something
        listOf(PieChartSample.NothingSpent, PieChartSample.State).forEach { left ->
            var state by mutableStateOf(left.copy(contentScreen = expenses).on(income))
            read.clear()

            // when
            tapThrough({ state = PieChartSample.Income.copy(contentScreen = income).on(income) }) {
                NivyPreview(timeProvider = PieChartSample.November9) { UI(state = state) }
            }

            // then
            words shouldContain "Salary"
            read.flatten().run {
                shouldContain("Income")
                shouldNotContain("Expenses")
                shouldNotContain("No expenses")
                shouldNotContain("No income")
                shouldNotContain("Groceries")
            }
        }
    }

    @Test
    fun `back on expenses after others, they're where they were left once they're there`() {
        // given: scrolled into the panel, on a phone it doesn't fit
        val left = LazyListState(firstVisibleItemIndex = 4, firstVisibleItemScrollOffset = 60)
        var state by mutableStateOf(PieChartSample.Income.copy(contentScreen = income).on(expenses))

        // when
        tapThrough(
            { state = PieChartSample.State.copy(contentScreen = expenses).on(expenses) },
            phone = phoneAt2x(width = 720, height = 640),
        ) {
            NivyPreview(timeProvider = PieChartSample.November9) { UI(state = state, lazyState = left) }
        }

        // then
        words shouldContain "Groceries"
        left.firstVisibleItemIndex shouldBe 4
        left.firstVisibleItemScrollOffset shouldBe 60
    }
}
