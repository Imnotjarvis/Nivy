package com.nivy.settings

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.ColorMode
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(TestParameterInjector::class)
class BottomBarStylePaparazziTest : PaparazziScreenshotTest(showSystemUi = false) {
    enum class Look(val theme: Theme, val minimal: Boolean = false) {
        Light(Theme.LIGHT),
        Dark(Theme.DARK),
        LightMinimal(Theme.LIGHT, minimal = true),
        DarkMinimal(Theme.DARK, minimal = true),
        Amoled(Theme.AMOLED_DARK),
    }

    @Test
    fun `snapshot the bottom bar style chooser`(@TestParameter look: Look) {
        ColorMode.minimal = look.minimal
        try {
            paparazzi.snapshot {
                NivyPreview(look.theme) {
                    ChooseBottomBarStyleModal(
                        visible = true,
                        selected = if (look.minimal) BottomBarStyle.CLASSIC else BottomBarStyle.PILL,
                        dismiss = {},
                        onSelect = {},
                    )
                }
            }
        } finally {
            ColorMode.minimal = false
        }
    }
}
