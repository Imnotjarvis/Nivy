package com.nivy.quickadd

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.navigation.EditQuickAddScreen
import com.nivy.quickadd.edit.EditQuickAddEvent
import com.nivy.quickadd.edit.EditQuickAddState
import com.nivy.quickadd.list.QuickAddsState
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID
import com.nivy.quickadd.edit.UI as QuickAddEditor
import com.nivy.quickadd.list.UI as QuickAddList

/**
 * While the app hides its amounts, none reads in the quick adds' list or in a saved one's editor, except
 * the one typed in it.
 */
class QuickAddsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the list hides each quick add's amount, and still tells one of any amount`() {
        amountsLeftOn {
            Page { QuickAddList(state = QuickAddsState(QuickAdds, BaseData, reorderVisible = false), onEvent = {}) }
        } shouldBe emptySet()

        words shouldContainAll listOf("Coffee", "Lunch", "Any amount")
        words.any { "****" in it } shouldBe true
    }

    @Test
    fun `a quick add's editor hides its saved amount`() {
        amountsLeftOn { Page { Editor(amount = 3.5) } } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `another amount typed in the editor shows, and any amount says so`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough(tapNamed("Hidden"), tap("7"), tap("7"), tap("Enter")) { Page { Editor(amount = 3.5) } }

        // then
        words shouldContain "77.00 EUR"

        // when: the first key replaces the amount it opens on, and with nothing left it's any
        tapThrough(tapNamed("Hidden"), tapNamed("Backspace"), tap("Enter")) { Page { Editor(amount = 3.5) } }

        // then
        words shouldContain "Any amount"
    }

    @Test
    fun `one of any amount says so in its editor`() {
        AmountPrivacy.hidden = true

        tapThrough { Page { Editor(amount = 0.0) } }

        words shouldContain "Any amount"
    }

    // The editor of a quick add of [amount], which takes another typed in it.
    @Composable
    private fun BoxWithConstraintsScope.Editor(amount: Double) {
        var shown by remember { mutableDoubleStateOf(amount) }
        QuickAddEditor(
            screen = EditQuickAddScreen(quickAddId = UUID(0, 1), type = TransactionType.EXPENSE),
            state = EditQuickAddState(
                type = TransactionType.EXPENSE,
                initialTitle = "Coffee",
                currency = "EUR",
                categories = persistentListOf(),
                mostUsedCategories = persistentListOf(),
                accounts = persistentListOf(Bank, Savings),
                account = Bank,
                toAccount = null,
                creditCards = persistentListOf(),
                creditCard = null,
                category = null,
                amount = shown,
                canSave = true,
            ),
            onEvent = { if (it is EditQuickAddEvent.OnAmountChanged) shown = it.amount },
        )
    }

    @Composable
    private fun Page(content: @Composable BoxWithConstraintsScope.() -> Unit) = NivyPreview {
        // The keypad asks the app for a setting of its own, which a preview doesn't have.
        CompositionLocalProvider(LocalInspectionMode provides true) { content() }
    }

    private companion object {
        val Bank = previewAccount("Main Bank", Palette.Blue3, icon = "bank", currency = "EUR", id = UUID(0, 10))
        val Savings = previewAccount("Savings", Palette.Purple1, icon = "safe", currency = "EUR", id = UUID(0, 12))

        val BaseData = AppBaseData(
            baseCurrency = "EUR",
            accounts = persistentListOf(Bank, Savings),
            categories = persistentListOf(),
        )

        val QuickAdds = persistentListOf(
            previewQuickAdd("Coffee", TransactionType.EXPENSE, Bank, 1.3, category = null),
            previewQuickAdd("Lunch", TransactionType.EXPENSE, Bank, null, category = null),
            previewQuickAdd("To savings", TransactionType.TRANSFER, Bank, 50.0, category = null, toAccount = Savings),
        )
    }
}
