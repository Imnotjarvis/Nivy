package com.nivy.budgets

import androidx.compose.foundation.layout.BoxWithConstraints
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.design.system.colors.GreenDark
import com.nivy.ui.testing.PageTapTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.util.UUID

/** What the budget editor saves. */
class BudgetModalTapTest : PageTapTest() {
    @Test
    fun `a category or an account that's gone isn't counted as picked, nor saved`() {
        // given: a budget that still holds a category and an account deleted since
        val food = previewCategory("Food")
        val cash = previewAccount("Cash", GreenDark)
        val budget = Budget(
            id = BudgetId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Eating"),
            amount = PositiveDouble.unsafe(450.0),
            categories = listOf(CategoryId(UUID.randomUUID()), food.id),
            accounts = listOf(AccountId(UUID.randomUUID())),
            orderNum = 0.0,
        )
        val modal = BudgetModalData(budget, "EUR", categories = listOf(food), accounts = listOf(cash))
        val saved = mutableListOf<Budget>()

        // when
        tapThrough(tap("Save")) {
            NivyPreview {
                BoxWithConstraints {
                    BudgetModal(
                        modal = modal,
                        onCreate = { _, _, _, _ -> },
                        onEdit = { saved += it },
                        onDelete = {},
                        dismiss = {},
                    )
                }
            }
        }

        // then
        words shouldContain "1 picked; none means all spending"
        words shouldContain "None picked, so every account counts"
        saved shouldBe listOf(budget.copy(categories = listOf(food.id), accounts = emptyList()))
    }
}
