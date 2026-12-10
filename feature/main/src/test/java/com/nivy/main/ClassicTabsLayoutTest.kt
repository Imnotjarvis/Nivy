package com.nivy.main

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.BottomBarStyle
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.Green
import com.nivy.design.system.colors.Nivy
import com.nivy.design.system.shapes.AppBottomBar
import com.nivy.ui.R
import com.nivy.ui.testing.PxPerDp
import com.nivy.ui.testing.colorDistance
import com.nivy.ui.testing.measuringPaparazzi
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.MainTab
import com.nivy.wallet.ui.theme.components.BottomBarFab
import com.nivy.wallet.ui.theme.components.BottomBarTab
import com.nivy.wallet.ui.theme.components.TabsBottomBar
import com.nivy.wallet.ui.theme.components.bottomBarColor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.awt.image.BufferedImage
import kotlin.math.roundToInt

/**
 * On the classic bar, the main screen's tabs, their icons alone, keep the screen's margins: the
 * first one's middle is 34 dp from the screen's start, half its mark past the blocks' 16 dp, so its
 * mark starts on them, and the tabs' middles are evenly spaced from there to the +'s, the + as the
 * next one. Each tab can be tapped across all of its share: as wide as the spacing, as tall as the
 * bar. Named tabs, much wider, as Loans' are, keep their room: from 8 dp past the screen's start to
 * 8 dp before the +, in halves. On a phone 412 dp wide and on one 360 dp wide. Measured on the
 * tabs' nodes, found by the tags their names give them, and the +'s, each whole as it's laid out;
 * the mark on the frame, the first column of Home's color along the bar's top.
 */
@RunWith(TestParameterInjector::class)
class ClassicTabsLayoutTest(
    @TestParameter
    private val phone: Phone,
) {
    /** A phone [width] dp wide, at the Pixel 6 Pro's 3.5 px a dp. */
    enum class Phone(val width: Int) { Wide(412), Narrow(360) }

    private var root: RootForTest? = null
    private var frame: BufferedImage? = null
    private var placed: Map<String, Placed> = emptyMap()
    private var mark = 0

    @get:Rule
    val paparazzi = measuringPaparazzi { image ->
        frame = image
        placed = root!!.tagged()
    }

    @Before
    fun classic() {
        AppBottomBar.style = BottomBarStyle.CLASSIC
    }

    @After
    fun pill() {
        AppBottomBar.style = BottomBarStyle.PILL
    }

    @Test
    fun `the first tab's middle is 34 dp in, its mark starting on the blocks' margin`() {
        // when
        render { SampleBottomBar() }

        // then
        assertDp("Home's middle", FirstMiddle, placed.getValue("home").middle)
        assertDp("its mark's start", BlockMargin, markStart())
    }

    @Test
    fun `the tabs' middles are evenly spaced up to the +'s, each tab as wide as the spacing`() {
        // when
        render { SampleBottomBar() }

        // then
        val tabs = MainTabs.map { placed.getValue(it) }
        val plus = placed.getValue(PlusTag)
        val spacing = (plus.middle - tabs.first().middle) / tabs.size
        (tabs + plus).zipWithNext().forEachIndexed { index, (tab, next) ->
            assertDp("from ${MainTabs[index]}'s middle to the next one's", spacing, next.middle - tab.middle)
        }
        tabs.forEachIndexed { index, tab ->
            assertDp("${MainTabs[index]}'s width, the spacing", spacing, tab.width)
            assertDp("${MainTabs[index]}'s height, the bar's", BarHeight, tab.height)
        }
    }

    @Test
    fun `named tabs keep their room, from 8 dp in to 8 dp before the +`() {
        // when: Loans' tabs, as its bar has them
        render {
            TabsBottomBar(
                tabs = {
                    LoanTab("Pending", selected = true, color = Nivy)
                    LoanTab("Completed", selected = false, color = Green)
                },
            )
            BottomBarFab(
                backgroundColor = Nivy,
                contentDescription = "New loan",
                modifier = Modifier.testTag(PlusTag),
            ) {}
        }

        // then
        val pending = placed.getValue("pending")
        val completed = placed.getValue("completed")
        assertDp("Pending's start", NamedTabsRoom, pending.left)
        assertDp("Pending's end, Completed's start", completed.left, pending.right)
        assertDp("Pending's width, Completed's", completed.width, pending.width)
        assertDp("Completed's end", placed.getValue(PlusTag).left - NamedTabsRoom, completed.right)
    }

    // [content] on the whole of the phone's screen, as the main screen has it.
    private fun render(content: @Composable BoxWithConstraintsScope.() -> Unit) {
        paparazzi.unsafeUpdateConfig(
            deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(screenWidth = (phone.width * PxPerDp).roundToInt()),
        )
        paparazzi.snapshot {
            NivyPreview(theme = Theme.LIGHT) {
                root = LocalView.current as RootForTest
                mark = MainTab.HOME.bottomBarColor.toArgb()
                BoxWithConstraints(Modifier.fillMaxSize(), content = content)
            }
        }
    }

    // Where Home's mark starts, in dp: the first column of its color along the bar's top, where
    // its edge is straight, above its rounded corners.
    private fun markStart(): Double {
        val image = frame!!
        val top = image.height - px(BarHeight)
        val rows = top until top + px(MarkStraight)
        val start = (0 until image.width / 2).firstOrNull { x ->
            rows.any { y -> colorDistance(image.getRGB(x, y), mark) < Near }
        }
        return checkNotNull(start) { "Home's mark along the bar's top" } / PxPerDp
    }

    private fun assertDp(message: String, expected: Double, actual: Double) =
        assertEquals("${phone.width} dp wide: $message (dp)", expected, actual, Tolerance)

    private fun px(dp: Double) = (dp * PxPerDp).roundToInt()
}

// A tab of Loans' bar: its icon and its name.
@Composable
private fun RowScope.LoanTab(name: String, selected: Boolean, color: Color) =
    BottomBarTab(R.drawable.ic_custom_loan_s, name, selected, color) {}

// The nodes tagged on the screen, by their tags, as laid out: each one whole, even where the
// screen's edge cuts it.
private fun RootForTest.tagged(): Map<String, Placed> =
    semanticsOwner.getAllSemanticsNodes(mergingEnabled = false).mapNotNull { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.let { tag ->
            tag to Placed(
                left = node.positionInRoot.x / PxPerDp,
                width = node.size.width / PxPerDp,
                height = node.size.height / PxPerDp,
            )
        }
    }.toMap()

// A node's place across the screen and its size, in dp.
private class Placed(val left: Double, val width: Double, val height: Double) {
    val right get() = left + width
    val middle get() = left + width / 2
}

// The main screen's tabs, start to end, by the tags their names give them; the +'s tag.
private val MainTabs = listOf("home", "accounts", "budgets", "trends")
private const val PlusTag = "fab_add"

// In dp: the first tab's middle, half the mark's 36 dp past the blocks' margin; the bar's height,
// under its hairline, and the rows along its top where the mark's edge is straight; named tabs'
// room after the screen's start and before the +.
private const val FirstMiddle = 34.0
private const val BlockMargin = 16.0
private const val BarHeight = 80.0
private const val MarkStraight = 2.0
private const val NamedTabsRoom = 8.0

// Channels' sum away from Home's color that's the mark's fill; how far a measure can be off, in dp.
private const val Near = 40
private const val Tolerance = 0.5
