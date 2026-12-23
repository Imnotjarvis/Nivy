package com.nivy.quickadd.edit

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The quick add editor of a lunch of any amount, of a coffee paid by card, and as it asks for a new one's
 * amount, which can be left empty. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class EditQuickAddPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a quick add of any amount`() = shot {
        Editor(SampleLunch)
    }

    @Test
    fun `snapshot a quick add paid by card`() = shot {
        Editor(PaidByCard)
    }

    // Opened with its account, it asks for its amount at once.
    @Test
    fun `snapshot a new quick add with its amount left empty`() = shot {
        Editor(NewQuickAdd, screen = BlankQuickAdd.copy(accountId = SampleBank.id.value))
    }

    private fun shot(page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(theme, minimal = colors == Colors.Minimal) {
            OnPhone(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT, content = page)
        }
    }
}
