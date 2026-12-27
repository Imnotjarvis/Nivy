package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.navigation.EditPlannedScreen
import com.nivy.navigation.EditTransactionScreen
import com.nivy.navigation.MainScreen
import com.nivy.navigation.Navigation
import io.kotest.matchers.shouldBe
import org.junit.Test

class EditorActionTest {
    @Test
    fun `a new transaction can only be planned instead`() {
        editorActions(saved = false, repeatable = false, canBecomePlanned = true) shouldBe listOf(EditorAction.PlanIt)
    }

    @Test
    fun `a saved and paid transaction can be copied, repeated as a planned payment and saved as a quick add`() {
        editorActions(saved = true, repeatable = true, canBecomePlanned = false) shouldBe listOf(
            EditorAction.Duplicate,
            EditorAction.Repeat,
            EditorAction.QuickAdd,
        )
    }

    @Test
    fun `a planned payment's occurrence or a loan's record can only be copied`() {
        editorActions(saved = true, repeatable = false, canBecomePlanned = false) shouldBe listOf(
            EditorAction.Duplicate,
        )
    }

    @Test
    fun `a saved transaction without a date can be copied and planned`() {
        editorActions(saved = true, repeatable = false, canBecomePlanned = true) shouldBe listOf(
            EditorAction.Duplicate,
            EditorAction.PlanIt,
        )
    }

    @Test
    fun `a new transaction with a date has nothing in the menu`() {
        editorActions(saved = false, repeatable = false, canBecomePlanned = false) shouldBe emptyList()
    }

    @Test
    fun `planned instead, repeated or saved as a quick add, it's paid with the card chosen for it`() {
        val paidByCard = NewExpense.copy(creditCard = SampleVisa)

        paidByCard.planned("Groceries").creditCardId shouldBe SampleVisa.id.value
        paidByCard.repeated("Groceries", transactionId = null).creditCardId shouldBe SampleVisa.id.value
        paidByCard.quickAdd("Groceries").creditCardId shouldBe SampleVisa.id.value
        NewExpense.planned("Groceries").creditCardId shouldBe null
    }

    @Test
    fun `planned from a widget's editor, with nothing under it, the new editor closes to the main page`() {
        // given
        val planned = EditPlannedScreen(plannedPaymentRuleId = null, type = TransactionType.EXPENSE)
        val nav = Navigation()
        nav.navigateTo(EditTransactionScreen(initialTransactionId = null, type = TransactionType.EXPENSE))

        // when
        leave(nav, planned)

        // then
        nav.currentScreen shouldBe planned
        nav.back()
        nav.currentScreen shouldBe MainScreen
    }
}
