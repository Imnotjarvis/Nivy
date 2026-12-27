package com.nivy.insights.scene.draw

import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.data.insights.SavedTurn
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The panels a model puts together, alone on the page's color, in light and dark, in both color modes: those of the
 * sample chat's four answers (where November's income went, as streams, with a link; what lifted November over
 * October, a step for each change over two figures; shopping with a cap, its savings over the months ahead against
 * things as now, over its slider; the same with a trip in March), and the other parts (what each hundred of November
 * went on, and what moved since October, the two views of a choice; savings with nothing to set them against; and
 * Nivy's own panel of income beside spending over a flow with a legend and a note). Drawn at twice the size of a dp
 * on a phone as wide as a Pixel 6 Pro, in a frame as tall as they are.
 */
@RunWith(TestParameterInjector::class)
class ScenePanelsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the sample chat's panels`() = panels(sampleChats(), height = SampleChat)

    @Test
    fun `snapshot the other parts`() = panels(twoViews() + listOf(bike(), yearInParts()), height = OtherParts)

    private fun panels(chats: List<List<SavedTurn>>, height: Int) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x(height = height))
        snapshot(theme, minimal = colors == Colors.Minimal) {
            DrawnPanels(chats, theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT)
        }
    }

    private companion object {
        // In pixels, two to a dp.
        const val SampleChat = 4_050
        const val OtherParts = 4_410
    }
}
