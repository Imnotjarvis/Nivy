package com.nivy.quickadd

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.TransactionType
import com.nivy.design.system.colors.Palette
import com.nivy.quickadd.edit.EditQuickAddEvent
import com.nivy.quickadd.edit.Editor
import com.nivy.quickadd.edit.OnPhone
import com.nivy.quickadd.edit.SampleCoffee
import com.nivy.quickadd.edit.SampleLunch
import com.nivy.quickadd.edit.SavedQuickAdd
import com.nivy.quickadd.list.QuickAddsState
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.AppBaseData
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewQuickAdd
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test
import java.util.UUID
import com.nivy.quickadd.list.UI as QuickAddList

/**
 * While the app hides its amounts, none reads in the quick adds' list or in a saved one's editor, except
 * the one typed in it. While it hides only some, each quick add hides by its type.
 */
class QuickAddsHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `the list hides each quick add's amount, and still tells one of any amount`() {
        listHiding(BALANCES, INCOME, SPENDING) shouldBe emptySet()

        words shouldContainAll listOf("Coffee", "Lunch", "Any amount")
        words.any { "****" in it } shouldBe true
    }

    @Test
    fun `the list hides each quick add's amount by its type`() {
        val moneyIn = "+12.50 EUR"
        val moneyOut = setOf("-1.30 EUR", "50.00 EUR")

        listHiding(BALANCES) shouldBe moneyOut + moneyIn
        listHiding(INCOME) shouldBe moneyOut
        listHiding(SPENDING) shouldBe setOf(moneyIn)
        listHiding(BALANCES, INCOME) shouldBe moneyOut
    }

    @Test
    fun `a quick add's editor hides its saved amount, and what each account holds`() {
        amountsLeftOn { OnPhone { Editor(SampleCoffee) } } shouldBe emptySet()
        words shouldContain "Hidden"

        amountsLeftOn(tap("Pay with")) { OnPhone { Editor(SampleCoffee) } } shouldBe emptySet()
        words shouldContainAll listOf("Savings", "**** EUR")
    }

    @Test
    fun `the editor's amount hides by the quick add's type, and what each account holds with the balances`() {
        val payWith = tap("Pay with")
        val held = setOf("1,284.30 EUR", "5,400.00 EUR")

        amountsLeftOn(payWith, hiding = setOf(BALANCES)) { OnPhone { Editor(SampleCoffee) } } shouldBe
            setOf("3.50 EUR")
        amountsLeftOn(payWith, hiding = setOf(INCOME)) { OnPhone { Editor(SampleCoffee) } } shouldBe
            held + "3.50 EUR"
        amountsLeftOn(payWith, hiding = setOf(SPENDING)) { OnPhone { Editor(SampleCoffee) } } shouldBe held
    }

    @Test
    fun `the editor's amount hides by the type it's changed to`() {
        var quickAdd by mutableStateOf(SampleCoffee)

        // when
        amountsLeftOn({ quickAdd = quickAdd.copy(type = TransactionType.INCOME) }, hiding = setOf(INCOME)) {
            OnPhone { Editor(quickAdd, screen = SavedQuickAdd) }
        }

        // then
        words shouldContain "Hidden"
        words shouldNotContain "3.50 EUR"
    }

    @Test
    fun `another amount typed in the editor shows, and any amount says so`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough(tap("Hidden"), tap("7"), tap("7"), tap("Enter")) { OnPhone { CoffeeEditor() } }

        // then
        words shouldContain "77.00 EUR"

        // when: the first key replaces the amount it opens on, and with nothing left it's any
        tapThrough(tap("Hidden"), tapNamed("Backspace"), tap("Enter")) { OnPhone { CoffeeEditor() } }

        // then
        words shouldContain "Any amount"
    }

    @Test
    fun `one of any amount says so in its editor`() {
        AmountPrivacy.hidden = true

        tapThrough { OnPhone { Editor(SampleLunch) } }

        words shouldContain "Any amount"
    }

    // What can still be read in the list with only these groups hidden.
    private fun listHiding(vararg groups: AmountGroup) = amountsLeftOn(hiding = groups.toSet()) {
        NivyPreview {
            QuickAddList(state = QuickAddsState(QuickAdds, BaseData, reorderVisible = false), onEvent = {})
        }
    }

    // The editor of the saved coffee, which takes another amount typed in it.
    @Composable
    private fun BoxWithConstraintsScope.CoffeeEditor() {
        var amount by remember { mutableDoubleStateOf(SampleCoffee.amount) }
        Editor(
            state = SampleCoffee.copy(amount = amount),
            onEvent = { if (it is EditQuickAddEvent.OnAmountChanged) amount = it.amount },
        )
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
            previewQuickAdd("Sold online", TransactionType.INCOME, Bank, 12.5, category = null),
        )
    }
}
