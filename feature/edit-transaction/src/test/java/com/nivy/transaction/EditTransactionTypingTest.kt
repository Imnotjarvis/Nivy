package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.transaction.EditTransactionViewEvent.OnAmountChanged
import com.nivy.transaction.EditTransactionViewEvent.OnCategoryChanged
import com.nivy.transaction.EditTransactionViewEvent.OnDateTimeChanged
import com.nivy.transaction.EditTransactionViewEvent.OnLeftOutChanged
import com.nivy.transaction.EditTransactionViewEvent.OnTitleChanged
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.LocalDateTime

/**
 * The amount typed in the editor's page, on the number keys at its foot: when they come up, what Enter
 * takes and asks for next, and what else on the page closes them, keeping what's typed.
 */
class EditTransactionTypingTest : EditorTapTest() {
    /** What the page read as the test took a [look]. */
    private var seen = emptyList<String>()
    private val look = { seen = words }

    private var typedInTitle: Boolean? = null
    private val lookAtTitle = { typedInTitle = isTypedIn(Title) }

    @Test
    fun `a new transaction asks for its amount from the first frame, with nothing typed`() {
        // when: the view model still has the last transaction's amount
        open(NewExpense.copy(amount = 99.0, loaded = false), { state = NewExpense.copy(amount = 0.0) }, screen = New)

        // then
        read.first() shouldContainAll listOf("0 EUR", "Enter", "7", "÷")
        read.flatten() shouldNotContain "99.00 EUR"
        words shouldContainAll listOf("0 EUR", "Enter")
        events.shouldBeEmpty()
    }

    @Test
    fun `one filled in with its amount, or saved already, doesn't, until its amount is tapped`() {
        // when
        open(NewExpense, look, tap("42.50 EUR"), screen = New.copy(amount = 42.5))

        // then
        seen shouldNotContain "Enter"
        words shouldContainAll listOf("42.50 EUR", "Enter")

        // when
        open(SampleExpense, look, tap("42.50 EUR"))

        // then
        seen shouldNotContain "Enter"
        words shouldContainAll listOf("42.50 EUR", "Enter")
        events.shouldBeEmpty()
    }

    @Test
    fun `Enter gives what's typed once, and the keys go`() {
        // when
        open(SampleExpense, tap("42.50 EUR"), *keys("12.50+30"), look, tap("Enter"))

        // then
        seen shouldContainAll listOf("12.50+30", "= 42.50 EUR")
        events shouldBe listOf(OnAmountChanged(42.5))
        words shouldContain "42.50 EUR"
        words shouldNotContain "Enter"
    }

    @Test
    fun `a new expense asks for its amount, then its title, then its category`() {
        // when
        open(
            NewExpense.copy(amount = 0.0),
            *keys("7"),
            tap("Enter"),
            lookAtTitle,
            type("Milk", field = Title),
            pressDone(Title),
            look,
            tap("Groceries"),
            screen = New,
        )

        // then
        typedInTitle shouldBe true
        seen shouldContain "Choose category"
        words shouldNotContain "Choose category"
        words shouldNotContain "Enter"
        events shouldBe listOf(OnAmountChanged(7.0), OnTitleChanged("Milk"), OnCategoryChanged(SampleGroceries))
    }

    @Test
    fun `after its amount, a transfer asks for its category, and an expense that has both for nothing`() {
        // when
        open(HolidayMoney, tap("100.00 EUR"), *keys("7"), tap("Enter"))

        // then
        words shouldContain "Choose category"

        // when
        open(SampleExpense, tap("42.50 EUR"), *keys("7"), tap("Enter"), lookAtTitle)

        // then
        words shouldNotContain "Choose category"
        typedInTitle shouldBe false
    }

    @Test
    fun `once its category is chosen first, a new expense asks for its title, or for its amount`() {
        // when: with neither, the title goes first
        open(NewExpense.copy(amount = 0.0), tap("Category"), tap("Groceries"), lookAtTitle, screen = New)

        // then
        typedInTitle shouldBe true
        words shouldNotContain "Enter"

        // when
        open(
            NewExpense.copy(amount = 0.0, initialTitle = "Milk"),
            tap("Category"),
            look,
            tap("Groceries"),
            screen = New,
        )

        // then
        seen shouldNotContain "Enter"
        words shouldContain "Enter"
    }

