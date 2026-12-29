package com.nivy.transactions.investment

import androidx.compose.foundation.lazy.LazyColumn
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.transactions.investment.GraphSample.entries
import com.nivy.transactions.investment.HistorySample.history
import com.nivy.transactions.investment.HistorySample.update
import com.nivy.transactions.valueEntries
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import org.junit.Test

/** The list of an investment's updates, a row read as one: what each says of the one before it. */
class ValueListTest : RowsReadTest() {

    @Test
    fun `each says when the one before was, what moved since, and how much more was gained`() {
        rows(YearsSample.FiveUpdates) shouldBe listOf(
            // nothing moved, and nothing was gained
            "Yesterday, Nov 23 | Since Nov 8 | Cash 250.00 EUR | 2,405.15 EUR | 0.00 EUR",
            "Sun, Nov 8 | Since Oct 18 | Cash 250.00 EUR | 2,405.15 EUR | -191.75 EUR",
            "Sun, Oct 18 | Since Sep 20, 800.00 EUR out | 2,846.90 EUR | +75.55 EUR",
            "Sun, Sep 20 | Since Aug 30, 450.00 EUR in | 3,571.35 EUR | +73.15 EUR",
            // the first: all it gained
            "Sun, Aug 30 | Invested 3,000.00 EUR | 3,048.20 EUR | +48.20 EUR",
        )
    }

    @Test
    fun `a first one worth what was put in says nothing of a gain, and one of another year has its year`() {
        rows(YearsSample.Stopped) shouldBe listOf(
            "Sat, Jun 14, 2025 | Since Dec 20, 2024 | 1,062.00 EUR | +62.00 EUR",
            "Fri, Dec 20, 2024 | Invested 1,000.00 EUR | 1,000.00 EUR",
        )
    }

    @Test
    fun `what moved and what was gained count as nothing under half a cent`() {
        val entry = YearsSample.FiveUpdates.entries().first().copy(moved = 0.004, change = -0.004)

        rowsOf { LazyColumn { valueEntries(listOf(entry), "EUR", whole = true, onShowAll = {}, onOpen = {}) } }
            .single() shouldBe "Yesterday, Nov 23 | Since Nov 8 | Cash 250.00 EUR | 2,405.15 EUR | 0.00 EUR"
    }

    @Test
    fun `with all amounts hidden, their signs stay`() {
        rows(YearsSample.FiveUpdates, hiding = AmountGroup.All) shouldBe listOf(
            "Yesterday, Nov 23 | Since Nov 8 | Cash **** EUR | **** EUR | **** EUR",
            "Sun, Nov 8 | Since Oct 18 | Cash **** EUR | **** EUR | -**** EUR",
            "Sun, Oct 18 | Since Sep 20, **** EUR out | **** EUR | +**** EUR",
            "Sun, Sep 20 | Since Aug 30, **** EUR in | **** EUR | +**** EUR",
            "Sun, Aug 30 | Invested **** EUR | **** EUR | +**** EUR",
        )
    }

    @Test
    fun `with only some hidden, nothing says what was gained, nor that anything moved`() {
        fun rows(hiding: Set<AmountGroup>, invested: String) = withClue(hiding) {
            rows(YearsSample.FiveUpdates, hiding) shouldBe listOf(
                "Yesterday, Nov 23 | Since Nov 8 | Cash **** EUR | **** EUR",
                "Sun, Nov 8 | Since Oct 18 | Cash **** EUR | **** EUR",
                "Sun, Oct 18 | Since Sep 20 | **** EUR",
                "Sun, Sep 20 | Since Aug 30 | **** EUR",
                "Sun, Aug 30 | Invested $invested EUR | **** EUR",
            )
        }

        listOf(setOf(BALANCES), setOf(SPENDING), setOf(BALANCES, INCOME)).forEach { rows(it, invested = "****") }
        // What was put in isn't income.
        rows(setOf(INCOME), invested = "3,000.00")
    }

    @Test
    fun `five are all listed, and of six the latest four, over a chip that says how many there are`() {
        val six = YearsSample.FiveUpdates.run { history(moves, updates + update("2026-11-24", 2_410.0)) }

        rows(YearsSample.FiveUpdates).size shouldBe 5
        rows(six).map { it.substringBefore(" | ") } shouldBe
            listOf("Today, Nov 24", "Yesterday, Nov 23", "Sun, Nov 8", "Sun, Oct 18", "Show all 6")
        rows(six, whole = true).map { it.substringBefore(" | ") } shouldBe listOf(
            "Today, Nov 24", "Yesterday, Nov 23", "Sun, Nov 8", "Sun, Oct 18", "Sun, Sep 20", "Sun, Aug 30",
        )
    }

    private fun rows(account: ValueHistory, hiding: Set<AmountGroup>? = null, whole: Boolean = false) =
        rowsOf(hiding) {
            LazyColumn { valueEntries(account.entries(), "EUR", whole, onShowAll = {}, onOpen = {}) }
        }
}
