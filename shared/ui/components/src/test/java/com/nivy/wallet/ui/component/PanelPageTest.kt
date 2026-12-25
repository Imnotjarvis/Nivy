package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.nivy.design.system.NivyMaterial3Theme
import com.nivy.ui.testing.measuringPaparazzi
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

class PanelPageTest {
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    // Both are drawn while one opens, closes or is held back, and a Material3 screen gets no Surface.
    @Test
    fun `the page beneath doesn't show through it`() {
        // when
        paparazzi.snapshot {
            NivyMaterial3Theme(dark = false) {
                Box(Modifier.fillMaxSize().background(Color.Red)) {
                    PanelPage(title = "Payments from notifications") {}
                }
            }
        }

        // then
        val pixels = with(frame) { getRGB(0, 0, width, height, null, 0, width) }
        pixels.count { it == Color.Red.toArgb() } shouldBe 0
    }
}
