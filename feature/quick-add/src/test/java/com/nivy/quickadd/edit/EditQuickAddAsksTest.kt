package com.nivy.quickadd.edit

import com.nivy.base.model.TransactionType
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnAmountChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnCategoryChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnDelete
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnSave
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnTitleChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnTypeChanged
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * What the quick add editor asks for: a new one for what it lacks, one thing after the other, a saved one for
 * nothing. And what closes its number keys, how its amount is left empty, and what it shows until it's read.
 */
class EditQuickAddAsksTest : QuickAddTapTest() {
    /** What the page read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    /** What the page asked for each time the test checked. */
    private val asked = mutableListOf<String?>()
    private val check: () -> Unit = {
        asked += when {
            "Choose payment type" in words -> "type"
            "Enter" in words -> "amount"
            "Choose category" in words -> "category"
            isTypedIn(Title) -> "title"
            else -> null
        }
    }

    @Test
    fun `a new quick add asks for its type, its amount, its category and its title, in turn`() {
        // when
        open(
            NewQuickAdd,
            check,
            tap("Income"),
            check,
            *keys("3.5"),
            tap("Enter"),
            check,
            tap("Bar"),
            check,
            screen = BlankQuickAdd,
        )

        // then
        asked shouldBe listOf("type", "amount", "category", "title")
        events shouldBe listOf(
            OnTypeChanged(TransactionType.INCOME),
            OnAmountChanged(3.5),
            OnCategoryChanged(SampleBar),
        )
    }

    @Test
    fun `the keys come up once the type's dialog closes, without a choice too, and not under it`() {
        // when
        open(NewQuickAdd, look, closeSheet(), check, screen = BlankQuickAdd)

        // then
        seen shouldContain "Choose payment type"
        seen shouldNotContain "Enter"
        asked shouldBe listOf("amount")
        events.shouldBeEmpty()
    }

    @Test
    fun `Enter with nothing typed leaves it to any amount, and goes on`() {
        // when
        open(
            NewQuickAdd,
            look,
            tap("Enter"),
            check,
            tap("Bar"),
            check,
            screen = BlankQuickAdd.copy(accountId = SampleBank.id.value),
        )

        // then: it's an answer, not asked for again
        seen shouldContainAll listOf("Any amount", "Enter")
        asked shouldBe listOf("category", "title")
        words shouldContain "Any amount"
        events shouldBe listOf(OnCategoryChanged(SampleBar))
    }

    @Test
    fun `an amount taken away leaves it to any amount`() {
        // when
        open(SampleCoffee, tap("3.50 EUR"), *Array(4) { tapNamed("Backspace") }, look, tap("Enter"))

        // then
        seen shouldContain "Any amount"
        events shouldBe listOf(OnAmountChanged(0.0))
        words shouldContain "Any amount"
        words shouldNotContain "Enter"
    }

    @Test
    fun `one made from a transaction is asked for nothing it has`() {
        // when
        open(SampleCoffee, check, screen = QuickAddOfTransaction)

        // then
        asked shouldBe listOf(null)
        events.shouldBeEmpty()
    }

    @Test
    fun `made from a transaction without a category, or a title, it asks for that`() {
        // when
        open(
            SampleCoffee.copy(category = null, initialTitle = null),
            check,
            tap("Bar"),
            check,
            screen = QuickAddOfTransaction.copy(categoryId = null, title = null),
        )

        // then
        asked shouldBe listOf("category", "title")

        // when
        asked.clear()
        open(SampleCoffee.copy(initialTitle = null), check, screen = QuickAddOfTransaction.copy(title = null))

        // then
        asked shouldBe listOf("title")
    }

    @Test
    fun `no title at all is an answer too, not asked for again as something else changes`() {
        // when
        open(
            SampleCoffee.copy(initialTitle = null),
            check,
            pressDone(Title),
            check,
            tap("3.50 EUR"),
            *keys("7"),
            tap("Enter"),
            check,
            tap("Category"),
            tap("Eating out"),
            check,
            screen = QuickAddOfTransaction.copy(title = null),
        )

        // then
        asked shouldBe listOf("title", null, null, null)
    }

    @Test
    fun `what a new one has isn't asked for again as it changes`() {
        // when
        open(
            SampleCoffee,
            check,
            tap("3.50 EUR"),
            *keys("7"),
            tap("Enter"),
            check,
            tap("Category"),
            tap("Eating out"),
            check,
            tap("Expense"),
            tap("Income"),
            check,
            screen = QuickAddOfTransaction,
        )

        // then
        asked shouldBe listOf(null, null, null, null)
    }

