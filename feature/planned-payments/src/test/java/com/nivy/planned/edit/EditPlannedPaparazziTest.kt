package com.nivy.planned.edit

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.Typed
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The planned payment editor as it opens a new plan, with its amount being typed, with all but its schedule,
 * when there's nothing to save, and the rent, every month from December 1. In light and dark, in both color
 * modes.
 */
@RunWith(TestParameterInjector::class)
class EditPlannedPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a new plan with nothing set yet`() = shot {
        Editor(NewPlan, screen = BlankPlan)
    }

    // Opened with its account, it asks for its amount at once.
    @Test
    fun `snapshot a new plan as its amount is typed`() = shot {
        Editor(NewPlan, screen = BlankPlan.copy(accountId = SampleBank.id.value))
        Typed("950")
    }

    @Test
    fun `snapshot a plan without its date and interval yet`() = shot {
        Editor(WithoutSchedule)
    }

    @Test
    fun `snapshot a monthly plan without an end, added automatically`() = shot {
        Editor(SampleRent.copy(automatic = true))
    }

    private fun shot(page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(theme, minimal = colors == Colors.Minimal) {
            OnPhone(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, content = page)
        }
    }
}
