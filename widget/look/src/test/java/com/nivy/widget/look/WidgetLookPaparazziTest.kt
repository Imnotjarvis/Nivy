package com.nivy.widget.look

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams.RenderingMode
import com.android.resources.NightMode
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.Theme
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.onHomeScreen
import com.nivy.widget.look.WidgetTextSize.Sp12
import com.nivy.widget.look.WidgetTextSize.Sp14
import com.nivy.widget.look.WidgetTextSize.Sp16
import com.nivy.widget.look.WidgetTextSize.Sp20
import com.nivy.widget.look.WidgetTextSize.Sp24
import com.nivy.widget.look.WidgetTextSize.Sp32
import com.nivy.widget.look.WidgetWeight.Medium
import com.nivy.widget.look.WidgetWeight.Semibold
import org.junit.Rule
import org.junit.Test

/**
 * What the widgets share, on one widget as a launcher draws it: text in each size, weight and color, a
 * tile, and the buttons in each fill and form.
 */
class WidgetLookPaparazziTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO,
        renderingMode = RenderingMode.SHRINK,
        appCompatEnabled = false,
        maxPercentDifference = 0.005,
    )

    @Test
    fun `snapshot what the widgets share in the light theme`() = snapshot(Theme.LIGHT)

    @Test
    fun `snapshot what the widgets share in the dark theme`() = snapshot(Theme.DARK)

    @Test
    fun `snapshot what the widgets share following a phone set to dark`() {
        phone(DeviceConfig.PIXEL_6_PRO.copy(nightMode = NightMode.NIGHT))
        snapshot(Theme.AUTO)
    }

    @Test
    fun `snapshot what the widgets share in minimal colors`() = snapshot(Theme.LIGHT, minimal = true)

    @Test
    fun `snapshot what the widgets share in minimal colors in the dark theme`() = snapshot(Theme.DARK, minimal = true)

    @Test
    fun `snapshot what the widgets share with square corners`() = snapshot(Theme.LIGHT, cornerRadius = 0.dp)

    // Past 32 dp the blocks go further in, so that a button's ends are as far from the curve as from the edges.
    @Test
    fun `snapshot what the widgets share with the roundest corners`() = snapshot(Theme.LIGHT, cornerRadius = 48.dp)

    @Test
    fun `snapshot what the widgets share at a larger font size`() {
        phone(DeviceConfig.PIXEL_6_PRO.copy(fontScale = 1.3f))
        snapshot(Theme.LIGHT, size = DpSize(360.dp, 560.dp))
    }

    private fun phone(config: DeviceConfig) = paparazzi.unsafeUpdateConfig(deviceConfig = config)

    private fun snapshot(
        theme: Theme,
        minimal: Boolean = false,
        cornerRadius: Dp = 28.dp,
        size: DpSize = DpSize(360.dp, 500.dp),
    ) {
        val look = WidgetLook(theme, ColorPalette.NIVY, minimal, cornerRadius)
        val widget = paparazzi.inflated(
            paparazzi.remoteViews(size) { Shared(look.colors(), look.corners(LocalSize.current)) },
        )
        paparazzi.snapshot(paparazzi.onHomeScreen(widget, size))
    }

    @Composable
    private fun Shared(colors: WidgetColors, corners: WidgetCorners) {
        Column(GlanceModifier.fillMaxSize().surface(corners, colors.surface)) {
            Column(GlanceModifier.padding(horizontal = corners.textInsetAt(12.dp), vertical = 12.dp)) {
                WidgetText("Active balance", Sp12, colors.gray)
                listOf(Sp32, Sp24, Sp20).forEach { size -> WidgetText(amount("4,812.35", colors), size) }
                WidgetText(
                    listOf(
                        WidgetRun("Spent ", colors.gray),
                        WidgetRun("1,187.65 EUR", colors.text, Medium),
                        WidgetRun(" in Dec", colors.gray),
                    ),
                    Sp12,
                )
                WidgetText("Cashflow: -87.65 EUR", Sp14, colors.loss, weight = Medium)
            }
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = corners.inset)) {
                Box(
                    GlanceModifier.defaultWeight().height(76.dp).block(corners, colors.panel),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Column(GlanceModifier.padding(horizontal = corners.textInBlock)) {
                        WidgetGlyph(WidgetAdd.INCOME.glyph, 20.dp, colors.gray)
                        WidgetText(
                            listOf(
                                WidgetRun("2,400.00", colors.income, Semibold),
                                WidgetRun(" EUR", colors.income),
                            ),
                            Sp16,
                        )
                    }
                }
                Gap()
                AddButton(WidgetAdd.EXPENSE, AddForm.Over("Expense", Sp12), AddFill.Accent, colors, corners, Square)
                Gap()
                AddButton(WidgetAdd.INCOME, AddForm.Over("Income", Sp12), AddFill.Outlined, colors, corners, Square)
            }
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth().defaultWeight().padding(horizontal = corners.inset)) {
                val words = listOf("Expense", "Income", "Transfer")
                WidgetAdd.entries.zip(words).forEachIndexed { index, (add, word) ->
                    if (index > 0) Gap()
                    AddButton(
                        add = add,
                        form = AddForm.Over(word, Sp14),
                        fill = if (index == 0) AddFill.Accent else AddFill.Panel,
                        colors = colors,
                        corners = corners,
                        modifier = GlanceModifier.defaultWeight().fillMaxHeight(),
                    )
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            Row(GlanceModifier.fillMaxWidth().padding(horizontal = corners.inset)) {
                val main = GlanceModifier.defaultWeight().height(48.dp)
                AddButton(WidgetAdd.EXPENSE, AddForm.Beside("Add expense", Sp14), AddFill.Accent, colors, corners, main)
                Gap()
                AddButton(WidgetAdd.INCOME, AddForm.Glyph, AddFill.Outlined, colors, corners, Low)
                Gap()
                AddButton(WidgetAdd.TRANSFER, AddForm.Glyph, AddFill.Outlined, colors, corners, Low)
            }
            Spacer(GlanceModifier.height(corners.inset))
        }
    }

    // The number leads, its code beside it in regular weight.
    private fun amount(number: String, colors: WidgetColors) =
        listOf(WidgetRun(number, colors.text, Semibold), WidgetRun(" EUR", colors.text))

    @Composable
    private fun Gap() = Spacer(GlanceModifier.width(8.dp))

    private companion object {
        val Square = GlanceModifier.size(76.dp)
        val Low = GlanceModifier.size(64.dp, 48.dp)
    }
}
