package com.nivy.wallet.utils

import io.kotest.matchers.shouldBe
import org.junit.Test

class BalancePrefixTest {
    @Test
    fun `a total with more income than expenses takes a plus, whether or not it has expenses`() {
        // when
        val mixed = balancePrefix(income = 3_045.0, expenses = 920.0)
        val incomeOnly = balancePrefix(income = 5_000.0, expenses = 0.0)

        // then
        mixed shouldBe "+"
        incomeOnly shouldBe "+"
    }

    @Test
    fun `a total below zero takes no plus, its amount has its own minus`() {
        // when
        val mixed = balancePrefix(income = 400.0, expenses = 750.0)
        val expensesOnly = balancePrefix(income = 0.0, expenses = 750.0)

        // then
        mixed shouldBe null
        expensesOnly shouldBe null
    }

    @Test
    fun `a total of zero takes no sign`() {
        // when
        val even = balancePrefix(income = 340.0, expenses = 340.0)
        val nothing = balancePrefix(income = 0.0, expenses = 0.0)

        // then
        even shouldBe null
        nothing shouldBe null
    }
}
