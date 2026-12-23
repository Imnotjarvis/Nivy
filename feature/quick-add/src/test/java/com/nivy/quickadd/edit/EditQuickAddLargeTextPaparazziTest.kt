package com.nivy.quickadd.edit

import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.OnPhonePage
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.rememberScrolledToEnd
import org.junit.Test

/**
 * The quick add editor in text twice as large on a phone 360 dp wide, in light: nothing on its rows is cut,
 * what they have goes under their names, and its last row scrolls clear of Save.
 */
class EditQuickAddLargeTextPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @Test
    fun `snapshot a quick add in large text`() = shot {
        Editor(LongTransfer)
    }

    @Test
    fun `snapshot a quick add in large text, scrolled to its end`() = shot {
        Editor(LongTransfer, scrollState = rememberScrolledToEnd())
    }

    private fun shot(page: OnPhonePage) {
        paparazzi.unsafeUpdateConfig(deviceConfig = LargeTextPhone)
        snapshot(PaparazziTheme.Light) { OnPhone(content = page) }
    }
}
