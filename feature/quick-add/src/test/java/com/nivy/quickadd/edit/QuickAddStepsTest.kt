package com.nivy.quickadd.edit

import com.nivy.navigation.EditQuickAddScreen
import com.nivy.wallet.ui.edit.core.ItemFormState
import com.nivy.wallet.ui.edit.core.NewItemStep
import com.nivy.wallet.ui.edit.core.NewItemStep.Amount
import com.nivy.wallet.ui.edit.core.NewItemStep.Category
import com.nivy.wallet.ui.edit.core.NewItemStep.Title
import com.nivy.wallet.ui.edit.core.NewItemStep.Type
import com.nivy.wallet.ui.edit.core.lacks
import io.kotest.matchers.shouldBe
import org.junit.Test

/** What a quick add's editor still asks for, of what a new one can lack: a schedule isn't. */
class QuickAddStepsTest {
    @Test
    fun `one with nothing given lacks everything, its type too`() {
        lackedBy(NewQuickAdd, opened = BlankQuickAdd) shouldBe listOf(Type, Amount, Category, Title)
    }

    @Test
    fun `one made from a transaction has its type, and lacks what the transaction doesn't have`() {
        lackedBy(SampleCoffee, opened = QuickAddOfTransaction) shouldBe emptyList()
        lackedBy(NewQuickAdd, opened = QuickAddOfTransaction) shouldBe listOf(Amount, Category, Title)
        lackedBy(SampleCoffee, opened = QuickAddOfTransaction, title = "  ") shouldBe listOf(Title)
    }

    @Test
    fun `a saved one is asked for nothing`() {
        lackedBy(NewQuickAdd, opened = SavedQuickAdd) shouldBe emptyList()
    }

    private fun lackedBy(
        quickAdd: ItemFormState,
        opened: EditQuickAddScreen,
        title: String = quickAdd.initialTitle.orEmpty(),
    ): List<NewItemStep> = NewItemStep.entries.filter {
        quickAdd.lacks(it, opened.quickAddId, typeGiven = opened.accountId != null, scheduled = true, title)
    }
}
