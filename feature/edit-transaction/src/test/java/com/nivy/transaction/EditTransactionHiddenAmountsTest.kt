package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.LocalRetainedValuesStoreProvider
import androidx.compose.runtime.retain.retainManagedRetainedValuesStore
import androidx.compose.runtime.setValue
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.AmountGroup.BALANCES
import com.nivy.base.model.AmountGroup.INCOME
import com.nivy.base.model.AmountGroup.SPENDING
import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.data.EditTransactionDisplayLoan
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * While the app hides its amounts, a saved transaction's doesn't read in its editor until it's tapped to
 * type another, and what's typed does; what a transfer arrives as goes with it, and its rate always reads.
 * While it hides only some, the amount hides by the transaction's type.
 */
class EditTransactionHiddenAmountsTest : HiddenAmountsTest() {
    // Whether the page is there: not between the one a rotation takes down and the next.
    private var isThere by mutableStateOf(true)

    @Test
    fun `a saved expense's amount is hidden`() {
        amountsLeftOn { Page(SampleExpense) } shouldBe emptySet()

        said shouldContain "Hidden"
        words shouldContain "Groceries"
    }

    @Test
    fun `an expense's amount hides with the spending, and an income's with the income`() {
        pageHiding(SampleExpense, BALANCES) shouldBe setOf("42.50 EUR")
        pageHiding(SampleExpense, INCOME) shouldBe setOf("42.50 EUR")
        pageHiding(SampleExpense, SPENDING) shouldBe emptySet()

        pageHiding(Income, BALANCES) shouldBe setOf("2,100.00 EUR")
        pageHiding(Income, SPENDING) shouldBe setOf("2,100.00 EUR")
        pageHiding(Income, BALANCES, INCOME) shouldBe emptySet()
    }

    @Test
    fun `a transfer's two amounts hide with the spending`() {
        pageHiding(HolidayMoney, BALANCES, INCOME) shouldBe setOf("100.00 EUR", "108.00 USD")
        pageHiding(HolidayMoney, SPENDING) shouldBe emptySet()
    }

    @Test
    fun `an amount hides by the type it's changed to`() {
        var changed by mutableStateOf(SampleExpense)

        // when
        amountsLeftOn({ changed = changed.copy(transactionType = TransactionType.INCOME) }, hiding = setOf(INCOME)) {
            OnPhone { Editor(changed) }
        }

        // then
        said shouldContain "Hidden"
        words shouldNotContain "42.50 EUR"
    }

    @Test
    fun `an amount that tells a balance hides with any of them`() {
        val adjusted = Income.copy(initialTitle = "Adjust balance")
        val borrowed = Income.copy(displayLoanHelper = EditTransactionDisplayLoan(isLoan = true, loanName = "Car"))

        AmountGroup.entries.forEach { group ->
            pageHiding(adjusted, group) shouldBe emptySet()
            pageHiding(borrowed, group) shouldBe emptySet()
        }
        // A payment's own is by its type, as any other.
        pageHiding(LoanRecord, BALANCES, INCOME) shouldBe setOf("200.00 EUR")
    }

    @Test
    fun `an amount a new expense is filled in with hides by its type before the rest of it is read`() {
        val reading = Income.copy(amount = 0.0, loaded = false)
        val filledIn = New.copy(amount = 12.0)

        amountsLeftOn(hiding = setOf(INCOME)) { Page(reading, screen = filledIn) } shouldBe setOf("12.00 EUR")
        amountsLeftOn(hiding = setOf(SPENDING)) { Page(reading, screen = filledIn) } shouldBe emptySet()
    }

    @Test
    fun `the question before a loan's payment changes currency hides the amount as the page does`() {
        // when
        amountsLeftOn(tap("Pay with"), tap("Travel card")) { Page(LoanRecord) } shouldBe emptySet()

        // then
        words.any { "so ****\u00A0EUR becomes ****\u00A0USD" in it } shouldBe true

        // when: it's typed here
        AmountPrivacy.hidden = true
        tapThrough(*typed("7", "7"), tap("Pay with"), tap("Travel card")) { Page(LoanRecord) }

        // then
        words.any { "so 77.00\u00A0EUR becomes 77.00\u00A0USD" in it } shouldBe true
    }

    @Test
    fun `it shows while the number keys are up, and hides again when they're left as they came`() {
        AmountPrivacy.hidden = true
        var typing = emptyList<String>()

        // when
        tapThrough(tap("Hidden"), { typing = words }, tap("Enter")) { Page(SampleExpense) }

        // then
        typing shouldContain "42.50 EUR"
        words shouldContain "Hidden"
        words shouldNotContain "42.50 EUR"
    }

