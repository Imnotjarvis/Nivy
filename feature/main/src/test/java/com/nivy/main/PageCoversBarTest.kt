package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.motion.CoveredDimAlpha
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.home.MoreMenu
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.modal.NivyModal
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage

/**
 * What a page opens over itself is over the bottom bar too: a dialog covers the bar, and Home's
 * menu dims it with the page. Drawn as the main screen draws them, the pages and then the bar, and
 * measured where the bar is, in each of its styles: the island's tabs are drawn over the add menu's
 * panel, still under what a page opens.
 */
@RunWith(TestParameterInjector::class)
class PageCoversBarTest(
    @TestParameter
    private val style: BottomBarStyle,
) {
    private val frames = mutableListOf<BufferedImage>()

    @get:Rule
    val paparazzi = measuringPaparazzi { frames += it }

    @Before
    fun setStyle() {
        AppBottomBar.style = style
    }

    @After
    fun resetStyle() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `a page's dialog covers the bar`() {
        // when
        draw { Pages { Dialog() } }
        draw { Dialog() }

        // then
        val (underBar, alone) = frames
        val showing = bar().count { (x, y) -> colorDistance(underBar.getRGB(x, y), alone.getRGB(x, y)) > Same }
        assertEquals("pixels of the bar showing through the dialog", 0, showing)
    }

    @Test
    fun `Home's menu dims the bar`() {
        // when
        draw { Pages { MoreMenu(expanded = true, headerExpanded = true, setExpanded = {}) } }
        draw { Pages {} }

        // then
        val (dimmed, plain) = frames
        val bright = bar().count { (x, y) -> colorDistance(dimmed.getRGB(x, y), plain.getRGB(x, y).dimmed()) > Same }
        assertEquals("pixels of the bar as bright as without the menu", 0, bright)
    }

    private fun draw(content: @Composable BoxWithConstraintsScope.() -> Unit) =
        paparazzi.snapshot { NivyPreview(theme = Theme.LIGHT, content = content) }

    // Home's page, as big as the screen, with what [cover] opens over it, and the bar after it.
    @Composable
    private fun BoxWithConstraintsScope.Pages(cover: @Composable BoxWithConstraintsScope.() -> Unit) {
        TabPages(MainTab.HOME) { _, content ->
            Spacer(content.fillMaxSize())
            cover()
        }
        SampleBottomBar()
    }

    @Composable
    private fun BoxWithConstraintsScope.Dialog() =
        NivyModal(id = null, visible = true, dismiss = {}, primaryAction = {}) {
            Spacer(Modifier.height(DialogHeight.dp))
        }

    // The bar's pixels: the screen's bottom, as tall as the bar and, on the island, its margin below
    // it, every fourth one each way.
    private fun bar(): List<Pair<Int, Int>> {
        val frame = frames.first()
        val height = if (style == BottomBarStyle.ISLAND) BarHeight + IslandMargin else BarHeight
        val top = frame.height - (height * PxPerDp).toInt()
        return (0 until frame.width step Step).flatMap { x -> (top until frame.height step Step).map { y -> x to y } }
    }

    // A pixel under the dim that what covers a page lays over it.
    private fun Int.dimmed(): Int =
        listOf(16, 8, 0).fold(0) { color, shift ->
            color or (((this shr shift and 0xFF) * (1 - CoveredDimAlpha)).toInt() shl shift)
        }
}

// The bar's height, the island's margin under it, and a dialog's content tall enough to be a sheet
// over part of the page.
private const val BarHeight = 80
private const val IslandMargin = 8
private const val DialogHeight = 200

// Every fourth pixel is measured; a channels' sum under which two pixels are the same, rounding
// and all.
private const val Step = 4
private const val Same = 12
