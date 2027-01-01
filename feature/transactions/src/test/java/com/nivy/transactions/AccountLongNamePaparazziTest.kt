package com.nivy.transactions

import com.nivy.base.model.Theme
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test

/**
 * The page of an account with a long name and millions in it, left out of the balance, on a phone 360 dp
 * wide, in light alone: "(excluded)" goes under the name, and the figure stays on its line.
 */
class AccountLongNamePaparazziTest : PaparazziScreenshotTest() {
    @Test
    fun `snapshot a long name left out of the balance, with millions`() {
        val account = PageSample.Bank.copy(
            name = NotBlankTrimmedString.unsafe("Deposit for the flat in Lisbon"),
            includeInBalance = false,
        )
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) {
            NivyPreview(theme = Theme.LIGHT, timeProvider = PageSample.Today24) {
                NivyMaterial3Preview(false) {
                    val content = PageSample.Content.copy(account = account, balance = 1_234_567.0)
                    SamplePage(PageSample.State.copy(content = content))
                }
            }
        }
    }
}