    @Test
    fun `another amount typed over a saved one shows, also after a rotation`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough(*typed("7", "7")) { Page(SampleExpense) }

        // then
        words shouldContain "77.00 EUR"
        said shouldNotContain "Hidden"

        // when
        tapThrough(*typed("7", "7"), *rotation()) { Page(SampleExpense) }

        // then
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `a saved amount stays hidden after a rotation`() {
        amountsLeftOn(*rotation()) { Page(SampleExpense) } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `a new expense's amount shows, at 0 and as it's typed`() {
        AmountPrivacy.hidden = true
        var before = emptyList<String>()

        // when: the number keys are up from the start
        tapThrough({ before = words }, tap("7"), tap("7"), tap("Enter")) { Page(Unpaid, screen = New) }

        // then
        before shouldContain "0 EUR"
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `an amount a new expense is filled in with was saved elsewhere, so it's hidden`() {
        amountsLeftOn { Page(SampleExpense, screen = New.copy(amount = SampleExpense.amount)) } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `a saved transfer's two amounts are hidden, and its rate stays`() {
        amountsLeftOn(mayStay = setOf(Rate)) { Page(HolidayMoney) } shouldBe emptySet()

        words shouldContainAll listOf("Hidden", "**** USD", Rate)
        said.filter { "100" in it || "108" in it }.shouldBeEmpty()
    }

    @Test
    fun `an amount typed in a transfer shows, and what it comes to with it`() {
        AmountPrivacy.hidden = true

        tapThrough(*typed("5", "0")) { Page(HolidayMoney.copy(category = SampleGroceries)) }

        words shouldContainAll listOf("50.00 EUR", "54.00 USD")
    }

    @Test
    fun `what each account holds is hidden where one is chosen`() {
        amountsLeftOn { OnPhone { EditorSheet(SampleExpense) { payWith = true } } } shouldBe emptySet()

        words shouldContainAll listOf("Revolut", "**** EUR", "**** USD")
    }

    @Test
    fun `what each account holds hides with the balances alone`() {
        val held = setOf("1,284.30 EUR", "312.08 EUR", "64.00 EUR", "5,400.00 EUR", "210.50 USD")

        amountsLeftOn(hiding = setOf(BALANCES)) { PayWith() } shouldBe setOf("42.50 EUR")
        amountsLeftOn(hiding = setOf(INCOME, SPENDING)) { PayWith() } shouldBe held
    }

    // What can still be read in the editor of [state] with only these groups hidden, besides a transfer's rate.
    private fun pageHiding(state: EditTransactionViewState, vararg groups: AmountGroup) =
        amountsLeftOn(mayStay = setOf(Rate), hiding = groups.toSet()) { Page(state) }

    // Brings the number keys up on the hidden amount, taps [keys], and enters what it then has.
    private fun typed(vararg keys: String): Array<() -> Unit> =
        arrayOf(tap("Hidden"), *keys.map(::tap).toTypedArray(), tap("Enter"))

    // Takes the page down and draws it anew, as a rotation does.
    private fun rotation(): Array<() -> Unit> = arrayOf({ isThere = false }, { isThere = true })

    // The sheet that chooses what the expense is paid with, over its page.
    @Composable
    private fun PayWith() = OnPhone { EditorSheet(SampleExpense) { payWith = true } }

    // The editor of [opened], which takes the amounts typed in it as the app does.
    @Composable
    private fun Page(opened: EditTransactionViewState, screen: EditTransactionScreen? = null) {
        var state by remember { mutableStateOf(opened) }
        OnPhone {
            // What the page retains, which a rotation keeps.
            val kept = retainManagedRetainedValuesStore()
            if (isThere) {
                LocalRetainedValuesStoreProvider(kept) {
                    val onEvent = { event: EditTransactionViewEvent ->
                        if (event is EditTransactionViewEvent.OnAmountChanged) state = state.withAmount(event.newAmount)
                    }
                    if (screen == null) Editor(state, onEvent = onEvent) else Editor(state, screen, onEvent = onEvent)
                }
            }
        }
    }

    private companion object {
        const val Rate = "1\u00A0EUR =\u00A01.08\u00A0USD"

        val New = EditorTapTest.New

        // Its title and category are in, so that neither is asked for after its amount.
        val Unpaid = SampleExpense.copy(amount = 0.0)

        fun EditTransactionViewState.withAmount(amount: Double): EditTransactionViewState {
            val rate = customExchangeRateState
            return copy(
                amount = amount,
                customExchangeRateState = rate.copy(convertedAmount = rate.exchangeRate?.let { it * amount }),
            )
        }
    }
}
