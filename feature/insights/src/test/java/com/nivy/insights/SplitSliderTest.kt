package com.nivy.insights

import com.nivy.data.insights.SavedSplit
import com.nivy.data.insights.SavedSplitParts
import com.nivy.data.insights.SavedValue
import com.nivy.domain.usecase.insights.InsightsPayload
import com.nivy.domain.usecase.insights.setAsideAt
import com.nivy.insights.answer.ModelsKinds
import com.nivy.insights.answer.answerWith
import com.nivy.insights.answer.eur
import com.nivy.insights.answer.panel
import com.nivy.insights.answer.readPanels
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import org.junit.Before
import org.junit.Test
import java.util.Locale
import kotlin.math.roundToInt

/**
 * The salary split's slider over [InsightsSample]'s split: where it stops, and what each share sets
 * aside and leaves, against figures worked out by hand from the sample: a salary of 2,400.00, 900.00
 * of bills and 100.00 moved to investments, 240.00 set aside, 10% of it, which leaves 1,160.00 of
 * spending money, 573.16 of it spent and 586.84 left.
 */
class SplitSliderTest {
    @Before
    fun setUp() {
        // Amounts as the app writes them in English.
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `the sample's slider stops every 5 percent from 0 to 50, the share asked and today's among them`() {
        // when: 40% asked, and 240.00 of 2,400.00 set aside today, 10%
        val stops = shareStops(asked = 0.4, today = Now.setAside.value / Now.salary.value)

        // then
        stops shouldBe listOf(0.0, 0.05, 0.1, 0.15, 0.2, 0.25, 0.3, 0.35, 0.4, 0.45, 0.5)
        stops.size shouldBe 11
    }

    @Test
    fun `a share asked and today's off the 5 percent steps are stops too, in order, under the same top`() {
        shareStops(asked = 0.33, today = 0.12) shouldBe
            listOf(0.0, 0.05, 0.1, 0.12, 0.15, 0.2, 0.25, 0.3, 0.33, 0.35, 0.4, 0.45, 0.5)
    }

    @Test
    fun `the top is 50 percent, or the next 10 percent up from a share asked or today's above it`() {
        // when
        val sixty = shareStops(asked = 0.6, today = 0.1)
        val threeQuarters = shareStops(asked = 0.75, today = 0.1)
        val todaySeventy = shareStops(asked = 0.4, today = 0.7)
        val all = shareStops(asked = 1.0, today = 0.1)

        // then: every 5% up to the top, the share asked among them
        sixty.last() shouldBe 0.6
        sixty.size shouldBe 13
        threeQuarters.last() shouldBe 0.8
        threeQuarters.size shouldBe 17
        threeQuarters shouldContain 0.75
        todaySeventy.last() shouldBe 0.7
        todaySeventy.size shouldBe 15
        all.last() shouldBe 1.0
        all.size shouldBe 21
    }

    @Test
    fun `today's share outside 0 to 100 percent, as without a salary, is no stop and moves no top`() {
        val sample = listOf(0.0, 0.05, 0.1, 0.15, 0.2, 0.25, 0.3, 0.35, 0.4, 0.45, 0.5)
        shareStops(asked = 0.4, today = 1.2) shouldBe sample
        shareStops(asked = 0.4, today = -0.1) shouldBe sample
        shareStops(asked = 0.4, today = Double.NaN) shouldBe sample
    }

    @Test
    fun `each share sets aside its part of the salary, and leaves the rest less bills and investments`() {
        // By hand: 2,400.00 less 900.00 and 100.00 is 1,400.00 before anything is set aside, and
        // less what's set aside, the spending money; that less the 573.16 spent is what's left.
        listOf(0.1, 0.25, 0.4, 0.5).map { share -> Now.atShare(share, "EUR").moved() } shouldBe listOf(
            listOf(eur(240.0, "240.00"), eur(1_160.0, "1,160.00"), eur(586.84, "586.84")),
            listOf(eur(600.0, "600.00"), eur(800.0, "800.00"), eur(226.84, "226.84")),
            listOf(eur(960.0, "960.00"), eur(440.0, "440.00"), eur(-133.16, "-133.16")),
            listOf(eur(1_200.0, "1,200.00"), eur(200.0, "200.00"), eur(-373.16, "-373.16")),
        )
    }

    @Test
    fun `a share that sets aside more than bills and investments leave takes the spending money below zero`() {
        // By hand: 60% of 2,400.00 is 1,440.00, 40.00 more than the 1,400.00 left after bills and
        // investments, and 40.00 below zero less the 573.16 spent is 613.16 below zero.
        Now.atShare(0.6, "EUR").moved() shouldBe
            listOf(eur(1_440.0, "1,440.00"), eur(-40.0, "-40.00"), eur(-613.16, "-613.16"))
    }

    @Test
    fun `at every stop the buckets add up to the salary, and what's left is the spending money less what's spent`() {
        shareStops(asked = 0.4, today = 0.1).forEach { share ->
            // when
            val at = Now.atShare(share, "EUR")

            // then
            at.bills.value + at.investments.value + at.setAside.value + at.spendingMoney.value shouldBe
                (2_400.0 plusOrMinus TenthOfACent)
            at.left.value shouldBe (at.spendingMoney.value - 573.16 plusOrMinus TenthOfACent)
            listOf(at.salary, at.bills, at.investments) shouldBe listOf(Now.salary, Now.bills, Now.investments)
        }
    }

    @Test
    fun `at every stop the slider and the answer's reader set aside the same`() {
        // given: the sample's stops but 0%, which can't be a rate, as a rate is above 0
        val stops = shareStops(asked = 0.4, today = 0.1).drop(1)

        stops.forEach { share ->
            // when: a split panel at the share, from a question that names it
            val asked = read(InsightsSample.Payload, share).asked

            // then: as the split now works the share out, and as the panel shows it
            asked shouldBe Now.atShare(share, "EUR")
            asked shouldBe Sample.shownAt(share, "EUR")
        }
        // and 0%, by the one rule both work a share out by
        val atZero = setAsideAt(
            salary = 2_400.0,
            bills = 900.0,
            investments = 100.0,
            spent = 573.16,
            over = 0.0,
            share = 0.0,
        )
        Now.atShare(0.0, "EUR").moved().map { it.value } shouldBe
            listOf(atZero.setAside, atZero.spendingMoney, atZero.left)
        Now.atShare(0.0, "EUR").moved() shouldBe
            listOf(eur(0.0, "0.00"), eur(1_400.0, "1,400.00"), eur(826.84, "826.84"))
    }

    @Test
    fun `at today's share the panel shows the split as it is, which 4 decimals of the share can miss`() {
        // given: 300.00 set aside of a salary of 2,850.00, 10.53% to 4 decimals of a share, which by
        // hand sets aside 300.105, 300.11 to the cent
        val today = SavedSplitParts(
            salary = eur(2_850.0, "2,850.00"),
            bills = eur(900.0, "900.00"),
            investments = eur(100.0, "100.00"),
            setAside = eur(300.0, "300.00"),
            spendingMoney = eur(1_550.0, "1,550.00"),
            left = eur(976.84, "976.84"),
        )

        // when
        val stops = shareStops(asked = 0.4, today = 300.0 / 2_850.0)

        // then: today's stop is the split as it is, with no row changed, and the stops around it are
        // worked out, 15% setting aside 427.50
        stops shouldContain 0.1053
        today.atShare(0.1053, "EUR").setAside shouldBe eur(300.11, "300.11")
        SavedSplit(now = today).shownAt(0.1053, "EUR") shouldBe today
        SavedSplit(now = today).shownAt(0.15, "EUR").moved() shouldBe
            listOf(eur(427.5, "427.50"), eur(1_422.5, "1,422.50"), eur(849.34, "849.34"))
        Sample.shownAt(0.1, "EUR") shouldBe Now
    }

    @Test
    fun `shares are worked out from the split as asked, whose spending money less what's left is what was spent`() {
        // given: the sample with 573.17 spent, as amounts at an exchange rate can round to, each on its
        // own: 1,160.004 of spending money, 573.166 spent and 586.838 left round to 1,160.00, 573.17
        // and 586.84, so the spending money less what's left, 573.16, is a cent short of what was spent
        val payload = InsightsSample.Payload.copy(split = InsightsSample.Payload.split?.copy(spent = 573.17))
        val split = read(payload, share = 0.4)

        // then: the other stops leave what the reader leaves at them, by hand 573.17 less than the
        // spending money: 226.83 at 25%, where the split now would leave a cent more
        listOf(0.25, 0.4, 0.5).forEach { share -> split.shownAt(share, "EUR") shouldBe read(payload, share).asked }
        split.shownAt(0.25, "EUR").left shouldBe eur(226.83, "226.83")
        split.now.atShare(0.25, "EUR").left shouldBe eur(226.84, "226.84")
        // and today's is the split now, as the payload sent it
        split.shownAt(0.1, "EUR") shouldBe split.now
    }

    @Test
    fun `what earlier months went over takes as much from what's left at every stop`() {
        // given: November 100.00 over, which leaves 486.84 of the sample's 586.84
        val payload = InsightsSample.Payload.copy(split = InsightsSample.SplitAfterOver)
        val split = read(payload, share = 0.4)

        // then: by hand, 800.00 and 200.00 of spending money less the 573.16 spent and those 100.00
        split.shownAt(0.25, "EUR").left shouldBe eur(126.84, "126.84")
        split.shownAt(0.5, "EUR").left shouldBe eur(-473.16, "-473.16")
        // as the reader leaves at the same shares, and today's is the split now
        listOf(0.25, 0.4, 0.5).forEach { share -> split.shownAt(share, "EUR") shouldBe read(payload, share).asked }
        split.shownAt(0.1, "EUR") shouldBe split.now
    }

    // The split a panel at [share] keeps, from a question that names it, against [payload].
    private fun read(payload: InsightsPayload, share: Double): SavedSplit {
        val question = "What if I set aside ${(share * Percent).roundToInt()}% of my salary?"
        val content = answerWith(panel("split", rate = share))
        return checkNotNull(readPanels(content, payload, question, ModelsKinds).single().split)
    }

    // What a share changes: what's set aside, the spending money and what's left of it.
    private fun SavedSplitParts.moved(): List<SavedValue> = listOf(setAside, spendingMoney, left)

    private companion object {
        // The sample's split now, as the answer's reader keeps it.
        val Now = SavedSplitParts(
            salary = eur(2_400.0, "2,400.00"),
            bills = eur(900.0, "900.00"),
            investments = eur(100.0, "100.00"),
            setAside = eur(240.0, "240.00"),
            spendingMoney = eur(1_160.0, "1,160.00"),
            left = eur(586.84, "586.84"),
        )

        // The sample's split with 40% set aside, as asked, by hand: 960.00 set aside leaves 440.00 of
        // spending money, 133.16 less than the 573.16 spent.
        val Sample = SavedSplit(
            now = Now,
            asked = Now.copy(
                setAside = eur(960.0, "960.00"),
                spendingMoney = eur(440.0, "440.00"),
                left = eur(-133.16, "-133.16"),
            ),
        )

        // Close enough for amounts to the cent.
        const val TenthOfACent = 0.001

        const val Percent = 100
    }
}
