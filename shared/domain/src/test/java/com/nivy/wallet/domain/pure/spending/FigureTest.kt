package com.nivy.wallet.domain.pure.spending

import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.shouldBe
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** Which flows a stats page's figure counts, by its kind and its categories. */
class FigureTest {
    @Test
    fun `each kind counts what the stats screens count under its name`() {
        counted(FigureKind.Income) shouldBe listOf(Salary)
        counted(FigureKind.Expenses) shouldBe listOf(Rent, Lunch, Shoes, LoanRepayment)
        counted(FigureKind.Purchases) shouldBe listOf(Rent, Lunch, Shoes)
        counted(FigureKind.Fixed) shouldBe Flows.fixed()
        counted(FigureKind.Chosen) shouldBe Flows.chosen()
    }

    @Test
    fun `a category's figure counts its own, and the purchases without one are a category too`() {
        counted(FigureKind.Purchases, FigureCategories.Only(Food.id)) shouldBe listOf(Lunch)
        counted(FigureKind.Purchases, FigureCategories.Only(null)) shouldBe listOf(Rent)
    }

    @Test
    fun `the others are every category but those drawn on their own`() {
        counted(FigureKind.Purchases, FigureCategories.AllBut(setOf(Food.id))) shouldBe listOf(Rent, Shoes)
        counted(FigureKind.Purchases, FigureCategories.AllBut(setOf(Food.id, null))) shouldBe listOf(Shoes)
    }

    private fun counted(kind: FigureKind, categories: FigureCategories = FigureCategories.All): List<Flow> =
        Flows.filter(Figure(kind, ClosedTimeRange(Instant.EPOCH, Instant.EPOCH), categories)::counts)

    private companion object {
        val Food = category("Food", 1L)
        val Clothes = category("Clothes", 2L)

        val Salary = flow(1_650.0, income = true, purchase = false)
        val Rent = flow(550.0, recurring = true)
        val Lunch = flow(12.0, Food)
        val Shoes = flow(80.0, Clothes)
        val LoanRepayment = flow(200.0, recurring = true, purchase = false)
        val Flows = listOf(Salary, Rent, Lunch, Shoes, LoanRepayment)

        fun category(name: String, n: Long) = Category(
            id = CategoryId(UUID(9L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            color = ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )

        fun flow(
            amount: Double,
            category: Category? = null,
            income: Boolean = false,
            recurring: Boolean = false,
            purchase: Boolean = true,
        ) = LocalDate.of(2026, 11, 3).let { day ->
            Flow(
                amount = amount,
                income = income,
                day = day,
                made = day.atTime(12, 0),
                title = null,
                category = category,
                account = null,
                recurring = recurring,
                purchase = purchase,
            )
        }
    }
}
