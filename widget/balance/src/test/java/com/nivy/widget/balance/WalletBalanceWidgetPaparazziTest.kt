package com.nivy.widget.balance

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.ide.common.rendering.api.SessionParams.RenderingMode
import com.android.resources.NightMode
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.ui.testing.inArabic
import com.nivy.ui.testing.inflated
import com.nivy.ui.testing.onHomeScreen
import com.nivy.widget.look.WidgetLook
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.util.Locale

/**
 * The balance widget as a launcher draws it: its RemoteViews, inflated, on a home screen's background, at
 * the sizes phones give it. It draws in the app's theme and colors, as the settings choose them; in the
 * AUTO theme, the default, it follows the phone's light or dark.
 */
class WalletBalanceWidgetPaparazziTest {
    // A launcher inflates the framework's views; RemoteViews refuse AppCompat's.
    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = Phone,
        renderingMode = RenderingMode.SHRINK,
        appCompatEnabled = false,
        // As a launcher does, unlike the app.
        supportsRtl = true,
        maxPercentDifference = 0.005,
    )

    private val phoneLanguage = Locale.getDefault()

    @Before
    fun english() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun restore() {
        Locale.setDefault(phoneLanguage)
    }

    // What shows by the room there is, from the balance alone to all of the month.
    @Test
    fun `snapshot the balance widget at 130 by 102 dp`() = snapshot(130, 102)

    @Test
    fun `snapshot the balance widget at 172 by 102 dp`() = snapshot(172, 102)

    @Test
    fun `snapshot the balance widget at 203 by 102 dp`() = snapshot(203, 102)

    @Test
    fun `snapshot the balance widget at 276 by 102 dp`() = snapshot(276, 102)

    @Test
    fun `snapshot the balance widget at 360 by 102 dp`() = snapshot(360, 102)

    @Test
    fun `snapshot the balance widget at 130 by 220 dp`() = snapshot(130, 220)

    @Test
    fun `snapshot the balance widget at 172 by 220 dp`() = snapshot(172, 220)

    @Test
    fun `snapshot the balance widget at 276 by 220 dp`() = snapshot(276, 220)

    @Test
    fun `snapshot the balance widget at 312 by 200 dp`() = snapshot(312, 200)

    @Test
    fun `snapshot the balance widget at 360 by 220 dp`() = snapshot(360, 220)

    @Test
    fun `snapshot the balance widget at 312 by 312 dp`() = snapshot(312, 312)

    @Test
    fun `snapshot the balance widget at 360 by 338 dp`() = snapshot(360, 338)

    @Test
    fun `snapshot the balance widget at 172 by 160 dp`() = snapshot(172, 160)

    // Two cells, low ones, have room for the month's tiles.
    @Test
    fun `snapshot the balance widget at 172 by 190 dp`() = snapshot(172, 190)

    @Test
    fun `snapshot the balance widget at 360 by 190 dp`() = snapshot(360, 190)

    // 99,999.99 is as wide as a total gets: from 100k it's shortened. No amount is cut: a code goes on the next line.
    @Test
    fun `snapshot the balance widget at 172 by 220 dp with large figures`() = snapshot(172, 220, Large)

    @Test
    fun `snapshot the balance widget at 276 by 102 dp with large figures`() = snapshot(276, 102, Large)

    @Test
    fun `snapshot the balance widget at 360 by 102 dp with large figures`() = snapshot(360, 102, Large)

    @Test
    fun `snapshot the balance widget at 276 by 220 dp with large figures`() = snapshot(276, 220, Large)

    @Test
    fun `snapshot the balance widget at 360 by 338 dp with large figures`() = snapshot(360, 338, Large)

    @Test
    fun `snapshot the balance widget at 130 by 220 dp in crypto`() = snapshot(130, 220, Crypto)

    @Test
    fun `snapshot the balance widget at 172 by 220 dp with the amounts hidden`() = snapshot(172, 220, Hidden)

    @Test
    fun `snapshot the balance widget at 360 by 338 dp with the amounts hidden`() = snapshot(360, 338, Hidden)

    // The cash flow's sign and color would tell whether the hidden income is larger than the expenses.
    @Test
    fun `snapshot the balance widget at 360 by 338 dp with some amounts hidden`() =
        snapshot(360, 338, UsualMonth.copy(hidden = setOf(AmountGroup.INCOME), hidesFlowSign = true))

    // The number format the settings choose, on a phone in English.
    @Test
    fun `snapshot the balance widget at 360 by 220 dp with a decimal comma`() =
        snapshot(360, 220, UsualMonth.copy(numberFormat = NumberDisplayFormat.COMMA))

    @Test
    fun `snapshot the balance widget at 360 by 102 dp in a month from the 25th`() = snapshot(360, 102, From25th)

    @Test
    fun `snapshot the balance widget at 172 by 220 dp in a month from the 25th`() = snapshot(172, 220, From25th)

    @Test
    fun `snapshot the balance widget at 360 by 220 dp in a month from the 25th`() = snapshot(360, 220, From25th)

    // Its days, both with their year, are too long for the end of the label's line.
    @Test
    fun `snapshot the balance widget at 276 by 220 dp in a month from the year before`() =
        snapshot(276, 220, FromTheYearBefore)

    @Test
    fun `snapshot the balance widget at 360 by 338 dp in a month that spent more than came in`() =
        snapshot(360, 338, UsualMonth.copy(expense = 2_487.65, leftADay = LeftADay(amount = -12.0, lastDay = false)))

    // With nothing to say under them, the tiles take the room.
    @Test
    fun `snapshot the balance widget at 360 by 338 dp in a month with nothing in it yet`() =
        snapshot(360, 338, UsualMonth.copy(income = 0.0, expense = 0.0, leftADay = null))

    @Test
    fun `snapshot the balance widget at 360 by 338 dp in the dark theme`() =
        snapshot(360, 338, look = UsualLook.copy(theme = Theme.DARK))

    @Test
    fun `snapshot the balance widget at 172 by 220 dp on a phone set to dark`() {
        phone(Phone.copy(nightMode = NightMode.NIGHT))
        snapshot(172, 220)
    }

    // The light theme stays light on a phone set to dark.
    @Test
    fun `snapshot the balance widget at 360 by 102 dp in the light theme on a phone set to dark`() {
        phone(Phone.copy(nightMode = NightMode.NIGHT))
        snapshot(360, 102, look = UsualLook.copy(theme = Theme.LIGHT))
    }

    @Test
    fun `snapshot the balance widget at 360 by 220 dp in minimal colors`() =
        snapshot(360, 220, look = UsualLook.copy(minimal = true, cornerRadius = 16.dp))

    @Test
    fun `snapshot the balance widget at 360 by 102 dp in minimal colors in the dark theme`() =
        snapshot(360, 102, look = UsualLook.copy(minimal = true, theme = Theme.DARK))

    // From Android 12 its corners are the app's corner radius, whatever it is, and what's in it keeps clear of them.
    @Test
    fun `snapshot the balance widget at 172 by 102 dp with the roundest corners`() =
        snapshot(172, 102, look = UsualLook.copy(cornerRadius = 48.dp))

    @Test
    fun `snapshot the balance widget at 360 by 220 dp with the roundest corners`() =
        snapshot(360, 220, look = UsualLook.copy(cornerRadius = 48.dp))

    @Test
    fun `snapshot the balance widget at 172 by 220 dp at a larger font size`() {
        phone(Phone.copy(fontScale = 1.3f))
        snapshot(172, 220)
    }

    @Test
    fun `snapshot the balance widget at 172 by 102 dp at the largest font size`() {
        phone(Phone.copy(fontScale = 2f))
        snapshot(172, 102)
    }

    @Test
    fun `snapshot the balance widget at 360 by 220 dp at the largest font size`() {
        phone(Phone.copy(fontScale = 2f))
        snapshot(360, 220)
    }

    // Too narrow for two tiles in such text, it says what was spent all the same.
    @Test
    fun `snapshot the balance widget at 276 by 338 dp at the largest font size`() {
        phone(Phone.copy(fontScale = 2f))
        snapshot(276, 338)
    }

    @Test
    fun `snapshot the balance widget at 360 by 220 dp while the app is locked`() =
        snapshot(360, 220, UsualMonth.copy(appLocked = true))

    // The launcher begins at the right, and the widget with it, while each amount and each word stays as it is.
    @Test
    fun `snapshot the balance widget at 360 by 220 dp on a phone set to Arabic`() =
        paparazzi.inArabic { snapshot(360, 220) }

    private fun phone(config: DeviceConfig) = paparazzi.unsafeUpdateConfig(deviceConfig = config)

    private fun snapshot(
        width: Int,
        height: Int,
        shown: WalletBalanceWidgetNumbers.Shown = UsualMonth,
        look: WidgetLook = UsualLook,
    ) {
        val size = DpSize(width.dp, height.dp)
        val widget = paparazzi.inflated(paparazzi.remoteViews(kept(shown), size, look))
        paparazzi.snapshot(paparazzi.onHomeScreen(widget, size))
    }

    private companion object {
        val Phone = DeviceConfig.PIXEL_6_PRO

        val Large = UsualMonth.copy(balance = 12_345.67, income = 99_999.99, expense = 9_999.99)
        val Crypto = UsualMonth.copy(currency = "BTC", balance = 1_234.056789, income = 12.5, expense = 0.123456789)
        val Hidden = UsualMonth.copy(hidden = AmountGroup.All)
        val From25th = UsualMonth.copy(
            period = "Nov 25 - Dec 24",
            inMonth = "since Nov 25",
            inMonthShort = "since Nov 25",
        )
        val FromTheYearBefore = UsualMonth.copy(
            period = "Dec 25, 2026 - Jan 24, 2027",
            inMonth = "since Dec 25, 2026",
            inMonthShort = "since Dec 25",
        )
    }
}
