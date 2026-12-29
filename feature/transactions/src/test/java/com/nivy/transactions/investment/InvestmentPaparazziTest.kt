package com.nivy.transactions.investment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.nivy.base.model.Theme
import com.nivy.navigation.NivyMaterial3Preview
import com.nivy.transactions.investment.HistorySample.Now
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview

/** Pictures of parts of an investment's page, as of November 24, 2026. */
abstract class InvestmentPaparazziTest : PaparazziScreenshotTest(showSystemUi = false, useDeviceResolution = true) {
    enum class Colors { Default, Minimal }

    /** What's on the page, on its surface, on a phone this [width] and [height] in dp. */
    protected fun page(
        theme: PaparazziTheme = PaparazziTheme.Light,
        colors: Colors = Colors.Default,
        width: Int = 411,
        height: Int,
        textSize: Float = 1f,
        content: @Composable BoxWithConstraintsScope.() -> Unit,
    ) {
        val phone = phoneAt2x(width = width * 2, height = height * 2).copy(fontScale = textSize)
        paparazzi.unsafeUpdateConfig(deviceConfig = phone)
        snapshot(theme, minimal = colors == Colors.Minimal) {
            val isDark = theme == PaparazziTheme.Dark
            NivyPreview(theme = if (isDark) Theme.DARK else Theme.LIGHT, timeProvider = Now) {
                NivyMaterial3Preview(isDark) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface))
                    content()
                }
            }
        }
    }
}
