package com.nivy.wallet.ui.edit.core

import com.nivy.wallet.ui.edit.core.NewItemStep.Amount
import com.nivy.wallet.ui.edit.core.NewItemStep.Category
import com.nivy.wallet.ui.edit.core.NewItemStep.Schedule
import com.nivy.wallet.ui.edit.core.NewItemStep.Title
import com.nivy.wallet.ui.edit.core.NewItemStep.Type
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a new item is asked for, one thing after the other. */
class NewItemStepsTest {
    private val steps = NewItemSteps()

    @Test
    fun `what it lacks is asked for in turn, its type first and its title last`() {
        val everything: (NewItemStep) -> Boolean = { true }

        steps.next(everything) shouldBe Type
        steps.after(Type, everything) shouldBe Amount
        steps.after(Amount, everything) shouldBe Category
        steps.after(Category, everything) shouldBe Schedule
        steps.after(Schedule, everything) shouldBe Title
        steps.after(Title, everything) shouldBe null
    }

    @Test
    fun `what it has isn't asked for`() {
        steps.next(lacking(Schedule, Title)) shouldBe Schedule
        steps.after(Amount, lacking(Schedule, Title)) shouldBe Schedule
        steps.after(Schedule, lacking(Title)) shouldBe Title
        steps.after(Category, lacking()) shouldBe null
    }

    @Test
    fun `what's done and left empty isn't asked for again`() {
        // when: no category
        steps.after(Category, lacking(Category, Schedule)) shouldBe Schedule

        // then
        steps.after(Schedule, lacking(Category, Title)) shouldBe Title
    }

    @Test
    fun `what was closed without an answer is asked for after the next that's done`() {
        // when: the category was asked for and closed, and the schedule set by itself
        steps.after(Amount, lacking(Category, Schedule, Title)) shouldBe Category

        // then
        steps.after(Schedule, lacking(Category, Title)) shouldBe Category
    }

    @Test
    fun `after its type only its amount is asked for, as the type can be changed at any time`() {
        steps.after(Type, lacking(Amount, Category)) shouldBe Amount
        steps.after(Type, lacking(Category, Title)) shouldBe null
    }

    @Test
    fun `what it opens with is asked for once, as its page can be drawn anew while it's open`() {
        // given
        steps.next(lacking(Amount, Title)) shouldBe Amount

        // then
        steps.first(lacking(Amount, Title)) shouldBe Amount
        steps.first(lacking(Amount, Title)) shouldBe null
        // The rest still is, in turn.
        steps.after(Amount, lacking(Amount, Title)) shouldBe Title
    }

    private fun lacking(vararg steps: NewItemStep): (NewItemStep) -> Boolean = { it in steps }
}
