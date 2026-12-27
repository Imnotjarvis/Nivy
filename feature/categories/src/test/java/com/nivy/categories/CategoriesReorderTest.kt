package com.nivy.categories

import androidx.compose.ui.geometry.Offset
import com.nivy.ui.testing.FingerTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/** What the Categories page sends once a finger puts its categories in another order. */
class CategoriesReorderTest : FingerTest() {
    private val state = CategoriesScreenState(
        allCategories = persistentListOf(data("Food", orderNum = 0.0), data("Transport", orderNum = 1.0)),
        reorderModalVisible = true,
        compactCategoriesModeEnabled = false,
        showCategorySearchBar = false,
    )
    private val events = mutableListOf<CategoriesScreenEvent>()

    @Test
    fun `the new order goes with each category numbered by its place`() {
        // when: the first category is dragged past the other
        touches({ NivyPreview { UI(state = state, onEvent = events::add) } }) {
            touch(listOf(firstHandle(), firstHandle() + Offset(x = 0f, y = 160f)))
            rest()
            touch(listOf(part("reorder_done").center))
        }

        // then
        val sent = events.filterIsInstance<CategoriesScreenEvent.OnReorder>().single()
        sent.newOrder.map { it.category.name.value to it.category.orderNum } shouldBe
            listOf("Transport" to 0.0, "Food" to 1.0)
    }

    // On the first row's handle, at 2 pixels a dp: it's 24 dp in, and the list starts 24 dp under the
    // dialog's title.
    private fun firstHandle() = Offset(x = 72f, y = part("Reorder").bottom + 48f + 44f)

    private fun data(name: String, orderNum: Double) = CategoryData(
        category = previewCategory(name, orderNum = orderNum),
        monthlyBalance = 0.0,
        monthlyExpenses = 0.0,
        monthlyIncome = 0.0,
    )
}
