package com.nivy.loans

import com.nivy.base.model.Theme
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import com.nivy.loans.loandetails.UI as LoanPage

/**
 * The page of a loan with a long name and millions left, on a phone 360 dp wide, in light alone: "Lent"
 * goes under the name and "left" under the figure, each of them whole.
 */
class LoanLongNamePaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a long name with millions left`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            NivyPreview(theme = Theme.LIGHT, timeProvider = LoanSamples.FixedTime) {
                LoanPage(
                    state = LoanSamples.pageState(
                        loan = LoanSamples.LongName.copy(amount = PositiveDouble.unsafe(1_234_567.0)),
                        records = emptyList(),
                    )
                )
            }
        }
    }
}
