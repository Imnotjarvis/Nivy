package com.nivy.transaction

import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.Typed
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.utils.AppNumberFormat
import org.junit.After
import org.junit.Test

/**
 * What the editor's number keys make of what's typed, in light: a sum with what it comes to, also with a
 * decimal comma, a transfer's amount with what the other account receives of it, and the transfer's rate, on
 * a keypad of its own.
 */
class EditTransactionTypedPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `snapshot a new expense as a sum is typed`() = shot {
        Editor(NewExpense.copy(amount = 0.0), screen = EditTransactionScreen(null, TransactionType.EXPENSE))
        Typed("12.50+30")
    }

    @Test
    fun `snapshot a new expense as a sum is typed with a decimal comma`() {
        AppNumberFormat.chosen = NumberDisplayFormat.COMMA
        shot {
            Editor(NewExpense.copy(amount = 0.0), screen = EditTransactionScreen(null, TransactionType.EXPENSE))
            Typed("12.50+30")
        }
    }

    @Test
    fun `snapshot a transfer as its amount is typed`() = shot {
        Editor(
            HolidayMoney.copy(initialTitle = null, amount = 0.0, dateTime = null, repeatable = false),
            screen = EditTransactionScreen(null, TransactionType.TRANSFER),
        )
        Typed("50")
    }

    @Test
    fun `snapshot the rate's keypad`() = shot {
        EditorSheet(HolidayMoney) { exchangeRate = true }
    }

    private fun shot(page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(PaparazziTheme.Light) { OnPhone(content = page) }
    }
}
