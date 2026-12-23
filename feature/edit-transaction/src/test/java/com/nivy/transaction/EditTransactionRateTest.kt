package com.nivy.transaction

import com.nivy.transaction.EditTransactionViewEvent.OnAmountChanged
import com.nivy.transaction.EditTransactionViewEvent.UpdateExchangeRate
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A transfer's exchange rate, typed on a keypad of its own, as on the Exchange rates page. */
class EditTransactionRateTest : EditorTapTest() {
    @Test
    fun `its row opens the rate's keypad, which says what the rate is and takes another`() {
        // when
        var opened = emptyList<String>()
        open(HolidayMoney, tap("Rate"), { opened = words }, *keys("1.0853"), tap("Enter"))

        // then
        opened shouldContainAll listOf("Exchange rate", "What 1\u00A0EUR buys", "1.08 USD")
        events shouldBe listOf(UpdateExchangeRate(1.0853))
        words shouldNotContain "Exchange rate"
    }

    @Test
    fun `it always offers the way back to the market rate, one tap away`() {
        // when
        open(HolidayMoney, tap("Rate"), tap("Back to the market rate"))

        // then
        events shouldBe listOf(UpdateExchangeRate(null))
        words shouldNotContain "Exchange rate"
    }

    @Test
    fun `an amount being typed is taken before it opens`() {
        // when
        open(HolidayMoney, tap("100.00 EUR"), *keys("50"), tap("Rate"))

        // then
        events shouldBe listOf(OnAmountChanged(50.0))
        words shouldContainAll listOf("50.00 EUR", "Exchange rate")
    }
}
