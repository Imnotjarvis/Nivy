package com.nivy.wallet.ui.component

import com.nivy.ui.R
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.Test

class LeftOutLinesTest {
    private val leftOut =
        LeftOut(spending = 10_000.0, bills = 300.0, income = 2_000.0, invested = 500.0, withdrawn = 80.0)

    @Test
    fun `nothing left out says nothing`() {
        LeftOut().lines(spending = true, income = true, bills = true, invested = true, withdrawn = true).shouldBeEmpty()
    }

    @Test
    fun `only what's asked for is said, in the order spending, income, bills, invested, withdrawn`() {
        leftOut.lines(spending = true) shouldBe listOf(LeftOutLine(R.string.left_out_amount, 10_000.0))
        leftOut.lines(withdrawn = true, invested = true, bills = true, income = true) shouldBe listOf(
            LeftOutLine(R.string.left_out_income_amount, 2_000.0),
            LeftOutLine(R.string.left_out_bills_amount, 300.0),
            LeftOutLine(R.string.left_out_invested_amount, 500.0),
            LeftOutLine(R.string.left_out_withdrawn_amount, 80.0),
        )
        leftOut.lines(spending = true, income = true) shouldBe listOf(
            LeftOutLine(R.string.left_out_amount, 10_000.0),
            LeftOutLine(R.string.left_out_income_amount, 2_000.0),
        )
    }

    @Test
    fun `the income left out is income, and every other line spending`() {
        leftOut.lines(spending = true, income = true, bills = true, invested = true, withdrawn = true)
            .map { it.kind } shouldBe listOf(
            AmountKind.Spending,
            AmountKind.Income,
            AmountKind.Spending,
            AmountKind.Spending,
            AmountKind.Spending,
        )
    }

    @Test
    fun `an amount of zero isn't said, the others are`() {
        LeftOut(spending = 0.0, income = 2_000.0).lines(spending = true, income = true, invested = true) shouldBe
            listOf(LeftOutLine(R.string.left_out_income_amount, 2_000.0))
    }

    @Test
    fun `an amount under a cent, as a sum's rounding leaves, isn't said`() {
        LeftOut(spending = 0.004).lines(spending = true).shouldBeEmpty()
    }
}
