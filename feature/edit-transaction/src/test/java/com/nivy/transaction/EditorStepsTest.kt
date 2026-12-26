package com.nivy.transaction

import com.nivy.base.model.TransactionType
import com.nivy.data.model.Category
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.shouldBe
import org.junit.Test

class EditorStepsTest {
    private val steps = EditorSteps(isNew = true)
    private val groceries = category("Groceries")
    private val food = category("Food & Drinks")

    @Test
    fun `once the amount is in, a blank title is asked for first, then the category`() {
        steps.afterAmount(title = "", type = TransactionType.EXPENSE, category = null) shouldBe Next.Title
        steps.afterAmount(title = "", type = TransactionType.EXPENSE, category = groceries) shouldBe Next.Title
        steps.afterAmount(title = "Lidl", type = TransactionType.EXPENSE, category = null) shouldBe Next.Category
        steps.afterAmount(title = "Lidl", type = TransactionType.EXPENSE, category = groceries) shouldBe Next.None
    }

    @Test
    fun `a transfer's title isn't asked for`() {
        steps.afterAmount(title = "", type = TransactionType.TRANSFER, category = null) shouldBe Next.Category
        steps.afterAmount(title = "", type = TransactionType.TRANSFER, category = groceries) shouldBe Next.None
        steps.afterCategory(title = "", type = TransactionType.TRANSFER, amount = 7.0) shouldBe Next.None
    }

    @Test
    fun `a new transaction's category goes on to its blank title once, then to its amount`() {
        steps.afterCategory(title = "", type = TransactionType.EXPENSE, amount = 0.0) shouldBe Next.Title
        steps.afterCategory(title = "", type = TransactionType.EXPENSE, amount = 0.0) shouldBe Next.Amount
        steps.afterCategory(title = "", type = TransactionType.EXPENSE, amount = 7.0) shouldBe Next.None
        // The title wasn't passed over: the amount still asks for it.
        steps.afterAmount(title = "", type = TransactionType.EXPENSE, category = groceries) shouldBe Next.Title
    }

    @Test
    fun `a title left blank isn't asked for again once it's done`() {
        // when
        steps.onTitleDone()

        // then
        steps.afterCategory(title = "", type = TransactionType.EXPENSE, amount = 7.0) shouldBe Next.None
        steps.afterAmount(title = "", type = TransactionType.EXPENSE, category = null) shouldBe Next.Category
    }

    @Test
    fun `a saved transaction's category doesn't ask for its title`() {
        EditorSteps(isNew = false)
            .afterCategory(title = "", type = TransactionType.EXPENSE, amount = 7.0) shouldBe Next.None
    }

    @Test
    fun `a title done brings its suggestion's category unless one is chosen, and with none asks for one`() {
        afterTitle(chosen = null, suggested = groceries) shouldBe AfterTitle.Choose(groceries)
        afterTitle(chosen = food, suggested = groceries) shouldBe AfterTitle.Keep
        afterTitle(chosen = food, suggested = null) shouldBe AfterTitle.Keep
        afterTitle(chosen = null, suggested = null) shouldBe AfterTitle.Ask
    }

    private fun category(name: String) = previewCategory(name)
}