    @Test
    fun `a title passed over with Enter isn't asked for again after the category, chosen or left at none`() {
        listOf("Groceries", "Done").forEach { choice ->
            withClue(choice) {
                // when
                open(
                    NewExpense.copy(amount = 0.0),
                    *keys("7"),
                    tap("Enter"),
                    pressDone(Title),
                    look,
                    tap(choice),
                    lookAtTitle,
                    screen = New,
                )

                // then
                seen shouldContain "Choose category"
                words shouldNotContain "Choose category"
                typedInTitle shouldBe false
            }
        }
    }

    @Test
    fun `nor is it once the amount is typed again`() {
        // when
        open(
            NewExpense.copy(amount = 0.0),
            *keys("7"),
            tap("Enter"),
            pressDone(Title),
            tap("Groceries"),
            tap("7.00 EUR"),
            *keys("8"),
            tap("Enter"),
            lookAtTitle,
            screen = New,
        )

        // then
        typedInTitle shouldBe false
        words shouldContain "8.00 EUR"
    }

    @Test
    fun `another category for a saved expense without a title doesn't ask for the title`() {
        // when
        open(SampleExpense.copy(initialTitle = null, category = null), tap("Category"), tap("Groceries"), lookAtTitle)

        // then
        events shouldBe listOf(OnCategoryChanged(SampleGroceries))
        typedInTitle shouldBe false
    }

    @Test
    fun `once the app is unlocked, the page has its title, and its keys with what's typed on them`() {
        // when
        open(
            NewExpense.copy(amount = 0.0),
            type("Milk", field = Title),
            tap("0 EUR"),
            *keys("12.50+30"),
            lock(true),
            look,
            lock(false),
            screen = New,
        )

        // then: nothing of it shows while it's locked
        seen.shouldBeEmpty()
        words shouldContainAll listOf("Milk", "12.50+30", "= 42.50 EUR", "Enter")
        events shouldBe listOf(OnTitleChanged("Milk"))
    }

    @Test
    fun `nor does it ask again for what it had asked for`() {
        // when
        open(
            NewExpense.copy(amount = 0.0),
            *keys("7"),
            tap("Enter"),
            pressDone(Title),
            lock(true),
            lock(false),
            look,
            tap("Category"),
            tap("Groceries"),
            lookAtTitle,
            screen = New,
        )

        // then: the list that was open is closed, and the title was passed over
        seen shouldContain "7.00 EUR"
        seen shouldNotContain "Enter"
        seen shouldNotContain "Choose category"
        typedInTitle shouldBe false
    }

    @Test
    fun `Enter doesn't take what isn't an amount, and the keys stay`() {
        // Nothing typed, a sum divided by zero, and one below zero.
        mapOf("" to "0 EUR", "12÷0" to "12÷0", "2−5" to "= -3.00 EUR").forEach { (typed, shown) ->
            withClue("\"$typed\"") {
                // when
                open(NewExpense.copy(amount = 0.0), *keys(typed), tap("Enter"), screen = New)

                // then
                words shouldContainAll listOf(shown, "Enter")
                events.shouldBeEmpty()
            }
        }
    }

    @Test
    fun `anything else on the page closes the keys, keeps what's typed, and goes on`() {
        mapOf(
            tap("Expense") to "Choose transaction type",
            tap("Weekly shop") to "Description",
            tap("Pay with") to "Add account",
            tap("Category") to "Choose category",
            tap("Tags") to "Search tags",
        ).forEach { (step, opened) ->
            withClue(opened) {
                // when
                events.clear()
                open(SampleExpense, tap("42.50 EUR"), *keys("7"), step, look)

                // then: under a sheet the keys aren't up
                events shouldBe listOf(OnAmountChanged(7.0))
                seen shouldContainAll listOf("7.00 EUR", opened)
                seen shouldNotContain "7 EUR"
                seen shouldNotContain "÷"
            }
        }
    }

    @Test
    fun `so do the rows without a sheet, Delete, and the toolbar's menu`() {
        mapOf(
            tapNamed("Delete") to listOf(EditTransactionViewEvent.Delete),
            tap("Nov 3") to listOf(OnDateTimeChanged(LocalDateTime.of(2026, 11, 4, 17, 30))),
            tap("5:30 PM") to listOf(OnDateTimeChanged(LocalDateTime.of(2026, 11, 3, 18, 45))),
            tap("Leave out of statistics") to listOf(OnLeftOutChanged(true)),
            tapNamed("More options") to emptyList(),
        ).forEach { (step, sent) ->
            // when
            events.clear()
            open(SampleExpense, tap("42.50 EUR"), *keys("7"), step)

            // then
            events shouldBe listOf(OnAmountChanged(7.0)) + sent
            words shouldContain "7.00 EUR"
            words shouldNotContain "Enter"
        }
    }

