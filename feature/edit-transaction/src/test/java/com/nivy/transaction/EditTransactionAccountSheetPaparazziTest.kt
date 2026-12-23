package com.nivy.transaction

import app.cash.paparazzi.DeviceConfig
import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test

/**
 * The sheet the editor's account is chosen on, in light, besides the one with a card chosen
 * (EditTransactionPaparazziTest): the one a transfer goes to, without what the accounts hold while
 * balances are hidden, and with long names in text twice as large on a narrow phone.
 */
class EditTransactionAccountSheetPaparazziTest :
    PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @Test
    fun `snapshot the account sheet of where a transfer goes`() = shot {
        EditorSheet(HolidayMoney) { toAccount = true }
    }

    @Test
    fun `snapshot the account sheet while balances are hidden`() = shot {
        val hidden = SampleAccounts.map { it.copy(balance = null) }.toImmutableList()
        EditorSheet(SampleExpense.copy(accountChoices = hidden)) { payWith = true }
    }

    @Test
    fun `snapshot the account sheet with long names in large text`() = shot(LargeTextPhone) {
        EditorSheet(PaidByLongCard) { payWith = true }
    }

    private fun shot(phone: DeviceConfig = phoneAt2x(), page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(PaparazziTheme.Light) { OnPhone(content = page) }
    }
}
