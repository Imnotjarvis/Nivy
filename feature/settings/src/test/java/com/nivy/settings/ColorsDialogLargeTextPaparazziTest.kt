package com.nivy.settings

import com.nivy.ui.testing.LargeTextPhone
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test

/** The Colors dialog on a narrow phone with its text twice as large: one choice a row, each name whole. */
class ColorsDialogLargeTextPaparazziTest : PaparazziScreenshotTest(showSystemUi = false) {
    @Test
    fun `snapshot the colors dialog in large text`() {
        paparazzi.unsafeUpdateConfig(deviceConfig = LargeTextPhone)
        snapshot(PaparazziTheme.Light) {
            NivyPreview {
                ChooseColorsModal(visible = true, dismiss = {}, onChoosePalette = {}, onChooseMinimal = {})
            }
        }
    }
}
