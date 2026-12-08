package com.nivy.balance.detail

import com.nivy.balance.BalanceSample
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDate

/** What Day by day reads at a point held, on the sample: November 2026 seen on the 9th. */
class DayReadingTest {
    private val detail = checkNotNull(BalanceSample.State.detail)

    @Test
    fun `up to today, the balance as it was`() {
        val reading = detail.reading(4)
        reading.point shouldBe LocalDate.of(2026, 11, 5)
        reading.balance shouldBe (8_253.95 plusOrMinus 0.005)
        reading.planned shouldBe false
        detail.reading(8) shouldBe DayReading(LocalDate.of(2026, 11, 9), detail.balances[8], planned = false)
    }

    @Test
    fun `after today, the balance as planned`() {
        val reading = detail.reading(17)
        reading.point shouldBe LocalDate.of(2026, 11, 18)
        reading.balance shouldBe (7_914.0 plusOrMinus 0.005)
        reading.planned shouldBe true
        detail.reading(9).planned shouldBe true
    }
}
