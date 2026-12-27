package com.nivy.balance.detail

import com.nivy.balance.BalanceSample
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/** The balance Day by day writes on its chart, where the page says nothing of it to TalkBack. */
class MonthBalanceChartHiddenTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi(screenHeight = 1_200) { frame = it }

    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
    }

    @Test
    fun `with the income hidden, what a finished month closed with isn't written`() {
        // when
        val shown = drawn(BalanceSample.FinishedOctober, hiding = null)
        val allHidden = drawn(BalanceSample.FinishedOctober, hiding = AmountGroup.All)
        val incomeHidden = drawn(BalanceSample.FinishedOctober, hiding = setOf(AmountGroup.INCOME))

        // then
        (allHidden == shown) shouldBe false
        (incomeHidden == allHidden) shouldBe true
    }

    @Test
    fun `with the income hidden, today's balance is, as at the page's top`() {
        // given: without its outlook, whose end would crowd today's out
        val november = checkNotNull(BalanceSample.State.detail).copy(outlook = null)

        // when
        val allHidden = drawn(november, hiding = AmountGroup.All)
        val balancesHidden = drawn(november, hiding = setOf(AmountGroup.BALANCES))
        val incomeHidden = drawn(november, hiding = setOf(AmountGroup.INCOME))

        // then
        (balancesHidden == allHidden) shouldBe true
        (incomeHidden == allHidden) shouldBe false
    }

    // The panel's pixels while the amounts of these groups are hidden, none of them without any.
    private fun drawn(detail: MonthDetail, hiding: Set<AmountGroup>?): List<Int> {
        AmountPrivacy.hidden = hiding != null
        AmountPrivacy.groups = hiding ?: AmountGroup.All
        paparazzi.snapshot {
            NivyPreview(timeProvider = BalanceSample.November9) { DayByDayPanel(detail, currency = "EUR") }
        }
        return frame.getRGB(0, 0, frame.width, frame.height, null, 0, frame.width).asList()
    }
}
