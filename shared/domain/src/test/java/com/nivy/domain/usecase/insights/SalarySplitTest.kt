package com.nivy.domain.usecase.insights

import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth

class SalarySplitTest {
    // A salary of 2,400.00 with 900.00 of bills and 100.00 moved to investments, 10% set aside, and
    // 520.00 spent of the spending money with 14 days of the month left.
    private val split = SalarySplit(
        month = "December",
        salary = 2_400.0,
        bills = 900.0,
        setAside = 240.0,
        investments = 100.0,
        spendingMoney = 1_160.0,
        spent = 520.0,
        chargedLater = 0.0,
        over = null,
        left = 640.0,
        daysLeft = 14,
        leftADay = 45.71,
    )

    @Test
    fun `a share set aside leaves the salary less bills, investments and it, less what's spent`() {
        // when
        val atTen = split.atSetAsideShare(0.1)
        val atQuarter = split.atSetAsideShare(0.25)

        // then: by hand, 2,400.00 less 900.00 and 100.00 is 1,400.00 before setting anything aside
        atTen.setAside shouldBe 240.0
        atTen.spendingMoney shouldBe 1_160.0
        atTen.left shouldBe 640.0
        atTen.leftADay shouldBe 45.71
        atQuarter shouldBe SalarySplit(
            month = "December",
            salary = 2_400.0,
            bills = 900.0,
            setAside = 600.0,
            investments = 100.0,
            spendingMoney = 800.0,
            spent = 520.0,
            chargedLater = 0.0,
            over = null,
            left = 280.0,
            daysLeft = 14,
            leftADay = 20.0,
        )
    }

    @Test
    fun `more spent than a share set aside leaves stays below zero, a day too`() {
        // when
        val atForty = split.atSetAsideShare(0.4)

        // then: by hand, 1,400.00 less 960.00 is 440.00, 80.00 less than the 520.00 spent, 5.71 a day
        atForty shouldBe SalarySplit(
            month = "December",
            salary = 2_400.0,
            bills = 900.0,
            setAside = 960.0,
            investments = 100.0,
            spendingMoney = 440.0,
            spent = 520.0,
            chargedLater = 0.0,
            over = null,
            left = -80.0,
            daysLeft = 14,
            leftADay = -5.71,
        )
    }

    @Test
    fun `what earlier months went over takes from what's left at any share`() {
        // given: 100.00 over in November, which takes the 640.00 left to 540.00
        val november = YearMonth.of(2026, 11)
        val over = MonthsOver(amount = 100.0, first = november, last = november, name = "November")
        val afterNovember = split.copy(over = over, left = 540.0, leftADay = 38.57)

        // when
        val atForty = afterNovember.atSetAsideShare(0.4)

        // then: by hand, 440.00 less the 520.00 spent and those 100.00, 12.86 a day
        atForty.spendingMoney shouldBe 440.0
        atForty.over shouldBe over
        atForty.left shouldBe -180.0
        atForty.leftADay shouldBe -12.86
    }

    @Test
    fun `on the month's last day nothing is left a day`() {
        // given
        val lastDay = split.copy(daysLeft = 0, leftADay = null)

        // when
        val atQuarter = lastDay.atSetAsideShare(0.25)

        // then
        atQuarter.setAside shouldBe 600.0
        atQuarter.spendingMoney shouldBe 800.0
        atQuarter.left shouldBe 280.0
        atQuarter.daysLeft shouldBe 0
        atQuarter.leftADay shouldBe null
    }
}
