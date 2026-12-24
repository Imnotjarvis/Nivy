package com.nivy.insights.scene.draw

import app.cash.paparazzi.DeviceConfig
import com.nivy.base.model.Theme
import com.nivy.data.insights.SavedTurn
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.utils.AmountPrivacy
import org.junit.After
import org.junit.Test

/**
 * A model's panels where room is short: with long names and amounts of seven digits, on a phone as wide as a Pixel 6
 * Pro, on one 320 dp wide, there also with the text twice as large; and the sample chat's with the text 1.3 times as
 * large, and while the app hides amounts, which leaves the charts as they are. No name or amount is cut or broken.
 */
class ScenePanelsRoomPaparazziTest : PaparazziScreenshotTest(useDeviceResolution = true) {
    @After
    fun showAmounts() {
        AmountPrivacy.hidden = false
    }

    @Test
    fun `snapshot long names and large amounts`() = panels(listOf(longAndLarge()), phoneAt2x(height = LongAndLarge))

    @Test
    fun `snapshot long names and large amounts on a narrow phone`() =
        panels(listOf(longAndLarge()), phoneAt2x(width = Narrow, height = NarrowPage), PaparazziTheme.Dark)

    @Test
    fun `snapshot long names and large amounts on a narrow phone with large text`() = panels(
        listOf(longAndLarge()),
        phoneAt2x(width = Narrow, height = LargeTextPage).copy(fontScale = 2f),
    )

    @Test
    fun `snapshot the sample chat's panels with larger text`() =
        panels(sampleChats(), phoneAt2x(height = LargerTextPage).copy(fontScale = 1.3f), PaparazziTheme.Dark)

    @Test
    fun `snapshot the sample chat's panels with amounts hidden`() {
        AmountPrivacy.hidden = true
        panels(sampleChats(), phoneAt2x(height = HiddenPage))
    }

    private fun panels(
        chats: List<List<SavedTurn>>,
        phone: DeviceConfig,
        theme: PaparazziTheme = PaparazziTheme.Light,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme) {
            DrawnPanels(chats, theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT)
        }
    }

    private companion object {
        // In pixels, two to a dp: 320 dp wide, and frames as tall as what they show.
        const val Narrow = 640
        const val LongAndLarge = 4_680
        const val NarrowPage = 5_430
        const val LargeTextPage = 10_430
        const val LargerTextPage = 4_830
        const val HiddenPage = 4_050
    }
}
