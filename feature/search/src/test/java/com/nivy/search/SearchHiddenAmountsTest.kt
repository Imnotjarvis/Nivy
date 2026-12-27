package com.nivy.search

import io.kotest.assertions.withClue
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * Search's results with their amounts hidden: none can be read in their totals or their rows; with only
 * the income or the spending hidden, the other's can.
 */
class SearchHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read in the results or their totals`() {
        listOf(SearchSample.Salary, SearchSample.Restaurant).forEach { results ->
            // when
            val left = amountsLeftIn(results)

            // then
            left shouldBe emptySet()
            said shouldContain "**** EUR"
        }
    }

    @Test
    fun `the income and the spending found each hide by themselves`() {
        mapOf(
            setOf(AmountGroup.BALANCES) to Salaries + Dinners,
            setOf(AmountGroup.INCOME) to Dinners,
            setOf(AmountGroup.SPENDING) to Salaries,
            setOf(AmountGroup.BALANCES, AmountGroup.INCOME) to Dinners,
        ).forEach { (hidden, shown) ->
            // when
            val left = listOf(SearchSample.Salary, SearchSample.Restaurant).flatMap { amountsLeftIn(it, hidden) }

            // then
            left.toSet() shouldBe shown
        }
    }

    @Test
    fun `found by their account's name, what they come to tells its balance, and hides with any`() {
        // given: all that came into the account and went out of it
        val bank = SearchSample.Salary.copy(searchQuery = " main BANK ")

        AmountGroup.entries.forEach { group ->
            // when
            val left = amountsLeftIn(bank, hiding = setOf(group))

            // then: the rows still hide by themselves
            withClue(group) {
                left shouldBe if (group == AmountGroup.INCOME) emptySet() else Salaries - "18,000.00 EUR"
            }
        }
    }

    private fun amountsLeftIn(results: SearchState, hiding: Set<AmountGroup> = AmountGroup.All): Set<String> =
        amountsLeftOn(hiding = hiding) {
            NivyPreview(timeProvider = SearchSample.November18) {
                SearchUi(uiState = results, focusSearch = false, onEvent = {})
            }
        }

    private companion object {
        // In the totals, over Upcoming and over the days, and on the rows.
        val Salaries = setOf("18,000.00 EUR", "64,800.00 EUR", "+1,800.00 EUR")
        val Dinners = setOf(
            "186.40 EUR",
            "-24.50 EUR",
            "-31.80 EUR",
            "-18.00 EUR",
            "-42.20 EUR",
            "-27.90 EUR",
            "-22.40 EUR",
            "-19.60 EUR",
        )
    }
}
