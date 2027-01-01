package com.nivy.planned.edit

import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.IntervalType
import com.nivy.base.model.Theme
import com.nivy.ui.testing.NarrowPhone
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The planned payment editor of a monthly plan that ends, paid by card and added automatically too,
 * of one every 2 weeks, of a one-time plan and of a planned transfer, and at 360 dp.
 */
@RunWith(TestParameterInjector::class)
class EditPlannedSchedulePaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a monthly plan with an end date`() = shot {
        Editor(SampleRent.copy(endDate = November30))
    }

    @Test
    fun `snapshot a monthly plan with an end date, a card and automatic on`() = shot {
        Editor(PaidByCard)
    }

    @Test
    fun `snapshot a plan every 2 weeks`() = shot {
        Editor(
            SampleRent.copy(intervalN = 2, intervalType = IntervalType.WEEK)
                .withForm { copy(initialTitle = "Cleaning", amount = 60.0) }
        )
    }

    @Test
    fun `snapshot a one-time plan`() = shot {
        Editor(Deposit)
    }

    // On a phone 360 dp wide, as many are.
    @Test
    fun `snapshot a monthly plan with an end date on a narrow phone`() = shot(phone = NarrowPhone) {
        Editor(PaidByCard)
    }

    @Test
    fun `snapshot a planned transfer`() = shot {
        Editor(ToSavings)
    }

    private fun shot(phone: DeviceConfig = phoneAt2x(), page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            OnPhone(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, content = page)
        }
    }
}
