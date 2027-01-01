package com.nivy.loans

import com.nivy.data.model.LoanId
import com.nivy.loans.loan.UI
import com.nivy.navigation.LoansScreen
import com.nivy.ui.testing.BackToPageTest
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import org.junit.Test
import java.util.UUID

/** Where the loans are, how far down and folded or not, once a loan's page is gone back from. */
class LoansBackTest : BackToPageTest() {
    // One open, and enough paid back to scroll once they're unfolded.
    private val state = LoanSamples.listState(
        open = listOf(LoanSamples.CarShown),
        paidBack = (1L..8L).map {
            LoanSamples.BikeShown.copy(loan = LoanSamples.Bike.copy(id = LoanId(UUID(1, it))))
        },
    )

    @Test
    fun `back from a loan paid back, the list is where it was left, unfolded`() {
        foundWhereItWasLeft(
            screen = LoansScreen,
            timeProvider = LoanSamples.FixedTime,
            first = tap("Paid back"),
            open = tap("Bike"),
        ) {
            UI(state = state)
        }

        words shouldContain "Bike"
    }

    @Test
    fun `opened anew, the list is at its top, folded`() {
        startsAtItsTop(LoansScreen, timeProvider = LoanSamples.FixedTime, first = tap("Paid back")) {
            UI(state = state)
        }

        words shouldContain "Car"
        words shouldNotContain "Bike"
    }
}
