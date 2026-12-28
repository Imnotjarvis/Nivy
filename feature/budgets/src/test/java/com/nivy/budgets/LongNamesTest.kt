package com.nivy.budgets

import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.ui.testing.LaidOutTest
import io.kotest.matchers.collections.shouldNotContain
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** Budgets with names as long as people give, on a narrow phone and in larger text: none is cut. */
class LongNamesTest : LaidOutTest() {
    @Test
    fun `a bill still due and its account are whole`() {
        // given
        val bill = SampleSplit.bills.due.first().copy(title = LongTitle, account = LongAccount)
        val split = SampleSplit.copy(bills = SampleSplit.bills.copy(due = persistentListOf(bill)))

        // then
        whole(SampleBudgetState.copy(split = split), LongTitle, LongAccount)
    }

    @Test
    fun `a budget's name is whole over a range too`() {
        // given
        val spent = SampleRange.budgets.first()
        val budget = spent.budget.copy(name = NotBlankTrimmedString.unsafe(LongTitle))
        val range = SampleRange.copy(budgets = persistentListOf(spent.copy(budget = budget)))

        // then
        whole(SampleRangeState.copy(range = range), LongTitle)
    }

    private fun whole(state: BudgetScreenState, vararg names: String) = listOf(1f, 1.3f).forEach { textSize ->
        draw(width = 360, textSize) { BudgetScreenUiTest(isDark = false, state = state) }
        names.forEach { name ->
            level(name) // on the page, once
            cut() shouldNotContain name
        }
    }

    private companion object {
        const val LongTitle = "Home and car insurance"
        const val LongAccount = "Savings for the new house"
    }
}
