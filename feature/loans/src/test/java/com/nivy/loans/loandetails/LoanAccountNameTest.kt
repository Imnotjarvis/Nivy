package com.nivy.loans.loandetails

import com.nivy.base.model.LoanType
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.LaidOutTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.pure.loan.LoanProgress
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewLoan
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.floats.shouldBeGreaterThan
import org.junit.Test

/** A loan's account with a long name, by "Paid back" on the loan's page. */
class LoanAccountNameTest : LaidOutTest() {
    @Test
    fun `a long name is whole by Paid back, on a narrow phone and in large text`() {
        val loan = previewLoan("Car", amount = 1_300.0, color = Palette.Blue, type = LoanType.BORROW)
        for (textSize in listOf(1f, 1.3f, 2f)) {
            draw(width = 360, textSize) {
                NivyPreview {
                    Header(
                        loan = loan,
                        baseCurrency = "EUR",
                        progress = LoanProgress(total = 1_300.0, paid = 200.0, interestPaid = 50.0),
                        itemColor = Palette.Blue,
                        onEditLoan = {},
                        onDeleteLoan = {},
                        selectedLoanAccount = previewAccount(LongName, color = Palette.Green, currency = "EUR"),
                        onAddRecord = {},
                    )
                }
            }
            withClue("$textSize times the text") {
                drawn() shouldContainAll listOf("Paid back", LongName)
                cut().shouldBeEmpty()
                overlapping().shouldBeEmpty()
            }
            // Under it in the largest text, where one of its words has no room beside it.
            if (textSize == 2f) level(LongName) shouldBeGreaterThan level("Paid back")
        }
    }

    private companion object {
        const val LongName = "Joint household account at the bank"
    }
}
