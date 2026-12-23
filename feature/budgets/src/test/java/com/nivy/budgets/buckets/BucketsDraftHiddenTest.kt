package com.nivy.budgets.buckets

import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the buckets' sheet writes of the salary and of what's set aside while the app hides its amounts. */
class BucketsDraftHiddenTest {
    private val phoneLanguage = Locale.getDefault()

    private val asAmount = BucketsDraft(salary = 2000.0, amount = 400.0, share = null, income = 1500.0)
    private val asShare = BucketsDraft(salary = 2000.0, amount = 400.0, share = 0.2, income = 1500.0)

    @Before
    fun hideAmounts() {
        Locale.setDefault(Locale.US)
        AmountPrivacy.hidden = true
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `with the amounts shown, both are written as they are`() {
        AmountPrivacy.hidden = false

        asAmount.written() shouldBe ("2,000.00 EUR" to "400.00 EUR")
        asShare.written() shouldBe ("2,000.00 EUR" to "400.00 EUR")
        asShare.copy(fromIncome = true).written() shouldBe ("1,500.00 EUR" to "300.00 EUR")
    }

    @Test
    fun `a salary is hidden until another is typed`() {
        asAmount.written() shouldBe ("**** EUR" to "**** EUR")
        asAmount.copy(salary = 2500.0).written(untyped = asAmount) shouldBe ("2,500.00 EUR" to "**** EUR")
        // Typed back as it was, it's hidden again.
        asAmount.copy(salary = 2500.0).copy(salary = 2000.0).written(untyped = asAmount) shouldBe
            ("**** EUR" to "**** EUR")
    }

    @Test
    fun `an amount set aside is hidden until another is typed`() {
        asAmount.withPadValue(450.0).written(untyped = asAmount) shouldBe ("**** EUR" to "450.00 EUR")
    }

    @Test
    fun `a share of a hidden salary comes to a hidden amount, also the share typed`() {
        asShare.withPadValue(25.0).written(untyped = asShare) shouldBe ("**** EUR" to "**** EUR")
        // Of a salary typed, it's worked out from what's in sight.
        asShare.copy(salary = 3000.0).written(untyped = asShare) shouldBe ("3,000.00 EUR" to "600.00 EUR")
    }

    @Test
    fun `the month's income is never typed, so it's always hidden, and so is a share of it`() {
        asAmount.copy(fromIncome = true).written(untyped = asAmount) shouldBe ("**** EUR" to "**** EUR")
        asShare.copy(fromIncome = true).withPadValue(30.0).written(untyped = asShare) shouldBe
            ("**** EUR" to "**** EUR")
    }

    @Test
    fun `with nothing saved yet, both read 0`() {
        val anew = BucketsDraft(salary = 0.0, amount = 0.0, share = null)

        anew.written() shouldBe ("0.00 EUR" to "0.00 EUR")
    }

    // The salary and what's set aside, as the sheet writes them once opened on [untyped].
    private fun BucketsDraft.written(untyped: BucketsDraft = this) =
        salaryText(untyped, "EUR") to setAsideText(untyped, "EUR")
}
