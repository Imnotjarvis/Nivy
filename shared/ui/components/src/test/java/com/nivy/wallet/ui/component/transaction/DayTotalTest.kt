package com.nivy.wallet.ui.component.transaction

import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * A day's header shows what the day came to, what came in less what went out; a day where nothing
 * came in or went out, only transfers or rows left out of the statistics, shows none.
 */
class DayTotalTest {
    @Test
    fun `a day where nothing came in or went out shows no total`() {
        // given
        val income = 0.0
        val expenses = 0.0

        // when
        val total = dayTotal(income = income, expenses = expenses)

        // then
        total shouldBe null
    }

    @Test
    fun `a day with income or expenses shows what came in less what went out`() {
        // given
        val days = listOf(1_800.0 to 12.5, 0.0 to 42.5, 60.0 to 0.0)

        // when
        val totals = days.map { (income, expenses) -> dayTotal(income = income, expenses = expenses) }

        // then
        totals shouldBe listOf(1_787.5, -42.5, 60.0)
    }

    @Test
    fun `a day whose income and expenses cancel out shows its total of 0`() {
        // given
        val income = 45.0
        val expenses = 45.0

        // when
        val total = dayTotal(income = income, expenses = expenses)

        // then
        total shouldBe 0.0
    }
}
