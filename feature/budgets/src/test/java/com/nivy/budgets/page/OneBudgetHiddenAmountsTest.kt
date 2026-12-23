package com.nivy.budgets.page

import androidx.compose.foundation.lazy.rememberLazyListState
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.ui.component.Breakdown
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.Test

/** A budget's page with the amounts hidden: none can be read, and its shares and its months stay. */
class OneBudgetHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on a month's page, within its limit, over it, or by account`() {
        val fromTwo = Food + spent("2026-11-07", 38.0, EatingOut, "Pizza night", account = Cash)
        listOf(
            loadedPage(),
            loadedPage(budget = foodBudget(amount = 300.0)),
            loadedPage(transactions = fromTwo, breakdown = Breakdown.Accounts),
        ).forEach { state ->
            // when
            val left = amountsLeftOn { OnNovember12 { UI(state) } }

            // then
            left shouldBe emptySet()
            said shouldContainAll listOf("Hidden", "Of **** EUR", "**** EUR")
        }
    }

    @Test
    fun `nor over six months`() {
        // when
        val left = amountsLeftOn { OnNovember12 { UI(loadedPage(period = dates("2026-06-01", "2026-11-30"))) } }

        // then
        left shouldBe emptySet()
        words shouldContain "****\u00A0EUR a month"
    }

    @Test
    fun `nor in the header, once the total has scrolled away`() {
        // when: on a phone, at the page's end
        val left = amountsLeftOn(phone = phoneAt2x()) {
            OnNovember12 { UI(loadedPage(), listState = rememberLazyListState(initialFirstVisibleItemIndex = 100)) }
        }

        // then
        left shouldBe emptySet()
        said shouldContain "Hidden"
    }
}
