package com.nivy.budgets.buckets

import com.nivy.base.model.AmountGroup
import com.nivy.data.preferences.BucketsSettings
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** What the buckets' sheet writes of the salary and of what's set aside while the app hides its amounts. */
class BucketsDraftHiddenTest {
    private val phoneLanguage = Locale.getDefault()

    private val asAmount = BucketsDraft(BucketsSettings(salary = 2000.0, setAside = 400.0), income = 1500.0)
    private val asShare = asAmount.change { copy(share = 0.2) }

    @Before
    fun hideAmounts() {
        Locale.setDefault(Locale.US)
        hide(AmountGroup.All)
    }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `with the amounts shown, both are written as they are`() {
        AmountPrivacy.hidden = false

        asAmount.written() shouldBe ("2,000.00 EUR" to "400.00 EUR")
        asShare.written() shouldBe ("2,000.00 EUR" to "400.00 EUR")
        asShare.change { copy(fromIncome = true) }.written() shouldBe ("1,500.00 EUR" to "300.00 EUR")
    }

    @Test
    fun `a salary is hidden until another is typed`() {
        asAmount.written() shouldBe ("**** EUR" to "**** EUR")
        asAmount.change { copy(salary = 2500.0) }.written(untyped = asAmount) shouldBe ("2,500.00 EUR" to "**** EUR")
        // Typed back as it was, it's hidden again.
        asAmount.change { copy(salary = 2500.0) }.change { copy(salary = 2000.0) }.written(untyped = asAmount) shouldBe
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
        asShare.change { copy(salary = 3000.0) }.written(untyped = asShare) shouldBe ("3,000.00 EUR" to "600.00 EUR")
    }

    @Test
    fun `the month's income is never typed, so it's always hidden, and so is a share of it`() {
        asAmount.change { copy(fromIncome = true) }.written(untyped = asAmount) shouldBe ("**** EUR" to "**** EUR")
        asShare.change { copy(fromIncome = true) }.withPadValue(30.0).written(untyped = asShare) shouldBe
            ("**** EUR" to "**** EUR")
    }

    @Test
    fun `with nothing saved yet, both read 0`() {
        val anew = BucketsDraft(BucketsSettings())

        anew.written() shouldBe ("0.00 EUR" to "0.00 EUR")
    }

    @Test
    fun `the salary hides with the income, and what's set aside with either`() {
        hide(setOf(AmountGroup.BALANCES))
        asAmount.written() shouldBe ("2,000.00 EUR" to "400.00 EUR")
        asShare.change { copy(fromIncome = true) }.written() shouldBe ("1,500.00 EUR" to "300.00 EUR")

        listOf(setOf(AmountGroup.INCOME), setOf(AmountGroup.BALANCES, AmountGroup.INCOME)).forEach { groups ->
            hide(groups)
            asAmount.written() shouldBe ("**** EUR" to "**** EUR")
            asShare.change { copy(fromIncome = true) }.written() shouldBe ("**** EUR" to "**** EUR")
        }

        hide(setOf(AmountGroup.SPENDING))
        asAmount.written() shouldBe ("2,000.00 EUR" to "**** EUR")
        asShare.written() shouldBe ("2,000.00 EUR" to "**** EUR")
    }

    @Test
    fun `the share saved hides while only some are hidden, and one typed shows`() {
        asShare.hidesShare(untyped = asShare) shouldBe false

        hide(setOf(AmountGroup.BALANCES))
        asShare.hidesShare(untyped = asShare) shouldBe false

        hide(setOf(AmountGroup.SPENDING))
        asShare.hidesShare(untyped = asShare) shouldBe true
        asShare.withPadValue(25.0).hidesShare(untyped = asShare) shouldBe false
        // 25% of a salary in sight.
        asShare.withPadValue(25.0).written(untyped = asShare) shouldBe ("2,000.00 EUR" to "500.00 EUR")
    }

    @Test
    fun `the shares of the salary hide once an amount typed shows beside those hidden`() {
        asAmount.hidesShares(untyped = asAmount, "EUR") shouldBe false
        // 450.00 at 22.5% is a salary of 2,000.00, and 3,000.00 at 18.7% bills of 560.00.
        asAmount.withPadValue(450.0).hidesShares(untyped = asAmount, "EUR") shouldBe true
        asAmount.change { copy(salary = 3000.0) }.hidesShares(untyped = asAmount, "EUR") shouldBe true
        // A share typed comes to a hidden amount, and nothing at 0.0% tells nothing.
        asShare.withPadValue(25.0).hidesShares(untyped = asShare, "EUR") shouldBe false
        asAmount.withPadValue(0.0).hidesShares(untyped = asAmount, "EUR") shouldBe false

        AmountPrivacy.hidden = false
        asAmount.withPadValue(450.0).hidesShares(untyped = asAmount, "EUR") shouldBe false
    }

    @Test
    fun `the shares of the salary hide while it or the spending is hidden alone, not with the balances`() {
        hide(setOf(AmountGroup.BALANCES))
        asAmount.hidesShares(untyped = asAmount, "EUR") shouldBe false

        listOf(AmountGroup.INCOME, AmountGroup.SPENDING).forEach { group ->
            hide(setOf(group))
            asAmount.hidesShares(untyped = asAmount, "EUR") shouldBe true
        }
    }

    @Test
    fun `what's set aside stays hidden in the form it's switched to, and one typed shows in it`() {
        hide(setOf(AmountGroup.SPENDING))

        asShare.switchedAndWritten() shouldBe ("2,000.00 EUR" to "**** EUR")
        asAmount.switched().hidesShare(asAmount.untypedOnceSwitched(asAmount, "EUR")) shouldBe true
        asAmount.withPadValue(500.0).switchedAndWritten(untyped = asAmount) shouldBe ("2,000.00 EUR" to "500.00 EUR")
    }

    private fun hide(groups: Set<AmountGroup>) {
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = groups
    }

    // The same once what's set aside is switched to its other form.
    private fun BucketsDraft.switchedAndWritten(untyped: BucketsDraft = this) =
        switched().written(untypedOnceSwitched(untyped, "EUR"))

    // The salary and what's set aside, as the sheet writes them once opened on [untyped].
    private fun BucketsDraft.written(untyped: BucketsDraft = this) =
        salaryText(untyped, "EUR") to setAsideText(untyped, "EUR")
}
