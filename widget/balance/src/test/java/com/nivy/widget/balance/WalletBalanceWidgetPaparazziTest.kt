package com.nivy.widget.balance

import android.content.Intent
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.glance.appwidget.action.actionStartActivity
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams.RenderingMode
import com.android.resources.NightMode
import com.nivy.base.model.ColorPalette
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.design.system.colors.colors
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * The balance widget as a launcher draws it: its RemoteViews, inflated, on a home screen's
 * background. It draws in the app's theme and colors, as the settings choose them; in the AUTO
 * theme, the default, it follows the phone's light or dark.
 */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
class WalletBalanceWidgetPaparazziTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6_PRO,
        renderingMode = RenderingMode.SHRINK,
        appCompatEnabled = false,
        maxPercentDifference = 0.005,
    )

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @Test
    fun `snapshot the balance widget`() = snapshot()

    // From Android 12 its corners are the app's corner radius, whatever it is.
    @Test
    fun `snapshot the balance widget with the corners of a larger radius`() = snapshot(cornerRadius = 40.dp)

    @Test
    fun `snapshot the balance widget on a phone set to dark`() {
        phoneSetToDark()
        snapshot()
    }

    // The light theme stays light on a phone set to dark.
    @Test
    fun `snapshot the balance widget in the light theme`() {
        phoneSetToDark()
        snapshot(theme = Theme.LIGHT)
    }

    // The dark theme stays dark on a phone set to light.
    @Test
    fun `snapshot the balance widget in the dark theme`() = snapshot(theme = Theme.DARK)

    @Test
    fun `snapshot the balance widget in minimal colors`() = snapshot(minimal = true)

    @Test
    fun `snapshot the balance widget in minimal colors in the dark theme`() =
        snapshot(theme = Theme.DARK, minimal = true)

    @Test
    fun `snapshot the balance widget with the amounts hidden`() = snapshot(hidden = true)

    @Test
    fun `snapshot the balance widget while the app is locked`() = snapshot(locked = true)

    // Each of the widget's looks at the smallest size it's drawn at, with the usual figures, with
    // large ones and with hidden ones. Nothing may wrap or be cut off.
    @Test
    fun `snapshot the balance widget at 240 by 120 dp`() = snapshot(size = DpSize(240.dp, 120.dp))

    @Test
    fun `snapshot the balance widget at 240 by 120 dp with large figures`() =
        snapshot(size = DpSize(240.dp, 120.dp), amounts = Large)

    @Test
    fun `snapshot the balance widget at 240 by 120 dp with the amounts hidden`() =
        snapshot(size = DpSize(240.dp, 120.dp), hidden = true)

    @Test
    fun `snapshot the balance widget at 240 by 200 dp`() = snapshot(size = DpSize(240.dp, 200.dp))

    @Test
    fun `snapshot the balance widget at 240 by 200 dp with large figures`() =
        snapshot(size = DpSize(240.dp, 200.dp), amounts = Large)

    @Test
    fun `snapshot the balance widget at 240 by 200 dp with the amounts hidden`() =
        snapshot(size = DpSize(240.dp, 200.dp), hidden = true)

    @Test
    fun `snapshot the balance widget at 320 by 200 dp`() = snapshot(size = DpSize(320.dp, 200.dp))

    @Test
    fun `snapshot the balance widget at 320 by 200 dp with large figures`() =
        snapshot(size = DpSize(320.dp, 200.dp), amounts = Large)

    @Test
    fun `snapshot the balance widget at 320 by 200 dp with the amounts hidden`() =
        snapshot(size = DpSize(320.dp, 200.dp), hidden = true)

    // The number format the settings choose, on a phone in English.
    @Test
    fun `snapshot the balance widget at 320 by 200 dp with a decimal comma`() =
        snapshot(size = DpSize(320.dp, 200.dp), format = NumberDisplayFormat.COMMA)

    // TalkBack reads each button by what it adds, and each figure's glyph by what it counts.
    @Test
    fun `the buttons and the figures are named for TalkBack`() {
        homeScreen().contentDescriptions() shouldBe
            listOf("Income", "Expenses", "Add income", "Add expense", "Add transfer")
    }

    private fun phoneSetToDark() {
        paparazzi.unsafeUpdateConfig(deviceConfig = DeviceConfig.PIXEL_6_PRO.copy(nightMode = NightMode.NIGHT))
    }

    private fun snapshot(
        size: DpSize = DpSize(WidthDp.dp, HeightDp.dp),
        amounts: Amounts = Usual,
        cornerRadius: Dp = 16.dp,
        theme: Theme = Theme.AUTO,
        minimal: Boolean = false,
        hidden: Boolean = false,
        format: NumberDisplayFormat = NumberDisplayFormat.Default,
        locked: Boolean = false,
    ) {
        paparazzi.snapshot(homeScreen(size, amounts, cornerRadius, theme, minimal, hidden, format, locked))
    }

    // The widget on a home screen, drawn at [size] as Glance draws it for the launcher.
    private fun homeScreen(
        size: DpSize = DpSize(WidthDp.dp, HeightDp.dp),
        amounts: Amounts = Usual,
        cornerRadius: Dp = 16.dp,
        theme: Theme = Theme.AUTO,
        minimal: Boolean = false,
        hidden: Boolean = false,
        format: NumberDisplayFormat = NumberDisplayFormat.Default,
        locked: Boolean = false,
    ): View {
        val context = paparazzi.context
        val open = actionStartActivity(Intent())
        val views = runBlocking {
            GlanceRemoteViews().compose(context, size) {
                WalletBalanceWidgetContent(
                    appLocked = locked,
                    balance = widgetAmount(amounts.balance, "EUR", hidden, format),
                    currency = "EUR",
                    period = "December",
                    income = widgetFigure(amounts.income, "EUR", hidden, format),
                    expense = widgetFigure(amounts.expense, "EUR", hidden, format),
                    colors = widgetColors(theme, ColorPalette.NIVY.colors(), minimal),
                    cornerRadius = cornerRadius,
                    actions = WidgetActions(
                        onIncomeClick = open,
                        onExpenseClick = open,
                        onTransferClick = open,
                        onWidgetClick = open,
                    ),
                )
            }.remoteViews
        }
        val homeScreen = FrameLayout(context).apply {
            setBackgroundColor(Wallpaper)
            val margin = dp(MarginDp.toFloat())
            setPadding(margin, margin, margin, margin)
        }
        val widget = FrameLayout.LayoutParams(dp(size.width.value), dp(size.height.value))
        homeScreen.addView(views.apply(context, homeScreen), widget)
        return homeScreen
    }

    // The names the views carry for TalkBack, in the views' order.
    private fun View.contentDescriptions(): List<String> {
        val own = listOfNotNull(contentDescription?.toString())
        val group = this as? ViewGroup ?: return own
        return own + (0 until group.childCount).flatMap { group.getChildAt(it).contentDescriptions() }
    }

    private fun dp(value: Float): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value,
        paparazzi.context.resources.displayMetrics,
    ).toInt()

    private class Amounts(val balance: Double, val income: Double, val expense: Double)

    private companion object {
        // A 4 by 2 widget on a phone's home screen.
        const val WidthDp = 360
        const val HeightDp = 220
        const val MarginDp = 16
        const val Wallpaper = 0xFF3A4A5C.toInt()

        // The figures most pictures show, and large ones. 99,999.99 is as wide as a figure gets: from
        // 100k it's shortened.
        val Usual = Amounts(balance = 2_419.5, income = 2_500.0, expense = 80.5)
        val Large = Amounts(balance = 12_345.67, income = 99_999.99, expense = 9_999.99)
    }
}
