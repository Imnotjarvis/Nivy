package com.nivy.budgets.buckets

import com.nivy.budgets.BudgetScreenEvent
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.YearMonth

/** The buckets' sheet: what its draft works out, and what its Save sends. */
class BucketsDraftTest {
    private val asAmount = BucketsDraft(salary = 2000.0, amount = 400.0, share = null)
    private val asShare = BucketsDraft(salary = 2000.0, amount = 0.0, share = 0.2)

    @Test
    fun `set as a share, what's set aside follows the salary`() {
        asShare.setAside shouldBe 400.0
        asShare.copy(salary = 3000.0).setAside shouldBe 600.0
    }

    @Test
    fun `taken from each month's income, the salary is the month's income, and a share set aside follows it`() {
        // given a fixed salary of 2,000 kept, and 1,500 come in this month
        val fromIncome = asShare.copy(fromIncome = true, income = 1500.0)

        // then
        fromIncome.monthSalary shouldBe 1500.0
        fromIncome.setAside shouldBe 300.0
        fromIncome.shareOf(300.0) shouldBe 0.2
        fromIncome.free(bills = 560.0, investments = 300.0) shouldBe 340.0
        fromIncome.save() shouldBe BudgetScreenEvent.OnSaveBuckets(
            salary = 2000.0,
            setAside = 300.0,
            share = 0.2,
            fromIncome = true,
        )
    }

    @Test
    fun `the spending money is the salary less the other buckets`() {
        asAmount.free(bills = 560.0, investments = 300.0) shouldBe 740.0
    }

    @Test
    fun `without a salary there are no shares`() {
        asAmount.copy(salary = 0.0).shareOf(400.0) shouldBe null
        asAmount.shareOf(500.0) shouldBe 0.25
    }

    @Test
    fun `the pad takes a share in percent, kept at 100 at most`() {
        asShare.padValue shouldBe 20.0
        asShare.withPadValue(25.0).share shouldBe 0.25
        asShare.withPadValue(140.0).share shouldBe 1.0
    }

    @Test
    fun `switched, the value is carried over in the other form`() {
        asAmount.switched() shouldBe asAmount.copy(share = 0.2)
        asShare.switched() shouldBe asShare.copy(amount = 400.0, share = null)
    }

    @Test
    fun `switched to a share, it's whole percent, as the pad takes it`() {
        asAmount.copy(amount = 333.0).switched().share shouldBe 0.17
        asAmount.copy(salary = 0.0).switched().share shouldBe 0.0
    }

    @Test
    fun `Save sends an amount set aside`() {
        asAmount.copy(salary = 2500.0).withPadValue(450.0).save() shouldBe
            BudgetScreenEvent.OnSaveBuckets(salary = 2500.0, setAside = 450.0, share = null)
    }

    @Test
    fun `Save sends a share set aside, with the amount it comes to`() {
        asShare.withPadValue(30.0).save() shouldBe
            BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 600.0, share = 0.3)
    }

    @Test
    fun `the sheet writes the buckets' shares with one decimal, coming to 100_0 percent`() {
        // 560 of bills, 300 invested, 400 set aside and 740 of spending money, of 2,000
        asAmount.shareTenths(bills = 560.0, investments = 300.0) shouldBe listOf(280, 150, 200, 370)
        // a third of 1,500 each for the bills, what's set aside and the spending money: the tenth left
        // over goes to the first of them
        val thirds = BucketsDraft(salary = 1500.0, amount = 500.0, share = null)
        thirds.shareTenths(bills = 500.0, investments = 0.0) shouldBe listOf(334, 0, 333, 333)
    }

    @Test
    fun `without a salary, the sheet writes no shares`() {
        val noSalary = BucketsDraft(salary = 0.0, amount = 400.0, share = null)
        noSalary.shareTenths(bills = 560.0, investments = 300.0) shouldBe null
    }

    @Test
    fun `Save sends the month the spending money carries over from, or none with it off`() {
        asShare.copy(carrySince = YearMonth.of(2026, 6)).save() shouldBe BudgetScreenEvent.OnSaveBuckets(
            salary = 2000.0,
            setAside = 400.0,
            share = 0.2,
            carrySince = YearMonth.of(2026, 6),
        )
        asShare.save().carrySince shouldBe null
    }

    @Test
    fun `Save sends the form switched to, the value carried over`() {
        asAmount.switched().save() shouldBe
            BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = 0.2)
        asShare.switched().save() shouldBe
            BudgetScreenEvent.OnSaveBuckets(salary = 2000.0, setAside = 400.0, share = null)
    }
}
