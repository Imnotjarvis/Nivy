package com.nivy.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.ui.R
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.theme.components.PageHeader
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime

/** A mock-up: what Insights' key has spent this month, a row of its section in Settings. */
@RunWith(TestParameterInjector::class)
class InsightsSpentPaparazziTest(
    @TestParameter private val theme: PaparazziTheme,
) : PaparazziScreenshotTest(useDeviceResolution = true) {
    @Test
    fun spentThisMonth() {
        paparazzi.unsafeUpdateConfig(deviceConfig = phoneAt2x())
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme) {
            NivyPreview(
                theme = if (dark) Theme.DARK else Theme.LIGHT,
                timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 12, 17, 15, 5)),
            ) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .statusBarsPadding(),
                ) {
                    PageHeader(title = stringResource(R.string.settings), onBack = {})
                    SettingsSectionTitle(stringResource(R.string.insights))
                    SettingRow(
                        icon = R.drawable.ic_key,
                        name = stringResource(R.string.insights_openrouter_key),
                        description = stringResource(R.string.insights_key_description),
                        value = stringResource(R.string.insights_key_added),
                        piece = PanelPiece(first = true, last = false),
                        onClick = {},
                    )
                    SettingRow(
                        icon = R.drawable.ic_bot,
                        name = stringResource(R.string.insights_model),
                        value = "mistral-5-flash",
                        piece = PanelPiece.Middle,
                        onClick = {},
                    )
                    SettingRow(
                        icon = R.drawable.ic_coins,
                        name = "Spent this month",
                        description = "All this key was charged, as OpenRouter counts it",
                        value = "0.12 USD",
                        piece = PanelPiece(first = false, last = true),
                        onClick = {},
                    )
                    NotificationsSection(SampleSettingsState, onEvent = {})
                }
            }
        }
    }
}
