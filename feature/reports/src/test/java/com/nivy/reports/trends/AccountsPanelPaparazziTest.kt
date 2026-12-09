package com.nivy.reports.trends

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * The accounts month by month, July chosen: with nothing owed, as before debts were drawn; with a
 * card owed; and on a narrow phone, six-digit balances, an account that dips below zero and comes
 * back, and debts enough for others on both sides. In light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class AccountsPanelPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot accounts with nothing owed`() {
        val detail = TrendsSample.Detail
        val months = detail.months
        panel {
            AccountsPanel(
                detail.accounts,
                owed = emptyList(),
                axis = monthAxis(months.map { it.period }),
                selected = 7,
                currency = "EUR",
                onSelect = {},
            )
        }
    }

    @Test
    fun `snapshot accounts with a card owed`() {
        val detail = TrendsSample.Detail
        panel {
            AccountsPanel(
                detail.accounts,
                owed = detail.owed,
                axis = monthAxis(detail.months.map { it.period }),
                selected = 7,
                currency = "EUR",
                onSelect = {},
            )
        }
    }

    @Test
    fun `snapshot accounts on a narrow phone`() {
        val months = TrendsSample.Detail.months
        val balances = listOf(
            account("Main Bank", Palette.Blue3, 1) to months.indices.map { 182_000.0 + 3_500.0 * it },
            account("Savings", Palette.Green, 2) to months.indices.map { 120_000.0 + 1_500.0 * it },
            // Below zero from April to July, then back.
            account("Joint", Palette.Orange3, 3) to listOf(
                24_000.0, 16_000.0, 7_000.0, -4_000.0, -11_000.0, -8_500.0,
                -2_000.0, 5_000.0, 12_000.0, 18_000.0, 25_000.0, 31_000.0,
            ),
            account("Brokerage", Palette.Green3, 4) to months.indices.map { 14_000.0 + 400.0 * it },
            account("Mortgage", Palette.Purple1, 5) to months.indices.map { -312_000.0 + 1_100.0 * it },
            account("Car loan", Palette.Red, 6) to months.indices.map { -18_000.0 + 750.0 * it },
            account("Credit card", Palette.Orange, 7) to months.indices.map { -(1_800.0 + (it % 3) * 600.0) },
        )
        panel {
            Box(Modifier.width(360.dp)) {
                AccountsPanel(
                    accountSeries(balances),
                    owed = owedSeries(balances),
                    axis = monthAxis(months.map { it.period }),
                    selected = 7,
                    currency = "EUR",
                    onSelect = {},
                )
            }
        }
    }

    private fun panel(content: @Composable () -> Unit) {
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(
                theme = if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT,
                timeProvider = TrendsSample.November9,
            ) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = 24.dp)) {
                    content()
                }
            }
        }
    }

    private fun account(name: String, color: Color, n: Long) = Account(
        id = AccountId(UUID(2L, n)),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe("EUR"),
        color = ColorInt(color.toArgb()),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = n.toDouble(),
    )
}
