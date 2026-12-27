package com.nivy.wallet.ui.edit.core

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.ManagedRetainedValuesStore
import androidx.compose.runtime.retain.withLocalRetainedValuesStore
import com.nivy.base.model.AmountGroup
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.ui.component.amount.amountKeys
import com.nivy.wallet.utils.AmountKind
import com.nivy.wallet.utils.AmountPrivacy
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.util.Locale

/** An editor's amount as it's typed in its page: when the keys close, and what they give then. */
class AmountTypingTest {
    private val phoneLanguage = Locale.getDefault()

    // What the page did, in turn: the amounts it was given, and the steps its taps went on with.
    private val done = mutableListOf<Any>()

    @Before
    fun setUp() {
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(phoneLanguage)
        AmountPrivacy.hidden = false
        AmountPrivacy.groups = AmountGroup.All
        AppNumberFormat.chosen = NumberDisplayFormat.Default
    }

    @Test
    fun `Enter gives what's typed once, and closes the keys`() {
        // given
        val typing = typing(amount = 42.5)
        typing.open()
        typing.press("12.50+30")
        typing.typedAmount shouldBe 42.5
        done.shouldBeEmpty()

        // when
        val entered = typing.enter()

        // then
        entered shouldBe true
        typing.isOpen shouldBe false
        done shouldBe listOf(42.5)
        // Closed already, it gives nothing more.
        typing.close()
        done shouldBe listOf(42.5)
    }

    @Test
    fun `anything else on the page closes the keys and keeps what's typed, then goes on`() {
        // given
        val typing = typing(amount = 42.5)
        val chooseCategory = typing.closing { done += "category" }
        typing.open()
        typing.press("7")

        // when
        chooseCategory()

        // then
        typing.isOpen shouldBe false
        done shouldBe listOf(7.0, "category")
        // With the keys down it only goes on.
        chooseCategory()
        done shouldBe listOf(7.0, "category", "category")
    }

    @Test
    fun `what isn't an amount isn't entered, and is dropped once the keys close another way`() {
        // Nothing typed, all of it taken away, a sum divided by zero, and one below zero.
        listOf("", "5<", "12÷0", "2−5").forEach { keys ->
            withClue("\"$keys\"") {
                // given
                val typing = typing(amount = 0.0, startsOpen = true)
                typing.press(keys)

                // when
                val entered = typing.enter()

                // then
                entered shouldBe false
                typing.isOpen shouldBe true
                typing.close()
                typing.isOpen shouldBe false
                done.shouldBeEmpty()
            }
        }
    }

    @Test
    fun `the amount there was stays when what replaces it isn't one`() {
        // given
        val typing = typing(amount = 42.5)
        typing.open()
        typing.press("+÷0")
        typing.shown.text shouldBe "42.50÷0"

        // when
        typing.close()

        // then
        done.shouldBeEmpty()
        typing.shown.text shouldBe "42.50"
        // Opened again, it starts from that amount.
        typing.open()
        typing.press("+1")
        typing.typedAmount shouldBe 43.5
    }

    @Test
    fun `opening the keys alone changes nothing`() {
        // given
        val typing = typing(amount = 42.555)
        typing.open()
        typing.typedAmount shouldBe null

        // when: the amount there is, which Enter takes as it is
        val entered = typing.enter()

        // then
        entered shouldBe true
        typing.isOpen shouldBe false
        done.shouldBeEmpty()
    }

    @Test
    fun `the amount and its currency follow the page's until a key changes them`() {
        // given: a new transaction, whose account is still being read
        val edited = mutableStateOf(EditedAmount(0.0, currency = "", emptyAmount = null))
        val typing = AmountTyping(edited, mutableStateOf(::given), EditorKeys(startsUp = true))
        typing.shown.isEmpty shouldBe true

        // when
        edited.value = EditedAmount(2.2, currency = "EUR", emptyAmount = null)

        // then
        typing.shown.text shouldBe "2.20"
        typing.press("10÷3")
        // What's typed stays, in the currency the amount has by then.
        edited.value = EditedAmount(2.2, currency = "BTC", emptyAmount = null)
        typing.currency shouldBe "BTC"
        typing.shown.text shouldBe "10÷3"
        typing.shown.comesTo shouldBe "3.333333333"
        typing.enter()
        done shouldBe listOf(3.333333333)
    }

    @Test
    fun `an amount that can be left empty is 0 once it's emptied`() {
        // given: a quick add of 5 euros
        val typing = typing(amount = 5.0, emptyAmount = "Any amount")
        typing.open()
        typing.press("<")
        typing.shown.isEmpty shouldBe true

        // when
        val entered = typing.enter()

        // then
        entered shouldBe true
        done shouldBe listOf(0.0)
        // A sum divided by zero still isn't one.
        typing.open()
        typing.press("5÷0")
        typing.enter() shouldBe false
    }

    @Test
    fun `what's typed so far is 0 while there's nothing to enter`() {
        // given
        val typing = typing(amount = 42.5)
        typing.open()
        typing.typedAmount shouldBe null

        // then
        typing.press("8")
        typing.typedAmount shouldBe 8.0
        typing.press("÷0")
        typing.typedAmount shouldBe 0.0
        typing.press("<<<")
        typing.typedAmount shouldBe 0.0
    }

