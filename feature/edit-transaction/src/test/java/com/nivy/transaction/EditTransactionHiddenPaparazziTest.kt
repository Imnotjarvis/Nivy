package com.nivy.transaction

import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/** A saved transfer's page while amounts are hidden, in light: both its amounts, not its rate. */
class EditTransactionHiddenPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot a transfer with its amounts hidden`() {
        AmountPrivacy.hidden = true
        paparazzi.unsafeUpdateConfig(deviceConfig = NarrowPhone)
        snapshot(PaparazziTheme.Light) { OnPhone { Editor(HolidayMoney) } }
    }
}
