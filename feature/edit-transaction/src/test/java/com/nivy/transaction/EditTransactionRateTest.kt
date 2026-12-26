package com.nivy.transaction

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.transaction.EditTransactionViewEvent.OnAmountChanged
import com.nivy.transaction.EditTransactionViewEvent.UpdateExchangeRate
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test
import java.util.Locale

/** A transfer's exchange rate, typed on a keypad of its own, as on the Exchange rates page. */
class EditTransactionRateTest : EditorTapTest() {
    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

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
    fun `with a decimal comma on a phone in English, it's kept as it opened, summed and typed as it reads`() {
        // given
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA

        // when
        var opened = emptyList<String>()
        open(HolidayMoney, tap("Rate"), { opened = words }, tap("Enter"))
        open(HolidayMoney, tap("Rate"), *keys("×2"), tap("Enter"))
        open(HolidayMoney, tap("Rate"), *keys("1234,0853"), tap("Enter"))

        // then
        opened shouldContain "1,08 USD"
        events shouldBe listOf(1.08, 2.16, 1_234.0853).map { UpdateExchangeRate(it) }
    }

    @Test
    fun `with a decimal point on a phone in Italian too`() {
        // given
        Locale.setDefault(Locale.ITALY)
        AppNumberFormat.chosen = NumberDisplayFormat.POINT

        // when
        open(HolidayMoney, tap("Rate"), tap("Enter"))
        open(HolidayMoney, tap("Rate"), *keys("×2"), tap("Enter"))
        open(HolidayMoney, tap("Rate"), *keys("1234.0853"), tap("Enter"))

        // then
        events shouldBe listOf(1.08, 2.16, 1_234.0853).map { UpdateExchangeRate(it) }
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