    @Test
    fun `while amounts are hidden, one shows once it's typed, and any does while the keys are up`() {
        // given
        AmountPrivacy.hidden = true
        val edited = mutableStateOf(EditedAmount(42.5, "EUR", emptyAmount = null))
        val typing = AmountTyping(
            edited = edited,
            onAmountChange = mutableStateOf({ edited.value = edited.value.copy(amount = it) }),
            keys = EditorKeys(startsUp = false),
        )
        typing.isHidden shouldBe true

        // when: the keys are opened, and closed as they came
        typing.open()
        typing.isHidden shouldBe false
        typing.enter()

        // then
        typing.isHidden shouldBe true

        // when
        typing.open()
        typing.press("7")
        typing.enter()

        // then
        typing.isHidden shouldBe false
        // Any other amount wasn't typed here.
        edited.value = edited.value.copy(amount = 99.0)
        typing.isHidden shouldBe true
        // None at all shows, as there's nothing to hide.
        edited.value = edited.value.copy(amount = 0.0)
        typing.isHidden shouldBe false
    }

    @Test
    fun `a saved amount hides by its kind, as that changes on the page`() {
        // given: an expense, whose type is changed to income as it's edited
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = setOf(AmountGroup.SPENDING)
        val edited = mutableStateOf(EditedAmount(42.5, "EUR", emptyAmount = null, AmountKind.Spending))
        val typing = AmountTyping(edited, mutableStateOf(::given), EditorKeys(startsUp = false))
        typing.isHidden shouldBe true

        // when
        edited.value = edited.value.copy(kind = AmountKind.Income)

        // then
        typing.isHidden shouldBe false
        // One whose kind isn't said hides with any.
        edited.value = EditedAmount(42.5, "EUR", emptyAmount = null)
        typing.isHidden shouldBe true
    }

    @Test
    fun `the page's typing has the kind it's given`() {
        // given
        AmountPrivacy.hidden = true
        AmountPrivacy.groups = setOf(AmountGroup.INCOME)

        listOf(AmountKind.Income to true, AmountKind.Spending to false).forEach { (kind, hidden) ->
            lateinit var typing: AmountTyping
            runComposeTest(
                present = {
                    typing = rememberAmountTyping(42.5, currency = "EUR", kind = kind, onAmountChange = ::given)
                },
            ) {
                // then
                withClue(kind) { typing.isHidden shouldBe hidden }
            }
        }
    }

    @Test
    fun `another number format, which would read what's typed as another amount, starts it again`() {
        // given: a quick add of 42.50 euros, whose amount can be left empty
        lateinit var typing: AmountTyping

        runComposeTest(
            present = {
                typing = rememberAmountTyping(
                    amount = 42.5,
                    currency = "EUR",
                    startsOpen = true,
                    emptyAmount = "Any amount",
                    onAmountChange = ::given,
                )
            },
            // when
            actions = {
                typing.press("1234.5")
                AppNumberFormat.chosen = NumberDisplayFormat.COMMA
            },
        ) {
            // then: neither 1.2345 nor, as with nothing typed, 0
            typing.isOpen shouldBe true
            typing.enter() shouldBe true
            done.shouldBeEmpty()
            typing.shown.text shouldBe "42,50"
        }
    }

    @Test
    fun `drawn anew, the page has its keys as they were, with what's typed on them`() {
        // given: a new transaction's, whose keys are up from the first frame
        val kept = ManagedRetainedValuesStore()
        drawn(kept) { press("12.50+30") }

        // then: up, with a sum half typed
        drawn(kept) {
            isOpen shouldBe true
            shown.text shouldBe "12.50+30"
            enter()
        }
        // Closed, they stay so.
        drawn(kept) { isOpen shouldBe false }
        done shouldBe listOf(42.5)
    }

    @Test
    fun `an amount typed here shows once the page is drawn anew too, while amounts are hidden`() {
        // given
        AmountPrivacy.hidden = true
        val kept = ManagedRetainedValuesStore()
        drawn(kept, amount = 7.0) { press("7") }
        drawn(kept, amount = 7.0) { enter() }

        // then
        drawn(kept, amount = 7.0) {
            isOpen shouldBe false
            isHidden shouldBe false
        }
        drawn(ManagedRetainedValuesStore(), amount = 7.0) {
            enter()
            isHidden shouldBe true
        }
    }

    @Test
    fun `drawn anew in another language, the page has its keys as they were`() {
        // given
        val kept = ManagedRetainedValuesStore()
        drawn(kept) { press("1234.5") }

        // when: one that writes numbers the same
        Locale.setDefault(Locale.UK)

        // then
        drawn(kept) {
            isOpen shouldBe true
            typedAmount shouldBe 1234.5
        }

        // when: one with a decimal comma
        Locale.setDefault(Locale.GERMANY)

        // then: up, but not with 1.2345
        drawn(kept) {
            isOpen shouldBe true
            typedAmount shouldBe null
            press("12.5")
            enter()
        }
        done shouldBe listOf(12.5)

        // when
        Locale.setDefault(Locale.US)

        // then: closed, they stay so
        drawn(kept) { isOpen shouldBe false }
    }

    /** What [check] finds of the typing of a page that opens, or comes back with what's [kept]. */
    private fun drawn(
        kept: ManagedRetainedValuesStore,
        amount: Double = 0.0,
        check: AmountTyping.() -> Unit,
    ) = runComposeTest(
        present = {
            withLocalRetainedValuesStore(kept) {
                rememberAmountTyping(amount, currency = "EUR", startsOpen = true, onAmountChange = ::given)
            }
        },
        verify = check,
    )

    private fun typing(amount: Double, startsOpen: Boolean = false, emptyAmount: String? = null) = AmountTyping(
        edited = mutableStateOf(EditedAmount(amount, "EUR", emptyAmount)),
        onAmountChange = mutableStateOf(::given),
        keys = EditorKeys(startsUp = startsOpen),
    )

    private fun given(amount: Double) {
        done += amount
    }

    private fun AmountTyping.press(keys: String) = amountKeys(keys).forEach { press(it) }
}
