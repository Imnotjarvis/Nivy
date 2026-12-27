package com.nivy.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Transaction
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.PreviewDarkGreen
import com.nivy.wallet.ui.component.transaction.CompactTransactionRow
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(TestParameterInjector::class)
class CompactTransactionsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
) : PaparazziScreenshotTest() {
    @Test
    fun `snapshot compact transaction rows`() {
        snapshot(theme) {
            CompactRows(if (theme == PaparazziTheme.Dark) Theme.DARK else Theme.LIGHT)
        }
    }
}

// An expense, an income, a transfer and an expense with neither title nor category; then an expense
// with a long title and a transfer, both left out of the statistics, as wide as the phone and on the
// narrowest one the tests draw (360 dp): each list as a day's rows, the pieces of one panel.
@Composable
private fun CompactRows(theme: Theme) {
    val food = category("Groceries", Palette.Orange, "groceries", 1)
    val salary = category("Salary", Palette.Green, "work", 2)
    val housing = category("Housing", Palette.Orange, "house", 3)
    val cash = previewAccount("Cash", color = PreviewDarkGreen, icon = "cash", currency = "EUR", id = UUID(1L, 1L))
    val bank = previewAccount("Bank", color = Palette.Blue, icon = "bank", currency = "EUR", id = UUID(1L, 2L))
    val baseData = AppBaseData(
        baseCurrency = "EUR",
        accounts = persistentListOf(cash, bank),
        categories = persistentListOf(food, salary, housing),
    )
    val transactions = listOf(
        previewTransaction(TransactionType.EXPENSE, cash, 25.0, title = "Weekly shopping", category = food.id),
        previewTransaction(TransactionType.INCOME, bank, 2000.0, title = "November", category = salary.id),
        previewTransaction(TransactionType.TRANSFER, bank, 300.0, title = "Savings", toAccount = cash),
        previewTransaction(TransactionType.EXPENSE, cash, 4.5),
    )
    val leftOut = listOf(
        previewTransaction(
            TransactionType.EXPENSE,
            bank,
            10_000.0,
            title = "Deposit for the flat",
            category = housing.id,
            leftOut = true,
        ),
        previewTransaction(TransactionType.TRANSFER, bank, 300.0, title = "Savings", toAccount = cash, leftOut = true),
    )
    NivyPreview(theme) {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Spacer(Modifier.height(8.dp))
            DayPanel(baseData, transactions + leftOut)
            Spacer(Modifier.height(24.dp))
            Column(Modifier.width(360.dp)) {
                DayPanel(baseData, leftOut)
            }
        }
    }
}

// [transactions] as one day's rows: the first piece of its panel, those between, and the last.
@Composable
private fun DayPanel(baseData: AppBaseData, transactions: List<Transaction>) {
    transactions.forEachIndexed { index, transaction ->
        CompactTransactionRow(
            baseData = baseData,
            transaction = transaction,
            piece = PanelPiece(first = index == 0, last = index == transactions.lastIndex),
            onClick = {},
        )
    }
}

private fun category(name: String, color: Color, icon: String, n: Long) =
    previewCategory(name, color, icon, id = UUID(9L, n), orderNum = n.toDouble())
