package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nivy.design.utils.keyboardHeight
import com.nivy.design.utils.uncoveredNavigationBar
import com.nivy.ui.testing.PhoneWindow
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.delay
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * How far over the phone's navigation bar, 24 dp tall, or over its keyboard the message over a page stands: in
 * one place on every page, but for one with something of its own at its foot, where it's just over that.
 */
class BottomBarMessagePlaceTest {
    private val frames = mutableListOf<BufferedImage>()
    private var message = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Test
    fun `on a page with nothing at its foot it's clear of the bottom bar, or just over the keyboard`() {
        // when
        draw { Page() }

        // then
        overTheScreensEdge() shouldBe apart(NavigationBar + 92.0)

        // when
        draw(keyboard = Keyboard) { Page() }

        // then
        overTheScreensEdge() shouldBe apart(Keyboard.value + 12.0)
    }

    @Test
    fun `on a page with a box at its foot it's just over the box, with the keyboard open too`() {
        listOf(40.dp, 128.dp, 300.dp).forEach { height ->
            // when
            draw { Page(box = height) }

            // then: the box is 8 dp over the navigation bar
            overTheScreensEdge() shouldBe apart(NavigationBar + 8.0 + height.value + 12.0)

            // when
            draw(keyboard = Keyboard) { Page(box = height) }

            // then
            overTheScreensEdge() shouldBe apart(Keyboard.value + 8.0 + height.value + 12.0)
        }
    }

    @Test
    fun `it follows the box as it grows, and is where it is on every page once the box is gone`() {
        // when
        draw {
            var box by remember { mutableStateOf<Dp?>(128.dp) }
            LaunchedEffect(Unit) {
                delay(StepMillis)
                box = 200.dp
                delay(StepMillis)
                box = null
            }
            Page(box)
        }

        // then
        frames.map { it.overTheScreensEdge() }.distinct().map { it.toInt() } shouldBe listOf(
            NavigationBar + 8 + 128 + 12,
            NavigationBar + 8 + 200 + 12,
            NavigationBar + 92,
        )
    }

    // A page with a [box] at its foot, or with nothing there, and the message over it.
    @Composable
    private fun Page(box: Dp? = null) {
        message = MaterialTheme.colorScheme.onSurface.toArgb()
        val foot = remember { PageFoot() }
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            if (box != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp + keyboardHeight() + uncoveredNavigationBar())
                        .pageFoot(foot, above = 8.dp)
                        .fillMaxWidth()
                        .height(box)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            BottomBarMessage(visible = true, text = "Chat cleared", action = "Undo", onAction = {}, foot = foot)
        }
    }

    private fun draw(keyboard: Dp = 0.dp, page: @Composable () -> Unit) {
        frames.clear()
        paparazzi.gif(start = 0, end = 3 * StepMillis, fps = FramesPerSecond) {
            PhoneWindow(keyboard) { NivyPreview { page() } }
        }
    }

    private fun overTheScreensEdge(): Double = frames.last().overTheScreensEdge()

    // How far the message's foot is from the screen's, in dp: the last row of its color, down the middle of the
    // screen, between its words and Undo.
    private fun BufferedImage.overTheScreensEdge(): Double {
        val foot = (0 until height).last { y -> getRGB(width / 2, y) == message }
        return (height - 1 - foot) / PxPerDp
    }

    // To a pixel or so, as each distance is rounded to one.
    private fun apart(dp: Double) = dp.plusOrMinus(0.5)

    private companion object {
        const val NavigationBar = 24
        val Keyboard = 300.dp
        const val StepMillis = 200L
        const val FramesPerSecond = 20
    }
}
