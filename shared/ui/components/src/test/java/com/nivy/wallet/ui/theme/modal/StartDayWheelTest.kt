package com.nivy.wallet.ui.theme.modal

import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * The start day of the month's dialog: what the day picked means, which the line under its wheel says,
 * and the day the wheel stops on as it's scrolled.
 */
class StartDayWheelTest {
    @Test
    fun `on the 1st, months are calendar months`() {
        startDayMeaning(1) shouldBe StartDayMeaning.CalendarMonths
    }

    @Test
    fun `from the 2nd to the 28th, months run from that day to the one before`() {
        startDayMeaning(2) shouldBe StartDayMeaning.FromTo("2nd", "1st")
        startDayMeaning(3) shouldBe StartDayMeaning.FromTo("3rd", "2nd")
        startDayMeaning(11) shouldBe StartDayMeaning.FromTo("11th", "10th")
        startDayMeaning(12) shouldBe StartDayMeaning.FromTo("12th", "11th")
        startDayMeaning(13) shouldBe StartDayMeaning.FromTo("13th", "12th")
        startDayMeaning(21) shouldBe StartDayMeaning.FromTo("21st", "20th")
        startDayMeaning(22) shouldBe StartDayMeaning.FromTo("22nd", "21st")
        startDayMeaning(23) shouldBe StartDayMeaning.FromTo("23rd", "22nd")
        startDayMeaning(25) shouldBe StartDayMeaning.FromTo("25th", "24th")
        startDayMeaning(28) shouldBe StartDayMeaning.FromTo("28th", "27th")
    }

    @Test
    fun `from the 29th, a shorter month starts on its last day`() {
        startDayMeaning(29) shouldBe StartDayMeaning.FromOrLastDay("29th")
        startDayMeaning(31) shouldBe StartDayMeaning.FromOrLastDay("31st")
    }

    @Test
    fun `the wheel stops on the day nearest the middle`() {
        // given rows 100 px tall, the 1st in the middle at rest
        wheelDay(firstIndex = 0, offset = 0, row = 100) shouldBe 1
        wheelDay(firstIndex = 24, offset = 0, row = 100) shouldBe 25

        // then: past half a row, the next day
        wheelDay(firstIndex = 24, offset = 49, row = 100) shouldBe 25
        wheelDay(firstIndex = 24, offset = 50, row = 100) shouldBe 26
    }

    @Test
    fun `the wheel's day stays from the 1st to the 31st`() {
        wheelDay(firstIndex = 30, offset = 90, row = 100) shouldBe 31
        wheelDay(firstIndex = 0, offset = 0, row = 0) shouldBe 1
    }
}
