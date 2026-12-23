package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.Typed
import com.nivy.ui.testing.rememberScrolledToEnd
import org.junit.Test

/**
 * The editor in text twice as large on a phone 360 dp wide, in light: nothing on its rows is cut, what
 * they have goes under their names, and its last row scrolls clear of Save.
 */
class EditTransactionLargeTextPaparazziTest :
    PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @Test
    fun `snapshot an expense in large text`() = shot {
        Editor(PaidByLongCard)
    }

    @Test
    fun `snapshot an expense in large text, scrolled to its end`() = shot {
        Editor(PaidByLongCard, scrollState = rememberScrolledToEnd())
    }

    @Test
    fun `snapshot a transfer in large text, scrolled to its end`() = shot {
        Editor(HolidayMoney, scrollState = rememberScrolledToEnd())
    }

    @Test
    fun `snapshot a new expense in large text as its amount is typed`() = shot {
        Editor(NewExpense.copy(amount = 0.0), screen = EditTransactionScreen(null, TransactionType.EXPENSE))
        Typed("12.50+30")
    }

    private fun shot(page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = LargeTextPhone)
        snapshot(PaparazziTheme.Light) { OnPhone(content = page) }
    }
}
