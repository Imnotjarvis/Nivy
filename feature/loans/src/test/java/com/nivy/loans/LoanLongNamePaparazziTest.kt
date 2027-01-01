package com.nivy.loans

import com.nivy.base.model.Theme
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.Palette
import com.nivy.loans.loandetails.LoanDetailsScreenState
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import org.junit.Test
import com.nivy.loans.loandetails.UI as LoanPage

/**
 * The page of a loan with a long name and millions left, on a phone 360 dp wide, in light alone: "Lent"
 * goes under the name and "left" under the figure, each of them whole. And an account with a long name,
 * whole on two lines beside "Paid back".
 */
class LoanLongNamePaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a long name with millions left`() = page(
        LoanSamples.pageState(
            loan = LoanSamples.LongName.copy(amount = PositiveDouble.unsafe(1_234_567.0)),
            records = emptyList(),
        )
    )

    @Test
    fun `snapshot an account's long name`() = page(
        LoanSamples.pageState(LoanSamples.Car, LoanSamples.CarRecords).copy(
            selectedLoanAccount = previewAccount(
                "Joint household account at the bank",
                color = Palette.Green,
                currency = "EUR",
            )
        )
    )

    private fun page(state: LoanDetailsScreenState) {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            NivyPreview(theme = Theme.LIGHT, timeProvider = LoanSamples.FixedTime) {
                LoanPage(state = state)
            }
        }
    }
}
