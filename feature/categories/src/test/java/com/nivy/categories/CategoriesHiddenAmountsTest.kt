package com.nivy.categories

import androidx.compose.runtime.Composable
import com.nivy.base.model.AmountGroup
import com.nivy.ui.testing.HiddenAmountsTest
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldContain
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import org.junit.Test

/**
 * Categories with their amounts hidden: none can be read on the cards, whole or compact; with only some
 * of them hidden, just the others.
 */
class CategoriesHiddenAmountsTest : HiddenAmountsTest() {
    @Test
    fun `no amount can be read on the categories' cards`() {
        // when
        val left = amountsLeftOn { CategoriesSample(isDark = false) }

        // then
        left shouldBe emptySet()
        said shouldContain "Hidden"
    }

    @Test
    fun `nor on the compact ones`() {
        // when
        val left = amountsLeftOn { CategoriesSample(isDark = false, compact = true) }

        // then
        left shouldBe emptySet()
        said shouldContain "Hidden"
    }

    @Test
    fun `with only the balances hidden, the cards say all they said`() {
        amountsLeftOn(hiding = setOf(AmountGroup.BALANCES)) { Categories() } shouldBe Income + Spending + Both
    }

    @Test
    fun `with the income hidden, a card with some says only its expenses`() {
        listOf(setOf(AmountGroup.INCOME), setOf(AmountGroup.BALANCES, AmountGroup.INCOME)).forEach { hidden ->
            // when
            val left = amountsLeftOn(hiding = hidden) { Categories() }

            // then: what Salary and Shopping come to is hidden, what Groceries does isn't
            left shouldBe Spending
            said.count { it == "Hidden" } shouldBe 2
        }
    }

    @Test
    fun `with the spending hidden, a card with some says only its income`() {
        // when
        val left = amountsLeftOn(hiding = setOf(AmountGroup.SPENDING)) { Categories() }

        // then
        left shouldBe Income
        said.count { it == "Hidden" } shouldBe 2
    }

    @Test
    fun `a compact card shows what it comes to while nothing in it is hidden`() {
        amountsLeftOn(hiding = setOf(AmountGroup.INCOME)) { Categories(compact = true) } shouldBe
            setOf("-340.50 EUR")
    }

    // One with only income, one with only expenses and one with both.
    @Composable
    private fun Categories(compact: Boolean = false) = NivyPreview {
        UI(
            state = CategoriesScreenState(
                baseCurrency = "EUR",
                categories = persistentListOf(
                    data("Salary", income = 2_400.0, expenses = 0.0),
                    data("Groceries", income = 0.0, expenses = 340.5),
                    data("Shopping", income = 20.0, expenses = 350.0),
                ),
                compactCategoriesModeEnabled = compact,
                showCategorySearchBar = false,
            )
        )
    }

    private fun data(name: String, income: Double, expenses: Double) = CategoryData(
        category = previewCategory(name),
        monthlyBalance = income - expenses,
        monthlyExpenses = expenses,
        monthlyIncome = income,
    )

    private companion object {
        // What the cards say of each group, and of both together: a month's figures as they're written, and
        // with their label, as TalkBack reads them.
        val Income = setOf(
            "+2,400.00 EUR",
            "2,400.00 EUR",
            "Income this month, 2,400.00 EUR",
            "0.00 EUR",
            "Income this month, 0.00 EUR",
            "20.00 EUR",
            "Income this month, 20.00 EUR",
        )
        val Spending = setOf(
            "-340.50 EUR",
            "340.50 EUR",
            "Expenses this month, 340.50 EUR",
            "0.00 EUR",
            "Expenses this month, 0.00 EUR",
            "350.00 EUR",
            "Expenses this month, 350.00 EUR",
        )
        val Both = setOf("-330.00 EUR")
    }
}
