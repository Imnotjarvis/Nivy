package com.nivy.wallet.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.design.system.colors.accountColor
import com.nivy.design.system.colors.headerTintOver
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.domain.data.TransactionHistoryItem
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewTransaction
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

/**
 * The totals tiles: income's and expenses', with their Add buttons, on an account's tinted header,
 * in both color modes; without Add buttons, on the page, a side with nothing in it left out; figures
 * too wide for half of a phone 360 dp wide, the tiles one above the other there; and an investment's
 * tiles, with a gain and before a value is entered. In light and dark.
 */
@RunWith(TestParameterInjector::class)
class IncomeExpenseCardsPaparazziTest : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot both tiles with their Add buttons on a tinted header`(
        @TestParameter theme: PaparazziTheme,
        @TestParameter colors: Colors,
    ) = page(theme, colors) {
        Header(Palette.Blue) {
            IncomeExpensesCards(
                history = listOf(income(1_850.0), income(60.0), expense(550.0), expense(705.59)),
                currency = "EUR",
                income = 1_910.0,
                expenses = 1_255.59,
                hasAddButtons = true,
                // As an account's page has them: the page's surface, which the header's tint stands off.
                tileColor = MaterialTheme.colorScheme.surface,
            )
        }
    }

    @Test
    fun `snapshot a side with nothing in it left out, the other taking the whole width`(
        @TestParameter theme: PaparazziTheme,
    ) = page(theme) {
        IncomeExpensesCards(
            history = listOf(expense(40.0), expense(12.4)),
            currency = "EUR",
            income = 0.0,
            expenses = 52.4,
            hasAddButtons = false,
            // As Search and Reports have them: panels on the page.
            tileColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }

    @Test
    fun `snapshot figures too wide for half of a narrow phone, its tiles one above the other`(
        @TestParameter theme: PaparazziTheme,
    ) = page(theme) {
        // As wide as the phone, side by side, the code under the wide figure; on the narrowest phone
        // the tests draw, 360 dp, one above the other.
        WideFigures()
        Spacer(Modifier.height(24.dp))
        Column(Modifier.width(360.dp)) {
            WideFigures()
        }
    }

    @Test
    fun `snapshot an investment's tiles, with a gain and before a value is entered`(
        @TestParameter theme: PaparazziTheme,
    ) = page(theme) {
        Header(Palette.Purple1) {
            InvestmentCards(
                currency = "EUR",
                invested = 10_000.0,
                gain = 1_170.0,
                cash = 250.0,
                transfersIn = 4,
                tileColor = MaterialTheme.colorScheme.surface,
                onAddTransfer = {},
                onUpdateValue = {},
            )
        }
        Spacer(Modifier.height(24.dp))
        Header(Palette.Purple1) {
            InvestmentCards(
                currency = "EUR",
                invested = 10_000.0,
                gain = null,
                cash = null,
                transfersIn = 4,
                tileColor = MaterialTheme.colorScheme.surface,
                onAddTransfer = {},
                onUpdateValue = {},
            )
        }
    }

    // The month a house was bought: its expenses' figure, with the space after it, is wider than half of
    // a phone 360 dp wide, though not of this one.
    @Composable
    private fun WideFigures() {
        IncomeExpensesCards(
            history = listOf(income(3_200.0), expense(185_400.0)),
            currency = "EUR",
            income = 3_200.0,
            expenses = 185_400.0,
            hasAddButtons = false,
            tileColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }

    // An account's header in its [color]'s tint, as its page draws it, the tiles 20 dp in from its
    // top and bottom.
    @Composable
    private fun Header(color: Color, tiles: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(accountColor(color.toArgb()).headerTintOver(MaterialTheme.colorScheme.surface))
                .padding(vertical = 20.dp)
        ) {
            tiles()
        }
    }

    private fun page(
        theme: PaparazziTheme,
        colors: Colors = Colors.Default,
        content: @Composable ColumnScope.() -> Unit,
    ) {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .padding(vertical = 16.dp)
                ) {
                    content()
                }
            }
        }
    }

    private companion object {
        val Bank = previewAccount("Bank", color = Palette.Blue, currency = "EUR", id = UUID(0, 10))
        val Day: Instant = Instant.parse("2026-11-05T12:00:00Z")

        // A row of the period's history, which the tiles count.
        fun income(amount: Double): TransactionHistoryItem = entry(TransactionType.INCOME, amount)

        fun expense(amount: Double): TransactionHistoryItem = entry(TransactionType.EXPENSE, amount)

        fun entry(type: TransactionType, amount: Double) =
            TransactionHistoryEntry(previewTransaction(type = type, account = Bank, amount = amount, time = Day))
    }
}
