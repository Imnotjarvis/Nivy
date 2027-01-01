package com.nivy.budgets

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalInspectionMode
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.GreenDark
import com.nivy.ui.testing.PageTapTest
import com.nivy.ui.testing.TestLock
import com.nivy.ui.testing.phoneAt2x
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.collections.shouldNotContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** What the budget editor saves, and what it has once the app was locked over it and unlocked. */
class BudgetModalTapTest : PageTapTest() {
    private val food = previewCategory("Food")
    private val cash = previewAccount("Cash", GreenDark)
    private val lock = TestLock()
    private val saved = mutableListOf<Budget>()
    private val created = mutableListOf<List<Any>>()

    @Test
    fun `a category or an account that's gone isn't counted as picked, nor saved`() {
        // given: a budget that still holds a category and an account deleted since
        val budget = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Eating"),
            amount = PositiveDouble.unsafe(450.0),
            categories = listOf(CategoryId(UUID.randomUUID()), food.id),
            accounts = listOf(AccountId(UUID.randomUUID())),
            orderNum = 0.0,
        )

        // when
        open(budget, tap("Save"))

        // then
        words shouldContain "1 picked; none means all spending"
        words shouldContain "None picked, so every account counts"
        saved shouldBe listOf(budget.copy(categories = listOf(food.id), accounts = emptyList()))
    }

    @Test
    fun `a picked category tapped again is taken back, and the account stays`() {
        // given
        val budget = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Eating"),
            amount = PositiveDouble.unsafe(450.0),
            categories = listOf(food.id),
            accounts = listOf(cash.id),
            orderNum = 0.0,
        )

        // when
        open(budget, tap("Food"), tap("Save"))

        // then
        saved shouldBe listOf(budget.copy(categories = emptyList()))
    }

    @Test
    fun `a new budget half filled in as the app locks is there once it's unlocked, and is added with all of it`() {
        // when
        open(
            budget = null,
            type("Groceries", field = 0),
            tap("Food"),
            tap("Cash"),
            tap("0.00 EUR"),
            *keys("400"),
            tap("Enter"),
            *lock.steps,
            tap("Add"),
        )

        // then
        created shouldBe listOf(
            listOf(
                NotBlankTrimmedString.unsafe("Groceries"),
                PositiveDouble.unsafe(400.0),
                listOf(food.id),
                listOf(cash.id),
            )
        )
    }

    @Test
    fun `the keyboard comes up for a new budget's name as the dialog opens, not once the app is unlocked`() {
        // given
        val typing = mutableListOf<Boolean>()
        val look = { typing += isTypedIn(field = 0) }

        // when
        open(budget = null, look, *lock.steps, look)

        // then
        typing shouldBe listOf(true, false)
    }

    @Test
    fun `the number pad comes back with what was typed on it, and only if it was open`() {
        // when
        open(budget = null, *lock.steps)

        // then
        words shouldContain "Create budget"
        words shouldNotContain "Enter"

        // when
        open(budget = null, tap("0.00 EUR"), *keys("40"), *lock.steps, *keys("0"))

        // then
        words shouldContainAll listOf("400 EUR", "Enter")
    }

    // Tall enough for the whole dialog.
    private fun open(budget: Budget?, vararg steps: () -> Unit) {
        val modal = BudgetModalData(budget, "EUR", categories = listOf(food), accounts = listOf(cash))
        tapThrough(*steps, phone = phoneAt2x(height = 2_400)) {
            lock.Under {
                NivyPreview {
                    // The keypad asks the app for a setting of its own, which a preview doesn't have.
                    CompositionLocalProvider(LocalInspectionMode provides true) {
                        BudgetModal(
                            modal = modal,
                            onCreate = { name, amount, categories, accounts ->
                                created += listOf(name, amount, categories, accounts)
                            },
                            onEdit = { saved += it },
                            onDelete = {},
                            dismiss = {},
                        )
                    }
                }
            }
        }
    }
}
