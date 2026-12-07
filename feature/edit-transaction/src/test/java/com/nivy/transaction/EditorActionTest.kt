package com.nivy.transaction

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
}
