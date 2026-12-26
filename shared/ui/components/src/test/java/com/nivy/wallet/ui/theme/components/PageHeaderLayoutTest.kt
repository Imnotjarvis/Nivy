package com.nivy.wallet.ui.theme.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.toSize
import app.cash.paparazzi.DeviceConfig
import com.nivy.ui.R
import com.nivy.ui.testing.HeaderSide
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.assertPageHeader
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import io.kotest.matchers.floats.plusOrMinus
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.floats.shouldBeLessThan
import io.kotest.matchers.shouldBe
import org.junit.Rule
import org.junit.Test
import java.awt.image.BufferedImage

/**
 * A page's header: its arrow, its title and what's at its end on one row, wherever they fit; a longer
 * title going on onto a second line, or, a word of it having no room beside the buttons, under them;
 * and, once the page's figure has scrolled away, that figure in the title's place. In dp.
 */
class PageHeaderLayoutTest {
    private lateinit var root: RootForTest
    private lateinit var frame: BufferedImage
    private var nodes = emptyList<Pair<SemanticsNode, Rect>>()

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        // Where each is, read while the frame is up.
        nodes = root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).map { it to it.place() }
    }

    @Test
    fun `the arrow and the title are drawn where every page has them`() {
        // when
        draw { PageHeader(title = "Transfers", onBack = {}) { Buttons(1) } }

        // then
        frame.assertPageHeader(buttonSide = HeaderSide.Start)
        header() shouldBe Rect(left = 0f, top = 0f, right = width(), bottom = 68f)
    }

    @Test
    fun `a tab's title starts at the page's edge, its button at the end`() {
        // when
        draw { PageHeader(title = "Trends") { Buttons(1) } }

        // then
        frame.assertPageHeader(buttonSide = HeaderSide.End)
    }

    @Test
    fun `right to left, the arrow is at the right`() {
        // when
        draw(direction = LayoutDirection.Rtl) { PageHeader(title = "Loans", onBack = {}) { Buttons(1) } }

        // then
        arrow().right shouldBe (width() - 24f plusOrMinus Pixel)
        title().right shouldBe (arrow().left - 16f plusOrMinus Pixel)
        button(0).left shouldBe (24f plusOrMinus Pixel)
    }

    @Test
    fun `a title with two buttons keeps its line on a phone 360 dp wide, closer to the arrow`() {
        // when: the longest title with two buttons
        draw(Narrow) { PageHeader(title = "Categories", onBack = {}) { Buttons(2) } }

        // then
        title().left shouldBe (arrow().right + 12f plusOrMinus Pixel)
        title().center.y shouldBe (arrow().center.y plusOrMinus Pixel)
        title().height shouldBeLessThan 48f
        button(1).right shouldBe (width() - 24f plusOrMinus Pixel)
        button(1).left shouldBe (button(0).right + 8f plusOrMinus Pixel)
    }

    @Test
    fun `a long title goes on onto a second line, the first where a short one is`() {
        // given
        draw { PageHeader(title = "Insurance", onBack = {}) }
        val short = title()

        // when
        draw { PageHeader(title = "Insurance, taxes and other bills", onBack = {}) }

        // then
        title().topLeft shouldBe short.topLeft
        title().height shouldBe (2 * short.height plusOrMinus Pixel)
        header().bottom shouldBe (title().bottom plusOrMinus Pixel)
        arrow() shouldBe Rect(left = 24f, top = 20f, right = 72f, bottom = 68f)
    }

    @Test
    fun `a long title comes closer to the arrow only where that saves it a line`() {
        // when: two lines, but three with the usual gap
        draw { PageHeader(title = "1,246 of 1,248 transactions imported", onBack = {}) }

        // then
        title().left shouldBe (arrow().right + 12f plusOrMinus Pixel)
        val twoLines = title().height

        // when: two lines either way
        draw { PageHeader(title = "Insurance, taxes and other bills", onBack = {}) }

        // then
        title().left shouldBe (arrow().right + 16f plusOrMinus Pixel)
        title().height shouldBe twoLines
    }

    @Test
    fun `a word with no room beside the buttons goes under them, across the page`() {
        // when
        draw(Narrow.copy(fontScale = 2f)) { PageHeader(title = "Categories", onBack = {}) { Buttons(2) } }

        // then
        title().left shouldBe 24f
        title().top shouldBe (arrow().bottom + 8f plusOrMinus Pixel)
        header().bottom shouldBe (title().bottom plusOrMinus Pixel)
        button(1).top shouldBe arrow().top
    }

    @Test
    fun `words at the end wrap before the title does`() {
        // when: Settings' version, too long to go beside its title on one line
        draw(Narrow) { PageHeader(title = "Settings", onBack = {}) { Text(Version, Modifier.testTag("button_0")) } }

        // then
        title().center.y shouldBe (arrow().center.y plusOrMinus Pixel)
        title().height shouldBeLessThan 48f
        button(0).left shouldBeGreaterThan title().right
        button(0).center.y shouldBe (arrow().center.y plusOrMinus Pixel)
    }

    @Test
    fun `once folded, the figure takes the title's place in a header as tall`() {
        // given
        draw { Expenses(folded = false) }
        val open = header()
        has("Spent 1,234.00 EUR") shouldBe false

        // when
        draw { Expenses(folded = true) }

        // then: the title stays there for its height, not drawn
        header() shouldBe open
        val figure = nodes.single { it.first.reads("Spent 1,234.00 EUR") }.second
        figure.left shouldBe 88f
        figure.center.y shouldBe (arrow().center.y plusOrMinus Pixel)
    }

    @Composable
    private fun Expenses(folded: Boolean) {
        PageHeader(title = "Expenses", onBack = {}, folded = folded, foldedTitle = { Text("Spent 1,234.00 EUR") })
    }

    // As many of a page's own round buttons.
    @Composable
    private fun Buttons(count: Int) {
        repeat(count) {
            CircleButtonFilled(modifier = Modifier.testTag("button_$it"), icon = R.drawable.ic_reorder, onClick = {})
        }
    }

    private fun draw(
        phone: DeviceConfig = DeviceConfig.PIXEL_6_PRO,
        direction: LayoutDirection = LayoutDirection.Ltr,
        header: @Composable () -> Unit,
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        paparazzi.snapshot {
            root = LocalView.current as RootForTest
            NivyPreview {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                        Column(Modifier.testTag("header")) { header() }
                    }
                }
            }
        }
    }

    private fun header() = tagged("header")
    private fun arrow() = tagged("toolbar_back")
    private fun button(index: Int) = tagged("button_$index")
    private fun title() = nodes.single { SemanticsProperties.Heading in it.first.config }.second
    private fun tagged(tag: String) =
        nodes.single { it.first.config.getOrNull(SemanticsProperties.TestTag) == tag }.second

    private fun has(text: String) = nodes.any { it.first.reads(text) }
    private fun width() = (frame.width / PxPerDp).toFloat()

    private fun SemanticsNode.reads(text: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == text }

    private fun SemanticsNode.place() = Rect(positionInRoot / PxPerDp.toFloat(), size.toSize() / PxPerDp.toFloat())

    private companion object {
        // 360 dp wide at the Pixel 6 Pro's density, 3.5 pixels a dp.
        val Narrow = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = 1_260)

        const val Version = "2026.12.22 (1234)"

        // Rounded to a whole pixel here and there.
        const val Pixel = 0.3f
    }
}
