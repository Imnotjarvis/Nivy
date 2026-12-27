package com.nivy.budgets.buckets

import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Test

/** What the buckets' panels hide besides their amounts, and what their charts still draw, by what the app hides. */
class BucketKindsTest {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `with nothing hidden, or everything, the tab and an answer show all that isn't an amount`() {
        BucketKinds.entries.forEach { kinds ->
            kinds.hints() shouldBe Hints(hides = false, over = true, spendingAlone = false, noCharts = false)
            hide(AmountGroup.All)
            kinds.hints() shouldBe Hints(hides = false, over = true, spendingAlone = false, noCharts = false)
            AmountPrivacy.hidden = false
        }
    }

    @Test
    fun `on the tab, the income or the spending hidden hides what would tell it, and the balances nothing`() {
        hide(setOf(BALANCES))
        BucketKinds.OnTab.hints() shouldBe Hints(hides = false, over = true, spendingAlone = false, noCharts = false)

        listOf(setOf(INCOME), setOf(BALANCES, INCOME)).forEach { groups ->
            hide(groups)
            BucketKinds.OnTab.hints() shouldBe Hints(hides = true, over = false, spendingAlone = true, noCharts = false)
        }

        listOf(setOf(SPENDING), setOf(INCOME, SPENDING)).forEach { groups ->
            hide(groups)
            BucketKinds.OnTab.hints() shouldBe Hints(hides = true, over = false, spendingAlone = false, noCharts = true)
        }
    }

    @Test
    fun `in an answer, any of them hidden hides what would tell another, and its charts stay`() {
        AmountGroup.entries.forEach { group ->
            hide(setOf(group))
            BucketKinds.InAnswer.hints() shouldBe
                Hints(hides = true, over = false, spendingAlone = false, noCharts = false)
        }
    }

    @Test
    fun `the spending money is what the others leave of the salary, or what was spent of it`() {
        Bucket.entries.map { BucketKinds.OnTab.of(it) } shouldBe
            listOf(AmountKind.Spending, AmountKind.Spending, AmountKind.Flow, AmountKind.Flow)
        Bucket.entries.map { BucketKinds.OnTab.wentTo(it) } shouldBe
            listOf(AmountKind.Spending, AmountKind.Spending, AmountKind.Flow, AmountKind.Spending)
    }

    // What the panels leave out, and whether they say that something is over.
    private data class Hints(val hides: Boolean, val over: Boolean, val spendingAlone: Boolean, val noCharts: Boolean)

    private fun BucketKinds.hints() =
        Hints(hides = hidesHints, over = showsOver(-1.0), spendingAlone = drawsSpendingAlone, noCharts = hidesCharts)

    private fun hide(groups: Set<AmountGroup>) {
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = groups
    }
}
