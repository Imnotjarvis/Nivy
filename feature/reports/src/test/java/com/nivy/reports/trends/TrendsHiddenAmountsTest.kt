package com.nivy.reports.trends

import androidx.compose.foundation.layout.Column
import com.nivy.base.model.AmountGroup
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.reports.insights.LentSample
import com.nivy.reports.insights.lent
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.wordsOn
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.runBlocking
import org.junit.Test

/**
 * Trends with its amounts hidden: none can be read on the page, nor over a month ahead picked, nor in the
 * panels it lends an answer. The size that small purchases are counted by stays. With only some of them
 * hidden, just the others can, and nothing beside them tells those hidden.
 */
class TrendsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on Trends`() {
        // when
        val left = amountsLeftOn(mayStay = setOf("under 15 EUR"), phone = WholePage) {
            NivyPreview(timeProvider = TrendsSample.November9) { TrendsUi(state = TrendsSample.State, onEvent = {}) }
        }

        // then: the signs, the codes and the shares stay, and the axis has no row of asterisks
        left shouldBe emptySet()
        said shouldContainAll listOf(
            "Hidden",
            "Owned\u00A0****\u00A0· Owed\u00A0****\u00A0· Net\u00A0****\u00A0EUR",
            "Heading for **** EUR by February",
            // The last of the page: all of it was looked at.
            "Busiest day",
        )
        said shouldNotContain "****"
    }

    @Test
    fun `with only the balances hidden, all that came in and went out can be read`() {
        // when
        val left = leftOnTrends(setOf(AmountGroup.BALANCES))

        // then
        left shouldContainAll Income + Saved + SavedShare + Spending + SpendingShares
        left shouldNotContainAnyOf listOf(Now) + Changes + Growth
        said shouldContain "Reaching **** EUR around February 2027"
        // The line adjusted for inflation and the accounts' chart would tell the net worth.
        said shouldNotContainAnyOf listOf("Adjusted", "By account")
    }

    @Test
    fun `with the income hidden, so is what's saved of it, and only the net worth now and the spending can be read`() {
        // when
        val left = leftOnTrends(setOf(AmountGroup.INCOME))

        // then
        left shouldContainAll Spending + SpendingShares + Now
        left shouldNotContainAnyOf Income + Saved + SavedShare + Changes + Growth
        said shouldContainAll listOf("Expenses", "By account", "**** EUR in", "Most saved")
        said shouldNotContainAnyOf listOf("Income", "Saved each month", "Savings rate")
        said.filter { it.startsWith("Reaching") } shouldBe emptyList()
    }

    @Test
    fun `with the spending hidden, its shares stay, and only the net worth now and the income can be read`() {
        // when
        val left = leftOnTrends(setOf(AmountGroup.SPENDING))

        // then
        left shouldContainAll Income + SpendingShares + Now
        left shouldNotContainAnyOf Spending + Saved + SavedShare + Changes + Growth
        said shouldContainAll listOf("Income", "By account", "**** EUR out", "**** EUR spent")
        said shouldNotContainAnyOf listOf("Expenses", "Saved each month", "Savings rate")
    }

    @Test
    fun `with the balances and the income hidden, only the spending can be read`() {
        // when
        val left = leftOnTrends(setOf(AmountGroup.BALANCES, AmountGroup.INCOME))

        // then
        left shouldContainAll Spending + SpendingShares
        left shouldNotContainAnyOf Income + Saved + SavedShare + Now + Changes + Growth
        said shouldNotContainAnyOf listOf("Adjusted", "By account", "Income", "Saved each month", "Savings rate")
    }

    @Test
    fun `the biggest purchase hides with the balances too when it adjusts one`() {
        // given
        val records = TrendsSample.Detail.records
        val biggest = checkNotNull(records.biggest).copy(title = AdjustTitle)
        val adjusted = TrendsSample.Detail.copy(records = records.copy(biggest = biggest))

        // when
        val left = leftOnTrends(setOf(AmountGroup.BALANCES), TrendsSample.State.copy(detail = adjusted))

        // then
        said.filter { it.startsWith(AdjustTitle) }.size shouldBe 1
        left shouldContainAll Spending - Biggest
        left shouldNotContain Biggest
    }

    @Test
    fun `with nothing but the accounts added in a month, all it came to hides with the balances`() {
        // when
        val left = leftOnTrends(setOf(AmountGroup.BALANCES), TrendsSample.accountsAdded(more = false))

        // then: the size small purchases are counted by stays, and the cheapest week had none
        left.filter { "EUR" in it } shouldBe listOf("under 15 EUR each", "0.00 EUR")
        said.map(::plain) shouldContainAll listOf(
            "**** EUR in",
            "**** EUR out",
            "avg **** EUR",
            "**** EUR spent",
            "Most on Thursday evenings: **** EUR on average",
            "Most spent: Thursday, Oct 8, **** EUR",
        )
    }

    @Test
    fun `with a salary and a lunch more in it, only what's of the accounts added alone hides with the balances`() {
        // when
        val left = leftOnTrends(setOf(AmountGroup.BALANCES), TrendsSample.accountsAdded(more = true))

        // then
        left shouldContainAll listOf(
            "9,650.00 EUR in",
            "3,012.00 EUR out",
            "avg 6,638.00 EUR",
            "3,012.00 EUR spent",
            "12.00 EUR",
            "+6,638.00 EUR",
        )
        left.filter { "3,000.00" in it } shouldBe emptyList()
        said.map(::plain) shouldContainAll listOf(
            "Most on Thursday evenings: **** EUR on average",
            "Most spent: Thursday, Oct 8, **** EUR",
        )
    }

    @Test
    fun `a month's share saved hides with the balances where all its spending adjusts one`() {
        // given: the income shows, and with the share it would tell the spending
        fun spentKinds(kind: (Int) -> AmountKind) = TrendsSample.Detail.copy(
            months = TrendsSample.Detail.months.mapIndexed { index, month -> month.copy(expenseKind = kind(index)) }
                .toImmutableList(),
        )
        val balances = setOf(AmountGroup.BALANCES)

        // then: the average is of the other months, and none is left of none
        val none = leftOnTrends(balances, TrendsSample.State.copy(detail = spentKinds { AmountKind.Mixed }))
        none.filter { it.startsWith("avg") } shouldBe emptyList()
        said shouldContain "Savings rate"

        val others = spentKinds { if (it == 3) AmountKind.Mixed else AmountKind.Spending }
        leftOnTrends(balances, TrendsSample.State.copy(detail = others)).single { it.startsWith("avg") } shouldNotBe
            SavedShare.single()
    }

    @Test
    fun `a category's change hides with the balances where nothing but an adjusted one is on a side of it`() {
        // given
        val changes = TrendsSample.Detail.changes.map { it.copy(kind = AmountKind.Mixed) }.toImmutableList()
        val adjusted = TrendsSample.Detail.copy(changes = changes)

        // when
        val left = leftOnTrends(setOf(AmountGroup.BALANCES), TrendsSample.State.copy(detail = adjusted))

        // then: neither what it was nor what it is, from which the other could be told
        left shouldContainAll Spending - Changed
        left shouldNotContainAnyOf Changed
        said.map(::plain) shouldContain "from **** EUR"
    }

    @Test
    fun `what the accounts hold now can be read while only the income is hidden, and what they held can't`() {
        mapOf(
            TrendsSample.Detail.months.lastIndex to "Owned 14,839 · Owed 600 · Net 14,239 EUR",
            TrendsSample.State.selectedIndex to "Owned **** · Owed **** · Net **** EUR",
        ).forEach { (month, reading) ->
            // when
            leftOnTrends(setOf(AmountGroup.INCOME), TrendsSample.State.copy(selectedIndex = month))

            // then
            said.map(::plain) shouldContain reading
        }
    }

    @Test
    fun `the bubble over the net worth's line says neither what it was nor whether it rose, while some amounts show`() {
        // when
        val balances = bubble(month = 7, hiding = setOf(AmountGroup.BALANCES))
        val income = bubble(month = 7, hiding = setOf(AmountGroup.INCOME))

        // then
        balances shouldBe listOf(
            "July 2026" to BubbleLine.Label,
            "**** EUR" to BubbleLine.Amount,
            "**** EUR in July" to BubbleLine.Change,
            "**** EUR adjusted" to BubbleLine.Label,
            "with prices as in Nov 2025" to BubbleLine.Label,
        )
        income shouldBe balances
    }

    @Test
    fun `it says the net worth now with only the income hidden, and with all hidden whether it rose`() {
        bubble(month = 11, hiding = setOf(AmountGroup.INCOME)).take(3) shouldBe listOf(
            "November 2026" to BubbleLine.Label,
            Now to BubbleLine.Amount,
            "**** EUR in November" to BubbleLine.Change,
        )
        bubble(month = 7, hiding = AmountGroup.All)[2] shouldBe ("+**** EUR in July" to BubbleLine.Gain)
    }

    @Test
    fun `nor over a month ahead picked, whose axis keeps its words`() {
        repeat(ForecastMonths) { month ->
            // when
            val left = amountsLeftOn {
                NivyPreview(timeProvider = TrendsSample.November9) { AheadSample(picked = month) }
            }

            // then
            left shouldBe emptySet()
            said shouldContainAll listOf("Low", "Middle", "High")
        }
    }

    @Test
    fun `nor in the panels lent to an answer`() {
        // given
        val panels = runBlocking {
            TrendsSample.Detail.lent() + LentSample.ThreeMonths.lent() + LentSample.NothingOwed.lent() +
                LentSample.OneRise.lent()
        }

        // when
        val left = amountsLeftOn {
            NivyPreview(timeProvider = TrendsSample.November9) { Column { panels.forEach { it() } } }
        }

        // then
        left shouldBe emptySet()
        said shouldContain "2,000 simulations"
        said shouldNotContain "****"
    }

    @Test
    fun `the panels lent to an answer hide them all once any is, and how much of what they are`() {
        // given
        val panels = runBlocking { TrendsSample.Detail.lent() + LentSample.ThreeMonths.lent() }

        AmountGroup.entries.forEach { group ->
            // when
            val left = amountsLeftOn(hiding = setOf(group), shares = true, mayStay = setOf("80% likely")) {
                NivyPreview(timeProvider = TrendsSample.November9) { Column { panels.forEach { it() } } }
            }

            // then
            left shouldBe emptySet()
            said.map(::plain) shouldContain "**** EUR in 3 months"
        }
    }

    // What can still be read on Trends, its shares too, with these groups hidden.
    private fun leftOnTrends(hiding: Set<AmountGroup>, state: TrendsState = TrendsSample.State): Set<String> =
        amountsLeftOn(hiding = hiding, shares = true, phone = WholePage) {
            NivyPreview(timeProvider = TrendsSample.November9) { TrendsUi(state = state, onEvent = {}) }
        }

    // The bubble's lines, drawn on the chart, over the [month] of the sample's year.
    private fun bubble(month: Int, hiding: Set<AmountGroup>): List<Pair<String, BubbleLine>> {
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = hiding
        return wordsOn(TrendsSample.November9, paparazzi.context) {
            netWorthBubble(TrendsSample.Detail, selected = month, currency = "EUR")
        }.map { (text, line) -> plain(text) to line }
    }

    private fun plain(text: String): String = text.replace('\u00A0', ' ')

    private companion object {
        // What Trends says while July is picked: the net worth now, how it changed, and what that's of it.
        const val Now = "14,238.84 EUR"
        val Changes = setOf("+5,638.84 EUR", "+4,870.89 EUR", "-7,983.76 EUR")
        val Growth = setOf("+66%", "+57%")

        // What came in, what was saved, and what that's of it.
        val Income = setOf("1,980.00 EUR in")
        val Saved = setOf("avg 389.70 EUR", "+980.62 EUR")
        val SavedShare = setOf("avg 23%")

        // What went out: in July, by category, as it changed and shifted, by habit, and the records, the
        // biggest purchase among them.
        const val Biggest = "1,240.00 EUR"
        val Changed = setOf("from 199.00 EUR", "266.50 EUR")
        val Spending = setOf(
            "999.38 EUR out",
            "999.38 EUR spent",
            "550.00 EUR",
            "Rising steadily, about 21 EUR more each month",
            "280 EUR",
            "Down since May, from 310 to 130 EUR a month",
            "11.00 EUR",
            "Most on Saturday afternoons: 27.14 EUR on average",
            "Most spent: Monday, Sep 28, 119.00 EUR",
            "2,506.98 EUR",
            Biggest,
            "41.50 EUR",
        ) + Changed
        val SpendingShares = setOf("55.0%", "+34%", "+310%", "Fixed costs grew 8% in a year", "42% of spending")
    }
}