    @Test
    fun `Save takes what's typed too, for a hardware keyboard that gets to it under the keys`() {
        // when
        open(SampleExpense, tap("42.50 EUR"), *keys("7"), tap("Save"))

        // then
        events shouldBe listOf(OnAmountChanged(7.0), EditTransactionViewEvent.Save(closeScreen = true))
    }

    @Test
    fun `closed another way, what isn't an amount is dropped, and the amount there was stays`() {
        // when
        open(SampleExpense, tap("42.50 EUR"), *keys("7÷0"), look, tap("Category"))

        // then
        seen shouldContain "7÷0"
        words shouldContainAll listOf("42.50 EUR", "Choose category")
        events.shouldBeEmpty()
    }

    @Test
    fun `keys opened and closed with nothing typed change nothing`() {
        // when
        open(SampleExpense, tap("42.50 EUR"), tap("Category"), closeSheet(), tap("42.50 EUR"), tap("Enter"))

        // then
        words shouldContain "42.50 EUR"
        words shouldNotContain "Enter"
        events.shouldBeEmpty()
    }

    @Test
    fun `Back closes the keys, keeping what's typed, before it leaves the page`() {
        // when
        var stillOpen = false
        open(
            NewExpense.copy(amount = 0.0),
            *keys("7"),
            pressBack(),
            look,
            { stillOpen = isOpen },
            pressBack(),
            screen = New,
        )

        // then: nothing else is asked for
        events shouldBe listOf(OnAmountChanged(7.0))
        seen shouldContain "7.00 EUR"
        seen shouldNotContain "Enter"
        seen shouldNotContain "Choose category"
        stillOpen shouldBe true
        isOpen shouldBe false
    }

    @Test
    fun `the toolbar's × leaves the page, and what's typed isn't taken`() {
        // when
        open(SampleExpense, tap("42.50 EUR"), *keys("7"), tapNamed("Close"))

        // then
        isOpen shouldBe false
        events.shouldBeEmpty()
    }

    @Test
    fun `the title closes the keys as it's typed in, and the keys take it back from the title`() {
        // when
        open(
            SampleExpense,
            tap("42.50 EUR"),
            *keys("7"),
            tapField(Title),
            look,
            lookAtTitle,
        )

        // then
        events shouldBe listOf(OnAmountChanged(7.0))
        seen shouldNotContain "Enter"
        typedInTitle shouldBe true

        // when
        open(SampleExpense, tapField(Title), tap("42.50 EUR"), lookAtTitle)

        // then
        words shouldContain "Enter"
        typedInTitle shouldBe false
    }

    @Test
    fun `what's typed stays as the account's currency changes under it`() {
        // when: read only once the amount is being typed
        open(
            NewExpense.copy(amount = 0.0, currency = "", loaded = false),
            *keys("7"),
            { state = NewExpense.copy(amount = 0.0, currency = "USD") },
            *keys("+5"),
            screen = New,
        )

        // then
        words shouldContainAll listOf("7+5", "= 12.00 USD")
    }

    @Test
    fun `a transfer's other amount follows the one that's typed, and gives way to a sum`() {
        // when
        open(HolidayMoney, look, tap("100.00 EUR"), *keys("50"))

        // then
        seen shouldContain "108.00 USD"
        words shouldContainAll listOf("50 EUR", "54.00 USD")

        // when
        open(HolidayMoney, tap("100.00 EUR"), *keys("50+25"))

        // then: as the sum's line is what it comes to
        words shouldContainAll listOf("50+25", "= 75.00 EUR")
        words shouldNotContain "81.00 USD"
    }

    @Test
    fun `an income's keys work the same`() {
        // when
        open(Income, tap("2,100.00 EUR"), *keys("9"), tap("Enter"), screen = Saved.copy(type = TransactionType.INCOME))

        // then
        events shouldBe listOf(OnAmountChanged(9.0))
    }
}