    @Test
    fun `a saved one is asked for nothing as it changes`() {
        // when
        open(
            NewQuickAdd,
            check,
            tap("Any amount"),
            *keys("7"),
            tap("Enter"),
            check,
            tap("Category"),
            tap("Bar"),
            check,
        )

        // then
        asked shouldBe listOf(null, null, null)
        events shouldBe listOf(OnAmountChanged(7.0), OnCategoryChanged(SampleBar))
    }

    @Test
    fun `once the app is unlocked, the page is as it was left, and asks for nothing by itself`() {
        // when: locked over the amount half typed, then over the list of categories
        open(
            NewQuickAdd,
            closeSheet(),
            *keys("3."),
            lock(true),
            look,
            lock(false),
            check,
            *keys("5"),
            tap("Enter"),
            check,
            lock(true),
            lock(false),
            check,
            tap("Category"),
            tap("Bar"),
            check,
            screen = BlankQuickAdd,
        )

        // then: the list is closed, and what's still to come is asked for in turn
        seen.shouldBeEmpty()
        asked shouldBe listOf("amount", "category", null, "title")
        events shouldBe listOf(OnAmountChanged(3.5), OnCategoryChanged(SampleBar))
    }

    @Test
    fun `Back closes the keys, keeping what's typed, before it leaves the page`() {
        // when
        var stillOpen = false
        open(
            NewQuickAdd,
            *keys("7"),
            pressBack(),
            check,
            { stillOpen = isOpen },
            pressBack(),
            screen = BlankQuickAdd.copy(accountId = SampleBank.id.value),
        )

        // then: nothing else is asked for
        events shouldBe listOf(OnAmountChanged(7.0))
        asked shouldBe listOf(null)
        stillOpen shouldBe true
        isOpen shouldBe false
    }

    @Test
    fun `anything else on the page closes the keys, keeps what's typed, and goes on`() {
        mapOf(
            tap("Expense") to "Choose payment type",
            tap("Pay with") to "Add account",
            tap("Category") to "Choose category",
        ).forEach { (step, opened) ->
            withClue(opened) {
                // when
                events.clear()
                open(PaidByCard, tap("3.50 EUR"), *keys("7"), step, look)

                // then: under a sheet the keys aren't up
                events shouldBe listOf(OnAmountChanged(7.0))
                seen shouldContainAll listOf("7.00 EUR", opened)
                seen shouldNotContain "÷"
            }
        }
    }

    @Test
    fun `Save takes what's typed too, for a hardware keyboard that gets to it under the keys`() {
        // when
        open(SampleCoffee, tap("3.50 EUR"), *keys("7"), tap("Save"))

        // then
        events shouldBe listOf(OnAmountChanged(7.0), OnSave)
    }

    @Test
    fun `Delete closes the keys first, keeping what's typed, for its Undo to bring back`() {
        // when
        open(SampleCoffee, tap("3.50 EUR"), *keys("7"), tapNamed("Delete"))

        // then
        events shouldBe listOf(OnAmountChanged(7.0), OnDelete)
    }

    @Test
    fun `until a saved one is read, the page shows nothing of the last one, and not that it has no amount`() {
        // when: the view model still has another quick add
        open(PaidByCard.copy(loaded = false), look, { state = SampleLunch })

        // then
        seen shouldContainAll listOf("Expense title", "Pay with", "Category", "Save")
        seen shouldNotContainAnyOf listOf("3.50 EUR", "Any amount", "Coffee", "Visa", "Bar")
        words shouldContainAll listOf("Any amount", "Lunch", "Bank", "Eating out")
        events.shouldBeEmpty()
    }

    @Test
    fun `until a new one is read, the page shows what it was opened with, and asks for nothing`() {
        // when: the view model still has another quick add
        open(
            SampleLunch.copy(loaded = false),
            check,
            look,
            { state = SampleCoffee.copy(category = null) },
            check,
            screen = QuickAddOfTransaction.copy(categoryId = null),
        )

        // then
        asked shouldBe listOf(null, "category")
        seen shouldContain "Coffee"
        seen shouldNotContainAnyOf listOf("Lunch", "Eating out", "Bank")
    }

    @Test
    fun `a title typed before a saved one is read doesn't replace its own, a new one's stays`() {
        // when
        open(PaidByCard.copy(loaded = false), type("Tea", field = Title), { state = SampleLunch })

        // then
        events.shouldBeEmpty()
        words shouldContain "Lunch"

        // when
        open(
            SampleCoffee.copy(initialTitle = null, loaded = false),
            type("Tea", field = Title),
            { state = SampleCoffee.copy(initialTitle = null) },
            screen = QuickAddOfTransaction.copy(title = null),
        )

        // then
        events shouldBe listOf(OnTitleChanged("Tea"))
        words shouldContain "Tea"
    }
}
