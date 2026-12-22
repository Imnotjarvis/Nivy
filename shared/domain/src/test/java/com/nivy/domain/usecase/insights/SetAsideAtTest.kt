package com.nivy.domain.usecase.insights

import io.kotest.matchers.shouldBe
import org.junit.Test

class SetAsideAtTest {
    @Test
    fun `each amount is to the cent, worked out from the cents of the one before`() {
        // when: 12.5% of a salary of 2,345.64, with 900.00 of bills, 100.00 moved to investments and
        // 520.55 spent
        val at = setAsideAt(
            salary = 2_345.64,
            bills = 900.0,
            investments = 100.0,
            spent = 520.55,
            over = 0.0,
            share = 0.125,
        )

        // then: by hand, 12.5% of 2,345.64 is 293.205, 293.21 to the cent; 2,345.64 less 900.00, 100.00
        // and 293.21 is 1,052.43, where 293.205 would leave 1,052.44; and that less 520.55 is 531.88
        at shouldBe ShareSetAside(setAside = 293.21, spendingMoney = 1_052.43, left = 531.88)
    }

    @Test
    fun `nothing set aside leaves the salary less bills and investments, and more spent stays below zero`() {
        // when
        val at = setAsideAt(
            salary = 2_400.0,
            bills = 900.0,
            investments = 100.0,
            spent = 1_500.0,
            over = 0.0,
            share = 0.0,
        )

        // then: by hand, 2,400.00 less 900.00 and 100.00 is 1,400.00, 100.00 less than the 1,500.00 spent
        at shouldBe ShareSetAside(setAside = 0.0, spendingMoney = 1_400.0, left = -100.0)
    }
}
