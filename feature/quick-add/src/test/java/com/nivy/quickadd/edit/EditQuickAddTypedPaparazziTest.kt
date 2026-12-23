package com.nivy.quickadd.edit

import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.Typed
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test

/** The quick add editor as a new one's amount is typed, in light. */
class EditQuickAddTypedPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {

    @Test
    fun `snapshot a new quick add as its amount is typed`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        snapshot(PaparazziTheme.Light) {
            OnPhone {
                Editor(NewQuickAdd, screen = BlankQuickAdd.copy(accountId = SampleBank.id.value))
                Typed("3.50")
            }
        }
    }
}
