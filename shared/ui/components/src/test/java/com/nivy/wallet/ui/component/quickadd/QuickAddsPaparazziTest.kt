package com.nivy.wallet.ui.component.quickadd

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.testing.junit.testparameterinjector.TestParameter
import com.google.testing.junit.testparameterinjector.TestParameterInjector
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.ui.testing.PaparazziScreenshotTest
import com.nivy.ui.testing.PaparazziTheme
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.component.transaction.PanelPiece
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewQuickAdd
import com.nivy.wallet.ui.theme.components.BottomBarMessage
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * Quick adds as the add menu's rows and as their list's rows, and the message a quick add leaves
 * above the bar, in light and dark, in both color modes.
 */
@RunWith(TestParameterInjector::class)
class QuickAddsPaparazziTest(
    @TestParameter
    private val theme: PaparazziTheme,
    @TestParameter
    private val colors: Colors,
) : PaparazziScreenshotTest() {
    enum class Colors { Default, Minimal }

    @Test
    fun `snapshot the menu's rows, the list's rows and the message after a quick add`() {
        val dark = theme == PaparazziTheme.Dark
        snapshot(theme, minimal = colors == Colors.Minimal) {
            NivyPreview(theme = if (dark) Theme.DARK else Theme.LIGHT) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(32.dp),
                ) {
                    // As the add menu holds them: as wide as its widest one.
                    Column(Modifier.padding(start = 16.dp).width(IntrinsicSize.Max)) {
                        QuickAdds.forEach { QuickAddMenuRow(it, BaseData, onClick = {}, onLongClick = {}) }
                    }
                    Column {
                        QuickAdds.forEachIndexed { index, quickAdd ->
                            val piece = PanelPiece(first = index == 0, last = index == QuickAdds.lastIndex)
                            QuickAddRow(quickAdd, BaseData, piece, onClick = {})
                        }
                    }
                }
                BottomBarMessage(visible = true, text = "Added Metro, 2.20 EUR", action = "Undo", onAction = {})
            }
        }
    }

    private companion object {
        val Bank = previewAccount("Main Bank", Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 1))
        val Cash = previewAccount("Cash", Palette.Green, icon = "cash", currency = "EUR", id = UUID(0, 2))
        val Savings = previewAccount("Savings", Palette.Purple1, icon = "safe", currency = "EUR", id = UUID(0, 3))
        val Transport = category("Transport", Palette.Blue, "transport", 11)
        val Bar = category("Bar", Palette.Orange3, "coffee", 12)
        val EatingOut = category("Eating out", Palette.Red3, "restaurant", 13)
        val Salary = category("Salary", Palette.Green2, "work", 14)

        val BaseData = AppBaseData(
            baseCurrency = "EUR",
            accounts = persistentListOf(Bank, Cash, Savings),
            categories = persistentListOf(Transport, Bar, EatingOut, Salary),
        )

        val QuickAdds = listOf(
            previewQuickAdd("Metro", TransactionType.EXPENSE, Bank, 2.2, Transport),
            previewQuickAdd("Coffee", TransactionType.EXPENSE, Cash, 1.3, Bar),
            previewQuickAdd("Lunch", TransactionType.EXPENSE, Bank, null, EatingOut),
            previewQuickAdd("Tips", TransactionType.INCOME, Cash, 20.0, Salary),
            previewQuickAdd("To savings", TransactionType.TRANSFER, Bank, 50.0, null, toAccount = Savings),
        )

        fun category(name: String, color: Color, icon: String, id: Long) =
            previewCategory(name, color, icon, id = UUID(0, id))
    }
}
