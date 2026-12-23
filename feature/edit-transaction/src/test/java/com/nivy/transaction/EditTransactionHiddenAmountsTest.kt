package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.HiddenAmountsTest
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
 */
class EditTransactionHiddenAmountsTest : HiddenAmountsTest() {
    // What holds the page's state that a rotation keeps; none between the page it takes down and the next.
    private var kept: SaveableStateRegistry? by mutableStateOf(SaveableStateRegistry(restoredValues = null) { true })

    @Test
    fun `a saved expense's amount is hidden`() {
        amountsLeftOn { Page(SampleExpense) } shouldBe emptySet()

        said shouldContain "Hidden"
        words shouldContain "Groceries"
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

    // Brings the number keys up on the hidden amount, taps [keys], and enters what it then has.
    private fun typed(vararg keys: String): Array<() -> Unit> =
        arrayOf(tap("Hidden"), *keys.map(::tap).toTypedArray(), tap("Enter"))

    // Takes the page down and draws it anew with what it saved for that alone, as a rotation does.
    private fun rotation(): Array<() -> Unit> {
        var saved = emptyMap<String, List<Any?>>()
        return arrayOf(
            {
                saved = checkNotNull(kept).performSave()
                kept = null
            },
            { kept = SaveableStateRegistry(restoredValues = saved) { true } },
        )
    }

    // The editor of [opened], which takes the amounts typed in it as the app does.
    @Composable
    private fun Page(opened: EditTransactionViewState, screen: EditTransactionScreen? = null) {
        var state by remember { mutableStateOf(opened) }
        OnPhone {
            kept?.let {
                CompositionLocalProvider(LocalSaveableStateRegistry provides it) {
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
