package com.nivy.quickadd.edit

import com.nivy.base.model.TransactionType
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnPayWithChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnToAccountChanged
import com.nivy.wallet.ui.edit.core.ItemFormState
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * What the quick add editor's rows read, each its name and what the quick add has, in their order on the
 * panel, and what a tap on each of them does.
 */
class QuickAddRowsTest : QuickAddTapTest() {
    /** What the page read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    @Test
    fun `a quick add says what it's paid from and its category, or offers one`() {
        rowsOf(SampleCoffee) shouldBe listOf("Pay with: Bank", "Category: Bar")
        rowsOf(NewQuickAdd) shouldBe listOf("Pay with: Bank", "Category: Add")
    }

    @Test
    fun `paid with a card it names the card and the account`() {
        rowsOf(PaidByCard) shouldBe listOf("Pay with: Visa, Charged to Bank", "Category: Bar")
    }

    @Test
    fun `an income says where the money is added, and a transfer where from and where to`() {
        rowsOf(SampleCoffee.copy(type = TransactionType.INCOME)) shouldBe listOf("Add money to: Bank", "Category: Bar")
        rowsOf(ToSavings) shouldBe listOf("From: Bank", "To: Savings", "Category: Add")
        rowsOf(ToSavings.copy(toAccount = null)) shouldBe listOf("From: Bank", "To: Choose", "Category: Add")
    }

    @Test
    fun `it's its type, amount, title and rows, without a description or a schedule`() {
        // when
        open(PaidByCard)

        // then
        words shouldBe listOf(
            "Expense",
            "3.50 EUR",
            "Coffee",
            "Pay with",
            "Visa",
            "Charged to Bank",
            "Category",
            "Bar",
            "Save",
        )
    }

    @Test
    fun `an account chosen on its sheet, or its card, pays from now on, and is sent once`() {
        // when
        open(SampleCoffee, tap("Pay with"), look, tap("Savings"))

        // then
        seen shouldContainAll listOf("Bank", "1,284.30 EUR", "Visa", "Savings", "5,400.00 EUR", "Add account")
        events shouldBe listOf(OnPayWithChanged(SampleSavings, creditCard = null))
        words shouldContain "Savings"
        words shouldNotContain "Add account"

        // when
        events.clear()
        open(SampleCoffee, tap("Pay with"), tap("Visa"))

        // then
        events shouldBe listOf(OnPayWithChanged(SampleBank, SampleVisa))
        words shouldContainAll listOf("Visa", "Charged to Bank")
    }

    @Test
    fun `the card chosen has no month to move its charge by, as each use has its own`() {
        // when
        open(PaidByCard, tap("Pay with"), { seen = chosen() })

        // then
        seen shouldContain "Visa"
        words shouldNotContain "A month later"
    }

    @Test
    fun `where a transfer goes is chosen among the accounts, without their cards`() {
        // when
        open(ToSavings.copy(toAccount = null), tap("To"), look, tap("Savings"))

        // then
        seen shouldNotContain "Visa"
        events shouldBe listOf(OnToAccountChanged(SampleSavings))
        words shouldNotContain "Choose"
    }

    @Test
    fun `a new account is made over the sheet, which stays open`() {
        // when
        open(SampleCoffee, tap("Pay with"), tap("Add account"))

        // then
        words shouldContainAll listOf("New account", "5,400.00 EUR")
        events.shouldBeEmpty()
    }

    // The panel's rows from the top, each "Its name: what it has", as they're read after the title.
    private fun rowsOf(state: ItemFormState): List<String> {
        open(state)
        val account = when (state.type) {
            TransactionType.EXPENSE -> "Pay with"
            TransactionType.INCOME -> "Add money to"
            TransactionType.TRANSFER -> "From"
        }
        val rows = mutableListOf<MutableList<String>>()
        // The last word is the main action's, at the page's foot.
        words.dropWhile { it != account }.dropLast(1).forEach { word ->
            if (word in setOf(account, "To", "Category")) rows += mutableListOf(word) else rows.last() += word
        }
        return rows.map { "${it.first()}: ${it.drop(1).joinToString()}" }
    }
}
