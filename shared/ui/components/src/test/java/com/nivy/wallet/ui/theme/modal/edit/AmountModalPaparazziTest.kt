package com.nivy.wallet.ui.theme.modal.edit

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.WithNavigationBar
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.amount.AmountRules
import com.nivy.wallet.ui.component.amount.TypedAmount
import com.nivy.wallet.ui.component.amount.press
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The sheet an amount is typed on, clear of the phone's navigation bar: a sum, in light and dark, in
 * both color modes; and, in light alone, an account's balance below zero, with the button that turns
 * it, an amount that can be left empty, and a long sum that comes to less than zero where it can't, in
 * the phone's largest text on one 360 dp wide. Drawn at twice the size of a dp.
 */
@RunWith(TestParameterInjector::class)
class AmountModalPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot a sum`(@TestParameter theme: PaparazziTheme, @TestParameter colors: Colors) =
        shot(title = "Budget amount", keys = "12.50+30", theme = theme, colors = colors)

    @Test
    fun `snapshot an account's balance below zero`() =
        shot(title = "Enter account balance", initialAmount = -1_250.0, canBeBelowZero = true)

    @Test
    fun `snapshot an amount that can be left empty`() = shot(title = "Lunch", emptyAmount = "Any amount")

    @Test
    fun `snapshot a long sum on a narrow phone, in the largest text`() = shot(
        title = "Amount",
        keys = "1234.56+987.65−1050×2÷0.35",
        phone = phoneAt2x(width = 720, height = 1_600).copy(fontScale = 2f),
    )

    private fun shot(
        title: String,
        keys: String = "",
        initialAmount: Double? = null,
        canBeBelowZero: Boolean = false,
        emptyAmount: String? = null,
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
        phone: DeviceConfig = phoneAt2x(),
    ) {
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            WithNavigationBar(24.dp) {
                NivyPreview(theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT) {
                    // The keys ask the app for a setting of their own, which a preview doesn't have.
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        AmountSheet(
                            visible = true,
                            title = title,
                            typed = TypedAmount
                                .of(initialAmount, AmountRules("EUR", canBeBelowZero = canBeBelowZero))
                                .press(keys),
                            unit = "EUR",
                            onKey = {},
                            onEnter = {},
                            dismiss = {},
                            canBeBelowZero = canBeBelowZero,
                            emptyAmount = emptyAmount,
                        )
                    }
                }
            }
        }
    }
}
