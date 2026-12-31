package com.nivy.balance

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import com.nivy.balance.detail.DayByDayPanel
import com.nivy.balance.detail.EarlierOver
import com.nivy.balance.detail.FreeToSpendPanel
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.SpentEachDayPanel
import com.nivy.balance.detail.UnusualPanel
import com.nivy.balance.detail.links
import com.nivy.balance.insights.LentDailyBars
import com.nivy.balance.insights.LentMonthBalance
import com.nivy.balance.insights.LentPace
import com.nivy.balance.insights.dailyBarsShown
import com.nivy.balance.insights.monthBalanceShown
import com.nivy.balance.insights.paceShown
import com.nivy.base.model.AmountGroup
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.formatAlways
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/**
 * Net worth with its amounts hidden: none can be read on the page, over a month, a finished one or a
 * range, nor in the reading of a day held on the chart, nor in the panels it lends an answer. The sizes
 * that small purchases are counted by stay. With only some of them hidden, the others read, and nothing
 * beside them tells those.
 */
class BalanceHiddenAmountsTest : HiddenAmountsTest() {
    private val november = checkNotNull(BalanceSample.State.detail)

    @Test
    fun `no amount can be read on net worth with its month`() {
        // when
        val left = amountsLeftOn(mayStay = FixedSizes) { Page(november) }

        // then: the signs, the codes and the sizes stay
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "Hidden",
            "+**** EUR since Nov 1",
            "-****\u00A0EUR planned by Nov 30",
            "**** EUR a day",
            "Balance heading for ****\u00A0EUR by Nov 30",
            "<5",
            "5-15",
        )
    }

    @Test
    fun `nor on a finished month, nor on a range`() {
        // given
        val halfYear = BalanceSample.range(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))

        listOf(BalanceSample.FinishedOctober, halfYear).forEach { detail ->
            // when
            val left = amountsLeftOn(mayStay = FixedSizes) { Page(detail) }

            // then
            left shouldBe emptySet()
        }
    }

    @Test
    fun `a day held on the chart keeps its day, and hides its balance`() {
        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = BalanceSample.November9) {
                DayByDayPanel(november, currency = "EUR", held = 17)
            }
        }

        // then
        left shouldBe emptySet()
        said shouldContain "Nov 18 · **** EUR planned"
    }

    @Test
    fun `a day picked among those spent keeps its day, and hides what it took`() {
        // given
        val links = november.links("November 2026")
        val third = LocalDate.of(2026, 11, 3)

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = BalanceSample.November9) {
                SpentEachDayPanel(november, "EUR", links, picked = third, onPick = {})
            }
        }

        // then
        left shouldBe emptySet()
        said shouldContain "**** EUR spent"
    }

    @Test
    fun `a day of nothing but an adjusted balance hides what it took with the balances, and the others don't`() {
        // given: the 5th's 130.30 adjusted a balance
        val fifth = LocalDate.of(2026, 11, 5)
        val adjusted = november.copy(
            spentKindByPoint = november.points
                .map { if (it == fifth) AmountKind.Mixed else AmountKind.Spending }.toImmutableList(),
        )

        mapOf(
            fifth to setOf("39.21 EUR a day on average"),
            LocalDate.of(2026, 11, 4) to setOf("39.21 EUR a day on average", "23.55 EUR spent"),
        ).forEach { (day, reads) ->
            // when
            val left = amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) {
                NivyPreview(timeProvider = BalanceSample.November9) {
                    SpentEachDayPanel(adjusted, "EUR", adjusted.links("November 2026"), picked = day, onPick = {})
                }
            }

            // then
            left shouldBe reads
        }
    }

    @Test
    fun `with nothing spent but adjusted balances, what comes of them hides with the balances`() {
        // given
        val habits = checkNotNull(november.habits)
        val unusual = checkNotNull(november.unusual)
        val adjusted = november.copy(
            leftOut = LeftOut(spending = 40.0, income = 200.0),
            spendingLeftOutKind = AmountKind.Mixed,
            incomeLeftOutKind = AmountKind.Mixed,
            savedKind = AmountKind.Mixed,
            pace = checkNotNull(november.pace).copy(kind = AmountKind.Mixed),
            spentKindByPoint = november.points.map { AmountKind.Mixed }.toImmutableList(),
            habits = habits.copy(
                categories = habits.categories.map { it.copy(kind = AmountKind.Mixed) }.toImmutableList(),
                spentKind = AmountKind.Mixed,
                chosenKind = AmountKind.Mixed,
            ),
            unusual = unusual.copy(
                categories = unusual.categories.map { it.copy(kind = AmountKind.Mixed) }.toImmutableList(),
            ),
        )

        // when
        val left = amountsLeftOn(mayStay = FixedSizes, hiding = setOf(AmountGroup.BALANCES)) { Page(adjusted) }

        // then
        left shouldBe CameIn + WentOut + InLessOut - OfAllSpent - LeftOutOfThem
        said[said.indexOf("Saved") + 1] shouldBe "****"
    }

    @Test
    fun `no amount can be read in the panels lent to an answer`() {
        // given
        val firstPaid = LocalDate.of(2026, 1, 1)
        val details = listOf(november, november.copy(outlook = null), BalanceSample.FinishedOctober)

        // when
        val left = amountsLeftOn { Lent(details, firstPaid) }

        // then
        left shouldBe emptySet()
    }

    @Test
    fun `with some amounts hidden, the others read on net worth, and no others`() {
        // given
        val detail = november.copy(leftOut = LeftOut(spending = 40.0, income = 200.0))

        mapOf(
            setOf(AmountGroup.BALANCES) to CameIn + WentOut + InLessOut,
            setOf(AmountGroup.INCOME) to Held + WentOut,
            setOf(AmountGroup.SPENDING) to Held + CameIn,
            setOf(AmountGroup.BALANCES, AmountGroup.INCOME) to WentOut,
            setOf(AmountGroup.INCOME, AmountGroup.SPENDING) to Held,
        ).forEach { (hiding, reads) ->
            withClue(hiding) {
                // when
                val left = amountsLeftOn(mayStay = FixedSizes, hiding = hiding) { Page(detail) }

                // then: a balance at another time than now hides with any, and has no sign to tell how it moved
                left shouldBe reads
                said shouldContainAll listOf("**** EUR since Nov 1", "Balance heading for ****\u00A0EUR by Nov 30")
            }
        }
    }

    @Test
    fun `with some amounts hidden, no percentage tells them, nor how long the money lasts`() {
        listOf(
            Shares(setOf(AmountGroup.BALANCES), saved = true, owned = false),
            Shares(setOf(AmountGroup.INCOME), saved = false, owned = true),
            Shares(setOf(AmountGroup.SPENDING), saved = false, owned = true),
            Shares(setOf(AmountGroup.BALANCES, AmountGroup.INCOME), saved = false, owned = false),
        ).forEach { (hiding, saved, owned) ->
            withClue(hiding) {
                // when
                val left = amountsLeftOn(mayStay = FixedSizes, hiding = hiding, shares = true) { Page(november) }

                // then: the shares of what was spent are of spending alone, and stay
                if (saved) left shouldContain SavedShare else left shouldNotContain SavedShare
                if (owned) left shouldContainAll OwnedShares else left shouldNotContainAnyOf OwnedShares
                left shouldContainAll listOf("70.2%", "29.8%", "39.7% of spending on Thursdays")
                // It comes from the balance and the spending, which both show while only the income hides.
                val lasts = if (hiding == setOf(AmountGroup.INCOME)) "6 months" else "****"
                said[said.indexOf("Your money lasts") + 1] shouldBe lasts
            }
        }
    }

    @Test
    fun `with every amount hidden, the percentages and how long the money lasts stay`() {
        // when
        val left = amountsLeftOn(mayStay = FixedSizes, shares = true) { Page(november) }

        // then
        left shouldContainAll OwnedShares + SavedShare
        said shouldContain "6 months"
    }

    @Test
    fun `over all time, what was saved would tell the balance too, and hides with it`() {
        // given
        val allTime = TimePeriod.allTime(BalanceSample.November9)
        val range = BalanceSample.range(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 11, 30))

        // when
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) {
            NivyPreview(timeProvider = BalanceSample.November9) {
                UI(state = BalanceSample.State.copy(period = allTime, contentPeriod = allTime, detail = range))
            }
        }

        // then
        said[said.indexOf("Saved") + 1] shouldBe "****"
    }

    @Test
    fun `with the income or the spending hidden, nothing says that the spending money went over`() {
        // given: 105 over this month, 50 in October, with nothing likely left then, or even less than that
        val free = checkNotNull(november.freeToSpend)
        val over = free.copy(
            perDay = -5.0,
            left = -105.0,
            over = EarlierOver(50.0, first = YearMonth.of(2026, 10), last = YearMonth.of(2026, 10)),
        )
        val nothingLeft = november.outlook?.copy(left = null)
        val short = november.outlook?.copy(left = Band(low = -300.0, likely = -200.0, high = -150.0))
        fun saidOf(hiding: Set<AmountGroup>, page: @Composable () -> Unit): List<String> {
            amountsLeftOn(hiding = hiding) { NivyPreview(timeProvider = BalanceSample.November9) { page() } }
            return said
        }

        listOf(
            setOf(AmountGroup.INCOME),
            setOf(AmountGroup.SPENDING),
            setOf(AmountGroup.BALANCES, AmountGroup.INCOME),
        ).forEach { hiding ->
            withClue(hiding) {
                // when
                val saidOver = saidOf(hiding) {
                    FreeToSpendPanel(over, "EUR", nothingLeft, LocalDate.of(2026, 11, 30))
                }
                val saidLeft = saidOf(hiding) {
                    FreeToSpendPanel(free, "EUR", november.outlook, LocalDate.of(2026, 11, 30))
                }

                // then
                saidOver shouldBe saidLeft
                saidOver shouldContain "**** EUR a day"
                saidOver shouldNotContain "**** EUR left"
                val usual = if (AmountGroup.SPENDING in hiding) "****" else "23"
                saidOver shouldContain "You usually spend $usual EUR a day"
            }
        }

        // and with all of them hidden, or only the balances, it says so
        val last = LocalDate.of(2026, 11, 30)
        saidOf(AmountGroup.All) { FreeToSpendPanel(free, "EUR", november.outlook, last) } shouldContain "**** EUR left"
        saidOf(AmountGroup.All) { FreeToSpendPanel(over, "EUR", nothingLeft, last) } shouldNotContain "**** EUR left"
        saidOf(setOf(AmountGroup.BALANCES)) {
            FreeToSpendPanel(over, "EUR", short, last)
        } shouldContainAll listOf(
            "-105.00 EUR",
            "over your spending money",
            "Counting 50.00\u00A0EUR over in\u00A0Oct",
            "At your usual pace, about 200 EUR short by Nov 30",
        )
    }

    @Test
    fun `nothing planned is said only where it wouldn't tell what's hidden`() {
        mapOf(
            setOf(AmountGroup.BALANCES) to "Nothing planned by Nov 30",
            setOf(AmountGroup.INCOME) to "****\u00A0EUR planned by Nov 30",
            setOf(AmountGroup.SPENDING) to "****\u00A0EUR planned by Nov 30",
            AmountGroup.All to "Nothing planned by Nov 30",
        ).forEach { (hiding, planned) ->
            withClue(hiding) {
                // when
                amountsLeftOn(hiding = hiding) {
                    NivyPreview(timeProvider = BalanceSample.November9) {
                        BalanceAfterPlannedPayments("EUR", 0.0, 8_109.55, plannedBy = LocalDate.of(2026, 11, 30))
                    }
                }

                // then
                said shouldContain planned
            }
        }
    }

    @Test
    fun `a day held on the chart hides its balance with any amount`() {
        AmountGroup.entries.forEach { group ->
            withClue(group) {
                // when
                val left = amountsLeftOn(hiding = setOf(group)) {
                    NivyPreview(timeProvider = BalanceSample.November9) {
                        DayByDayPanel(november, currency = "EUR", held = 17)
                    }
                }

                // then
                left shouldBe emptySet()
                said shouldContain "Nov 18 · **** EUR planned"
            }
        }
    }

    @Test
    fun `today's balance held on the chart hides with the balances alone, and the one a month closed with, with any`() {
        fun held(detail: MonthDetail, point: Int?, hiding: AmountGroup): List<String> {
            amountsLeftOn(hiding = setOf(hiding)) {
                NivyPreview(timeProvider = BalanceSample.November9) {
                    DayByDayPanel(detail, currency = "EUR", held = point)
                }
            }
            return said
        }
        val october = BalanceSample.FinishedOctober

        held(november, november.todayPoint, AmountGroup.INCOME) shouldContain "Nov 9 · 8,109.55 EUR"
        held(november, november.todayPoint, AmountGroup.SPENDING) shouldContain "Nov 9 · 8,109.55 EUR"
        held(november, november.todayPoint, AmountGroup.BALANCES) shouldContain "Nov 9 · **** EUR"
        AmountGroup.entries.forEach { group ->
            held(october, october.points.lastIndex, group) shouldContain "Oct 31 · **** EUR"
        }
    }

    @Test
    fun `a balance adjusted down, among what's out of the ordinary, hides with any amount`() {
        // given: the same two purchases, titled as an adjustment is
        val unusual = checkNotNull(november.unusual)
        val adjusted = unusual.copy(
            purchases = unusual.purchases.map { it.copy(title = AdjustTitle) }.toImmutableList(),
        )

        AmountGroup.entries.forEach { group ->
            withClue(group) {
                // when
                val left = amountsLeftOn(hiding = setOf(group)) {
                    NivyPreview(timeProvider = BalanceSample.November9) {
                        UnusualPanel(adjusted, "EUR", november.links("November 2026"))
                    }
                }

                // then
                said shouldContain AdjustTitle
                left shouldNotContainAnyOf unusual.purchases.map { "${it.amount.formatAlways("EUR")} EUR" }
            }
        }
    }

    @Test
    fun `the panels lent to an answer hide every amount once any is hidden`() {
        // given
        val firstPaid = LocalDate.of(2026, 1, 1)
        val leftOut = november.copy(leftOut = LeftOut(spending = 40.0))
        val details = listOf(leftOut, leftOut.copy(outlook = null), BalanceSample.FinishedOctober)

        AmountGroup.entries.forEach { group ->
            withClue(group) {
                // when
                val left = amountsLeftOn(hiding = setOf(group)) { Lent(details, firstPaid) }

                // then
                left shouldBe emptySet()
                said shouldContain "**** EUR of spending left out"
            }
        }
    }

    @Composable
    private fun Page(detail: MonthDetail) {
        NivyPreview(timeProvider = BalanceSample.November9) { UI(state = BalanceSample.State.copy(detail = detail)) }
    }

    // What Balance lends an answer of each of the [details], the first transaction paid on [firstPaid].
    @Composable
    private fun Lent(details: List<MonthDetail>, firstPaid: LocalDate) {
        NivyPreview(timeProvider = BalanceSample.November9) {
            Column {
                details.forEach { detail ->
                    monthBalanceShown(detail, "EUR", trackedSince = firstPaid)?.let { LentMonthBalance(it) }
                    dailyBarsShown(detail, "EUR")?.let { LentDailyBars(it) }
                    paceShown(detail, "EUR")?.let { LentPace(it) }
                }
            }
        }
    }

    // Whether the share saved and the accounts' shares of what's owned read while [hiding] some amounts.
    private data class Shares(val hiding: Set<AmountGroup>, val saved: Boolean, val owned: Boolean)

    private companion object {
        val FixedSizes = setOf("under 15 EUR")

        const val SavedShare = "79%"
        val OwnedShares = setOf("70.4%", "28.2%", "1.4%")

        // What November's page reads: the balances now, what comes in, what goes out, and what's both.
        val Held = setOf("8,109.55 EUR", "6,240.30 EUR", "2,500.00 EUR", "120.25 EUR", "-751.00 EUR")
        val CameIn = setOf("+60.00 EUR", "200.00 EUR of income left out")
        val WentOut = setOf(
            "352.85 EUR spent",
            "You usually spend 23 EUR a day",
            // Coming up.
            "-35.00 EUR",
            "-120.55 EUR",
            "-40.00 EUR",
            "-550.00 EUR",
            // Spent each day, and compared with October.
            "39.21 EUR a day on average",
            "12.40 EUR spent",
            "40.00 EUR of spending left out",
            "Spent 141.87 EUR more than by Oct 9",
            "Spending heading for 1,570 EUR by Nov 30",
            "80% likely between 1,400 and 1,810 EUR",
            // Out of the ordinary, the typical purchase, fixed and flexible, and the categories.
            "130.30 EUR",
            "58.40 EUR",
            "31.71 EUR",
            "Lowest in 10 months, usually 84 EUR by now",
            "9.60 EUR",
            "average 21.86 EUR",
            "773.52 EUR",
            "327.87 EUR",
            "77.70 EUR",
            "64.16 EUR",
            "24.98 EUR",
            "24.00 EUR",
            // The budgets.
            "1,700.00 EUR",
            "1,347.15 EUR left",
            "150.00 EUR",
            "77.70 EUR spent",
            "72.30 EUR left",
            "60.00 EUR",
            "64.16 EUR spent",
            "4.16 EUR over",
            "At 1,344.14 EUR a month",
        )

        // Of those, what's worked out from all that was spent, or from what a day or a category took of it.
        val OfAllSpent = setOf(
            "39.21 EUR a day on average",
            "12.40 EUR spent",
            "Spent 141.87 EUR more than by Oct 9",
            "Spending heading for 1,570 EUR by Nov 30",
            "80% likely between 1,400 and 1,810 EUR",
            "31.71 EUR",
            "9.60 EUR",
            "average 21.86 EUR",
            "327.87 EUR",
            "77.70 EUR",
            "64.16 EUR",
            "24.98 EUR",
            "24.00 EUR",
        )

        val LeftOutOfThem = setOf("200.00 EUR of income left out", "40.00 EUR of spending left out")

        val InLessOut = setOf(
            "-688.54 EUR planned by Nov 30",
            "28.51 EUR a day",
            "598.61 EUR left",
            "At your usual pace, about 130 EUR left by Nov 30",
            "80% likely between 110 EUR short and 300 EUR left",
        )
    }
}
