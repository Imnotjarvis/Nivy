package com.nivy.transaction

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.navigation.EditTransactionScreen
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.utils.AmountPrivacy
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/**
 * While the app hides its amounts, a saved transaction's doesn't read in its editor until another is
 * typed, and what's typed does; a transfer's converted amount goes with it, and its rate always reads.
 */
class EditTransactionHiddenAmountsTest : HiddenAmountsTest() {
    // What holds the page's state that a rotation keeps; none between the page it takes down and the next.
    private var kept: SaveableStateRegistry? by mutableStateOf(SaveableStateRegistry(restoredValues = null) { true })

    @Test
    fun `a saved expense's amount is hidden`() {
        amountsLeftOn { Editor(SampleExpense) } shouldBe emptySet()

        said shouldContain "Hidden"
        words shouldContain "Groceries at Lidl"
    }

    @Test
    fun `another amount typed over a saved one shows, also after a rotation`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough(*typed("7", "7")) { Editor(SampleExpense) }

        // then
        words shouldContain "77.00 EUR"
        said shouldNotContain "Hidden"

        // when
        tapThrough(*typed("7", "7"), *rotation()) { Editor(SampleExpense) }

        // then
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `a saved amount stays hidden after a rotation, and when the keypad is left as it opened`() {
        amountsLeftOn(*rotation()) { Editor(SampleExpense) } shouldBe emptySet()
        said shouldContain "Hidden"

        // when: the keypad, which shows what it opens on, is opened and Enter pressed
        AmountPrivacy.hidden = true
        tapThrough(*typed()) { Editor(SampleExpense) }

        // then
        said shouldContain "Hidden"
        words shouldNotContain "42.50 EUR"
    }

    @Test
    fun `a new expense's amount shows, at 0 and as it's typed`() {
        AmountPrivacy.hidden = true

        // when: the keypad opens over it by itself, and is closed
        tapThrough(closeSheet()) { Editor(NewExpense, isNew = true) }

        // then
        words shouldContain "0.00 EUR"

        // when
        tapThrough(tap("7"), tap("7"), tap("Enter")) { Editor(NewExpense, isNew = true) }

        // then
        words shouldContain "77.00 EUR"
    }

    @Test
    fun `an amount a new expense is filled in with was saved elsewhere, so it's hidden`() {
        amountsLeftOn { Editor(SampleExpense, isNew = true, filledIn = SampleExpense.amount) } shouldBe emptySet()

        said shouldContain "Hidden"
    }

    @Test
    fun `a saved transfer's two amounts are hidden, and its rate stays`() {
        AmountPrivacy.hidden = true

        // when
        tapThrough { Editor(SampleTransfer) }

        // then
        said shouldContain "Hidden"
        words shouldContain "**** USD"
        words shouldContain "1 EUR = 1.08 USD"
        said.filter { "42.5" in it || "45.9" in it }.shouldBeEmpty()
    }

    @Test
    fun `what a transfer comes to hides as soon as the app's amounts do`() {
        amountsLeftOn(mayStay = setOf("1 EUR = 1.08 USD")) { Editor(SampleTransfer) } shouldBe emptySet()
    }

    @Test
    fun `an amount typed in a transfer shows, and what it comes to with it`() {
        AmountPrivacy.hidden = true

        tapThrough(*typed("1", "0", "0")) { Editor(SampleTransfer) }

        words shouldContain "100.00 EUR"
        words shouldContain "108.00 USD"
    }

    // Opens the keypad on the hidden amount, taps its [keys], and enters what it then has.
    private fun typed(vararg keys: String): Array<() -> Unit> =
        arrayOf(tapNamed("Hidden"), *keys.map(::tap).toTypedArray(), tap("Enter"))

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
    private fun Editor(opened: EditTransactionViewState, isNew: Boolean = false, filledIn: Double? = null) {
        var state by remember { mutableStateOf(opened) }
        NivyPreview(timeProvider = FixedTime) {
            kept?.let {
                CompositionLocalProvider(
                    // The keypad asks the app for a setting of its own, which a preview doesn't have.
                    LocalInspectionMode provides true,
                    LocalSaveableStateRegistry provides it,
                ) {
                    UI(
                        screen = EditTransactionScreen(
                            initialTransactionId = UUID(0, 1).takeUnless { isNew },
                            type = state.transactionType,
                            amount = filledIn,
                        ),
                        state = state,
                        onEvent = { event ->
                            if (event is EditTransactionViewEvent.OnAmountChanged) {
                                state = state.withAmount(event.newAmount)
                            }
                        },
                    )
                }
            }
        }
    }

    private companion object {
        /** November 7, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 7, 12, 0))

        // Its title and category are in, so that neither is asked for after its amount.
        val NewExpense = SampleExpense.copy(amount = 0.0)

        fun EditTransactionViewState.withAmount(amount: Double): EditTransactionViewState {
            val rate = customExchangeRateState
            return copy(
                amount = amount,
                customExchangeRateState = rate.copy(convertedAmount = rate.exchangeRate?.let { it * amount }),
            )
        }
    }
}
