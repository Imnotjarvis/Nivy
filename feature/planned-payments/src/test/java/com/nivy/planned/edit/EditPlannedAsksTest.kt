package com.nivy.planned.edit

import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.planned.edit.EditPlannedScreenEvent.OnRuleChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnAmountChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnCategoryChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnDelete
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnSave
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnTitleChanged
import com.nivy.wallet.ui.edit.core.ItemFormEvent.OnTypeChanged
import com.nivy.wallet.ui.theme.modal.PlanSchedule
import io.kotest.assertions.withClue
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.collections.shouldNotContainAnyOf
import io.kotest.matchers.shouldBe
import org.junit.Test

/**
 * What the planned payment editor asks for: a new plan for what it lacks, one thing after the other, a saved
 * one for nothing. And what closes its number keys, and what it shows until its plan is read.
 */
class EditPlannedAsksTest : PlanTapTest() {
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
            "Schedule" in words -> "schedule"
            isTypedIn(Title) -> "title"
            else -> null
        }
    }

    // As the schedule dialog has it unless it's changed.
    private val monthly = PlanSchedule(
        startDate = November16.localNow(),
        oneTime = false,
        intervalN = 1,
        intervalType = IntervalType.MONTH,
        endDate = null,
    )

    @Test
    fun `a new plan asks for its type, its amount, its category, its schedule and its title, in turn`() {
        // when
        open(
            NewPlan,
            check,
            tap("Income"),
            check,
            *keys("950"),
            tap("Enter"),
            check,
            tap("Housing"),
            check,
            tap("Done"),
            check,
            screen = BlankPlan,
        )

        // then
        asked shouldBe listOf("type", "amount", "category", "schedule", "title")
        events shouldBe listOf(
            OnTypeChanged(TransactionType.INCOME),
            OnAmountChanged(950.0),
            OnCategoryChanged(SampleHousing),
            OnRuleChanged(monthly),
        )
    }

    @Test
    fun `the keys come up once the type's dialog closes, without a choice too, and not under it`() {
        // when
        open(NewPlan, look, closeSheet(), check, screen = BlankPlan)

        // then
        seen shouldContain "Choose payment type"
        seen shouldNotContain "Enter"
        asked shouldBe listOf("amount")
        events.shouldBeEmpty()
    }

    @Test
    fun `a plan made from a transaction asks for its schedule, and for nothing it has`() {
        // when
        open(WithoutSchedule, check, tap("Done"), check, screen = PlanOfTransaction)

        // then
        asked shouldBe listOf("schedule", null)
        events shouldBe listOf(OnRuleChanged(monthly))
    }

    @Test
    fun `made from a transaction without an amount, or a category, it asks for that first`() {
        // when
        open(
            WithoutSchedule.withForm { copy(amount = 0.0) },
            check,
            *keys("950"),
            tap("Enter"),
            check,
            screen = PlanOfTransaction.copy(amount = 0.0),
        )

        // then
        read.first() shouldContain "Enter"
        asked shouldBe listOf("amount", "schedule")

        // when
        asked.clear()
        open(
            WithoutSchedule.withForm { copy(category = null) },
            check,
            tap("Housing"),
            check,
            screen = PlanOfTransaction.copy(categoryId = null),
        )

        // then
        asked shouldBe listOf("category", "schedule")
    }

    @Test
    fun `what a new plan has isn't asked for again as it changes`() {
        // when
        open(
            SampleRent,
            check,
            tap("950.00 EUR"),
            *keys("7"),
            tap("Enter"),
            check,
            tap("Category"),
            tap("Fun"),
            check,
            tap("Repeats"),
            tap("Done"),
            check,
            tap("Expense"),
            tap("Income"),
            check,
            screen = PlanOfTransaction,
        )

        // then
        asked shouldBe listOf(null, null, null, null, null)
    }

    @Test
    fun `no category at all is an answer too, and one made in the dialog`() {
        // when: Done without a category
        open(
            WithoutSchedule.withForm { copy(category = null, initialTitle = null) },
            tap("Done"),
            check,
            tap("Done"),
            check,
            screen = PlanOfTransaction.copy(categoryId = null, title = null),
        )

        // then
        asked shouldBe listOf("schedule", "title")

        // when
        asked.clear()
        open(
            WithoutSchedule.withForm { copy(category = null) },
            tap("Add new"),
            type("Garden", field = NewCategory),
            tap("Add"),
            check,
            screen = PlanOfTransaction.copy(categoryId = null),
        )

        // then
        asked shouldBe listOf("schedule")
    }

    @Test
    fun `no title at all is an answer too, not asked for again as something else changes`() {
        // when
        open(
            SampleRent.withForm { copy(initialTitle = null) },
            check,
            pressDone(Title),
            check,
            tap("950.00 EUR"),
            *keys("7"),
            tap("Enter"),
            check,
            tap("Category"),
            tap("Fun"),
            check,
            tap("Repeats"),
            tap("Done"),
            check,
            screen = PlanOfTransaction.copy(title = null),
        )

        // then
        asked shouldBe listOf("title", null, null, null, null)
    }

    @Test
    fun `a schedule closed without an answer is asked for once the title is done`() {
        // when
        open(
            WithoutSchedule.withForm { copy(initialTitle = null) },
            check,
            closeSheet(),
            check,
            type("Rent", field = Title),
            pressDone(Title),
            check,
            screen = PlanOfTransaction.copy(title = null),
        )

        // then
        asked shouldBe listOf("schedule", null, "schedule")
    }

    @Test
    fun `a saved plan is asked for nothing as it changes`() {
        // when
        open(
            SampleRent.withForm { copy(initialTitle = null, category = null) },
            check,
            tap("950.00 EUR"),
            *keys("7"),
            tap("Enter"),
            check,
            tap("Repeats"),
            tap("Done"),
            check,
            tap("Category"),
            tap("Fun"),
            check,
        )

        // then
        asked shouldBe listOf(null, null, null, null)
    }

    @Test
    fun `once the app is unlocked, the page is as it was left, and asks for nothing by itself`() {
        // when: locked over the amount half typed, then over the list of categories
        open(
            NewPlan,
            closeSheet(),
            *keys("95"),
            lock(true),
            look,
            lock(false),
            check,
            *keys("0"),
            tap("Enter"),
            check,
            lock(true),
            lock(false),
            check,
            tap("Category"),
            tap("Housing"),
            check,
            screen = BlankPlan,
        )

        // then: the list is closed, and what's still to come is asked for in turn
        seen.shouldBeEmpty()
        asked shouldBe listOf("amount", "category", null, "schedule")
        events shouldBe listOf(OnAmountChanged(950.0), OnCategoryChanged(SampleHousing))
    }

    @Test
    fun `Enter with nothing typed keeps the keys up`() {
        // when
        open(NewPlan, tap("Enter"), screen = BlankPlan.copy(accountId = SampleBank.id.value))

        // then
        words shouldContainAll listOf("0 EUR", "Enter")
        events.shouldBeEmpty()
    }

    @Test
    fun `Back closes the keys, keeping what's typed, before it leaves the page`() {
        // when
        var stillOpen = false
        open(
            NewPlan,
            *keys("7"),
            pressBack(),
            check,
            { stillOpen = isOpen },
            pressBack(),
            screen = BlankPlan.copy(accountId = SampleBank.id.value),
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
            tap("The flat on Rue Oberkampf") to "Description",
            tap("Pay with") to "Add account",
            tap("Category") to "Choose category",
            tap("Repeats") to "Schedule",
        ).forEach { (step, opened) ->
            withClue(opened) {
                // when
                events.clear()
                open(PaidByCard, tap("950.00 EUR"), *keys("7"), step, look)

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
        open(SampleRent, tap("950.00 EUR"), *keys("7"), tap("Save"))

        // then
        events shouldBe listOf(OnAmountChanged(7.0), OnSave)
    }

    @Test
    fun `Delete closes the keys first, keeping what's typed, for its Undo to bring back`() {
        // when
        open(SampleRent, tap("950.00 EUR"), *keys("7"), tapNamed("Delete"))

        // then
        events shouldBe listOf(OnAmountChanged(7.0), OnDelete)
    }

    @Test
    fun `until its plan is read, the page shows nothing of the last one, and nothing to save`() {
        // when: the view model still has another plan
        open(PaidByCard.withForm { copy(loaded = false) }, look, { state = Deposit })

        // then
        seen shouldContainAll listOf("Expense title", "Add description", "Pay with", "Planned for", "Save")
        seen shouldNotContainAnyOf listOf("950.00 EUR", "Rent", "Visa", "Housing", "Repeats", "Every month")
        words shouldContainAll listOf("1,500.00 EUR", "Deposit", "Bank", "Housing", "Nov 20")
        events.shouldBeEmpty()
    }

    @Test
    fun `until a new plan is read, the page shows what it was opened with, and asks for nothing`() {
        // when: the view model still has another plan
        open(
            Deposit.withForm { copy(category = null, loaded = false) },
            check,
            look,
            { state = WithoutSchedule },
            check,
            screen = PlanOfTransaction,
        )

        // then
        asked shouldBe listOf(null, "schedule")
        seen shouldContain "Rent"
        seen shouldNotContainAnyOf listOf("Deposit", "1,500.00 EUR", "Bank")
    }

    @Test
    fun `a title typed before a saved plan is read doesn't replace the plan's, a new plan's stays`() {
        // when
        open(PaidByCard.withForm { copy(loaded = false) }, type("Flat", field = Title), { state = SampleRent })

        // then
        events.shouldBeEmpty()
        words shouldContain "Rent"

        // when
        open(
            WithoutSchedule.withForm { copy(initialTitle = null, loaded = false) },
            type("Flat", field = Title),
            { state = WithoutSchedule.withForm { copy(initialTitle = null) } },
            screen = PlanOfTransaction.copy(title = null),
        )

        // then
        events shouldBe listOf(OnTitleChanged("Flat"))
        words shouldContain "Flat"
    }

    private companion object {
        /** The name of a category that's made, after the page's title and the categories' search. */
        const val NewCategory = 2
    }
}
