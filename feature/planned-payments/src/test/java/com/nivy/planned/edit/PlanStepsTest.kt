package com.nivy.planned.edit

import com.nivy.navigation.EditPlannedScreen
import com.nivy.wallet.ui.edit.core.NewItemStep
import com.nivy.wallet.ui.edit.core.NewItemStep.Amount
import com.nivy.wallet.ui.edit.core.NewItemStep.Category
import com.nivy.wallet.ui.edit.core.NewItemStep.Schedule
import com.nivy.wallet.ui.edit.core.NewItemStep.Title
import com.nivy.wallet.ui.edit.core.NewItemStep.Type
import com.nivy.wallet.ui.edit.core.lacks
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a plan's editor still asks for, of what a new plan can lack. */
class PlanStepsTest {
    @Test
    fun `a plan with nothing given lacks everything, its type too`() {
        lackedBy(NewPlan, opened = BlankPlan) shouldBe listOf(Type, Amount, Category, Schedule, Title)
    }

    @Test
    fun `one made from a transaction has its type, and lacks what the transaction doesn't have`() {
        lackedBy(WithoutSchedule, opened = PlanOfTransaction) shouldBe listOf(Schedule)
        lackedBy(NewPlan, opened = PlanOfTransaction) shouldBe listOf(Amount, Category, Schedule, Title)
    }

    @Test
    fun `a schedule is there with a day and how often, or that it's once, and a blank title is none`() {
        lackedBy(SampleRent, opened = PlanOfTransaction) shouldBe emptyList()
        lackedBy(Deposit, opened = PlanOfTransaction) shouldBe emptyList()
        // A plan of a saved transaction starts on its date: that alone isn't a schedule.
        lackedBy(WithoutSchedule.copy(startDate = December1), opened = PlanOfTransaction) shouldBe listOf(Schedule)
        lackedBy(SampleRent, opened = PlanOfTransaction, title = "  ") shouldBe listOf(Title)
    }

    @Test
    fun `a saved plan is asked for nothing`() {
        lackedBy(NewPlan, opened = SavedPlan) shouldBe emptyList()
    }

    private fun lackedBy(
        plan: EditPlannedScreenState,
        opened: EditPlannedScreen,
        title: String = plan.form.initialTitle.orEmpty(),
    ): List<NewItemStep> = NewItemStep.entries.filter {
        plan.form.lacks(
            step = it,
            savedItem = opened.plannedPaymentRuleId,
            typeGiven = opened.accountId != null,
            scheduled = plan.schedule != ScheduleShown.None,
            title = title,
        )
    }
}
