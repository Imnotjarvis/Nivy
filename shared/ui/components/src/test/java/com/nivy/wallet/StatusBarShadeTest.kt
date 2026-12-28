package com.nivy.wallet

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.glass.AppGlass
import com.nivy.design.utils.StatusBarDarkText
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.ui.theme.modal.NivyModal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage
import kotlin.math.abs

class StatusBarShadeTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Test
    fun `the fade protects the icons and leaves the rest of the screen alone`() {
        draw(Theme.LIGHT)
        assertTrue("Dark clock over black content", brightness(16) in 128..254)
        assertTrue(brightness(32) in 1 until brightness(16))
        assertEquals(0, brightness(48))

        draw(Theme.DARK)
        assertTrue("White clock over white content", brightness(16) in 1..115)
        assertTrue(brightness(32) in (brightness(16) + 1)..254)
        assertEquals(255, brightness(48))
    }

    @Test
    fun `a light account header can request dark icons in dark mode`() {
        draw(Theme.DARK, darkIcons = true)
        assertTrue(brightness(16) in 128..254)
    }

    @Test
    fun `under a dialog the page dims to its top, without a lighter band there`() = dimsToItsTop()

    @Test
    fun `under a glass dialog the page dims to its top, without a darker band there`() {
        AppGlass.level = 1f
        dimsToItsTop()
    }

    @After
    fun glassOff() {
        AppGlass.level = 0f
    }

    private fun dimsToItsTop() {
        listOf(Theme.LIGHT, Theme.DARK).forEach { theme ->
            // given an empty page, then a dialog over it, then another over that
            for (dialogs in 1..2) {
                // when
                paparazzi.snapshot {
                    WithNavigationBar(24.dp, statusBar = 32.dp) {
                        NivyPreview(theme = theme) {
                            repeat(dialogs) {
                                NivyModal(visible = true, dismiss = {}, primaryAction = {}) {}
                            }
                        }
                    }
                }

                // then
                val page = brightness(100)
                val apart = (0..100).maxOf { abs(brightness(it) - page) }
                assertTrue("$theme, $dialogs dialogs: $apart apart", apart <= 1)
                if (theme == Theme.LIGHT) assertTrue("The page is $page", page in 1..110)
            }
        }
    }

    private fun draw(theme: Theme, darkIcons: Boolean = theme == Theme.LIGHT) {
        paparazzi.snapshot {
            WithNavigationBar(24.dp, statusBar = 32.dp) {
                NivyPreview(theme = theme) {
                    if (darkIcons != (theme == Theme.LIGHT)) StatusBarDarkText(darkIcons)
                    val color = if (darkIcons) Color.Black else Color.White
                    Box(Modifier.fillMaxSize().background(color))
                }
            }
        }
    }

    private fun brightness(dp: Int) = frame.getRGB(0, (dp * PxPerDp).toInt()) and 0xFF
}
