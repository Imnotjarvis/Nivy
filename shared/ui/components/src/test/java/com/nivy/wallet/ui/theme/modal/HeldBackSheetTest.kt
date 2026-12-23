package com.nivy.wallet.ui.theme.modal

import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.CardDark
import com.nivy.design.system.colors.TrueBlack
import com.nivy.design.system.colors.White
import com.nivy.design.system.shapes.AppCornerRadius
import com.nivy.ui.testing.TestBack
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import io.kotest.assertions.withClue
import io.kotest.matchers.ints.shouldBeInRange
import io.kotest.matchers.ints.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * Back held on a dialog: its sheet draws in from the screen's sides and comes down a little, with its
 * color down to the screen's bottom, and closes from there once it's let go. Over a page of one plain
 * color, read from the pixels: at rest the sheet takes the last 400 dp of a screen of 411 by 891.
 */
class HeldBackSheetTest {
    private var open by mutableStateOf(true)
    private val back = TestBack()
    private lateinit var frame: BufferedImage

    @get:Rule
    val paparazzi = measuringPaparazzi { frame = it }

    @Before
    fun setup() {
        AppCornerRadius.setting = 24.dp
    }

    @After
    fun tearDown() {
        AppCornerRadius.setting = null
    }

    @Test
    fun `held, the sheet is 48 dp narrower and 24 dp lower, down to the screen's bottom`() {
        play(Theme.LIGHT) {
            at(x = 1, y = 890) shouldLookLike White
            at(x = 200, y = 493) shouldLookLike White

            back.hold(1f)
            rest()

            listOf(600, 800, 889).forEach { y ->
                at(x = 22, y) shouldLookLike Dimmed
                at(x = 26, y) shouldLookLike White
                at(x = 385, y) shouldLookLike White
                at(x = 389, y) shouldLookLike Dimmed
            }
            at(x = 200, y = 513) shouldLookLike Dimmed
            at(x = 200, y = 517) shouldLookLike White
        }
    }

    @Test
    fun `in dark, the line along its top goes on down its sides`() {
        play(Theme.DARK) {
            at(x = 1, y = 700) shouldLookLike TrueBlack

            back.hold(1f)
            rest()

            listOf(600, 800, 889).forEach { y ->
                at(x = 22, y) shouldLookLike Dimmed
                at(x = 25, y) shouldLookLike CardDark
                at(x = 28, y) shouldLookLike TrueBlack
                at(x = 383, y) shouldLookLike TrueBlack
                at(x = 386, y) shouldLookLike CardDark
                at(x = 389, y) shouldLookLike Dimmed
            }
            at(x = 200, y = 516) shouldLookLike CardDark
        }
    }

    @Test
    fun `in dark, a sheet as tall as the screen has its line down to the bottom too`() {
        content = 2_000.dp
        play(Theme.DARK) {
            back.hold(1f)
            rest()

            listOf(100, 500, 889).forEach { y ->
                at(x = 25, y) shouldLookLike CardDark
                at(x = 386, y) shouldLookLike CardDark
            }
            at(x = 200, y = 49) shouldLookLike CardDark
        }
    }

    @Test
    fun `in dark, with square corners, the line is all round its top too`() {
        AppCornerRadius.setting = 0.dp
        play(Theme.DARK) {
            at(x = 200, y = 492) shouldLookLike CardDark

            back.hold(1f)
            rest()

            at(x = 200, y = 516) shouldLookLike CardDark
            listOf(516, 520, 889).forEach { y ->
                at(x = 25, y) shouldLookLike CardDark
                at(x = 386, y) shouldLookLike CardDark
            }
        }
    }

    @Test
    fun `let go, it closes in 150 ms, from where it was held`() {
        play(Theme.LIGHT) {
            back.hold(1f)
            rest()

            back.letGo()
            open shouldBe false
            var frames = 0
            while (colorDistance(at(x = 200, y = 700), PageColor.toArgb()) > 0) {
                withClue("its side, $frames frames into closing") { at(x = 10, y = 700) shouldNotLookLike White }
                withFrameNanos {}
                frames++
            }
            withClue("closed, in frames of 20 ms") { frames shouldBeInRange 7..9 }
        }
    }

    @Test
    fun `carried back to the edge, it's in its place`() {
        play(Theme.LIGHT) {
            back.hold(1f)
            rest()

            back.carryBack()
            rest()

            open shouldBe true
            at(x = 1, y = 700) shouldLookLike White
            at(x = 200, y = 493) shouldLookLike White
        }
    }

    @Test
    fun `a dialog that only waits takes Back, and settles back into its place`() {
        stays = true
        play(Theme.LIGHT) {
            back.hold(1f)
            rest()

            // It waits a moment to be closed, then settles.
            back.letGo()
            rest()
            rest()

            back.left shouldBe 0
            at(x = 1, y = 700) shouldLookLike White
        }
    }

    private var stays = false
    private var content = 400.dp

    // Shows the dialog over its page, and plays [steps] once it's open.
    private fun play(theme: Theme, steps: suspend () -> Unit) {
        var done = false
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        paparazzi.gif(start = 0, end = PlayMillis, fps = Fps) {
            LaunchedEffect(Unit) {
                rest()
                steps()
                done = true
            }
            CompositionLocalProvider(LocalOnBackPressedDispatcherOwner provides back) {
                NivyPreview(theme = theme) {
                    Box(Modifier.fillMaxSize().background(PageColor)) {
                        NivyModal(
                            visible = open,
                            dismiss = { open = stays },
                            primaryAction = {},
                            closable = false,
                            includeActionsRowPadding = false,
                        ) {
                            Spacer(Modifier.height(content))
                        }
                    }
                }
            }
        }
        withClue("the steps were done by the last frame") { done shouldBe true }
    }

    private suspend fun rest() = repeat(RestFrames) { withFrameNanos {} }

    // The last frame's pixel, [x] and [y] in dp.
    private fun at(x: Int, y: Int): Int = frame.getRGB(x * 2, y * 2)

    private infix fun Int.shouldLookLike(color: Color) = withClue(hex() + ", for " + color.toArgb().hex()) {
        colorDistance(this, color.toArgb()) shouldBeLessThan Rounding
    }

    private infix fun Int.shouldNotLookLike(color: Color) = withClue(hex()) {
        (colorDistance(this, color.toArgb()) < Rounding) shouldBe false
    }

    private fun Int.hex() = "#%06X".format(this and 0xFFFFFF)

    private companion object {
        val PageColor = Color(0xFF40C040)

        // 60% black over it.
        val Dimmed = Color(0xFF1A4D1A)

        const val Fps = 50
        const val RestFrames = 16
        const val PlayMillis = 2_000L
        const val Rounding = 12
    }
}
