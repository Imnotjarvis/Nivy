package com.nivy.wallet.domain.logic

import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.CategoryRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class SmartTitleSuggestionsLogicTest {
    private val groceries = category("Groceries")
    private val restaurant = category("Restaurant")
    private val orderFood = category("Order food")
    private val dao = FakeTransactionDao()
    private val logic = SmartTitleSuggestionsLogic(
        transactionDao = dao,
        categoryRepository = mockk<CategoryRepository> {
            coEvery { findAll() } returns listOf(groceries, restaurant, orderFood)
            coEvery { findById(any()) } returns null
            coEvery { findById(groceries.id) } returns groceries
        },
    )
    private val food = UUID.randomUUID()

    @Test
    fun `a category's titles come most used first`() = runTest {
        // given
        save("groceries", "Gas", "Groceries ", "Gym", "gym", "Groceries", category = food)

        // when
        val suggestions = logic.suggest(title = null, categoryId = food, accountId = null)

        // then
        suggestions.map { it.title } shouldBe listOf("Groceries", "Gym", "Gas")
    }

    @Test
    fun `titles that start with what's typed are suggested, in any case`() = runTest {
        // given
        save("Lunch", "lunch at work", "Brunch", "Lunch")

        // when
        val suggestions = logic.suggest(title = "lun", categoryId = null, accountId = null)

        // then
        suggestions.map { it.title } shouldBe listOf("Lunch", "lunch at work")
    }

    @Test
    fun `a title is suggested once, as it's written most`() = runTest {
        // given
        save("cena con amici", "Cena con amici", "Cena Con Amici", "Cena con amici ")
        save("Cena con amici", "CENA con amici", category = food)

        // when
        val suggestions = logic.suggest(title = "cen", categoryId = food, accountId = null)

        // then
        suggestions.map { it.title } shouldBe listOf("Cena con amici")
    }

    @Test
    fun `each title brings the category it's in most, and of those it's in as often, the one it was in last`() =
        runTest {
            // given: on one account
            val bank = UUID.randomUUID()
            listOf(
                Triple("Supermarket", groceries, "2026-11-01T10:00:00Z"),
                Triple("supermarket", groceries, "2026-10-01T10:00:00Z"),
                Triple("Supermarket", restaurant, "2026-11-20T10:00:00Z"),
                Triple("Pizza", restaurant, "2026-10-01T20:00:00Z"),
                Triple("Pizza", orderFood, "2026-11-01T20:00:00Z"),
                Triple("Bar Roma", null, "2026-11-02T08:00:00Z"),
            ).forEach { (title, category, dateTime) ->
                dao.save(
                    TransactionEntity(
                        accountId = bank,
                        type = TransactionType.EXPENSE,
                        amount = 1.0,
                        title = title,
                        dateTime = Instant.parse(dateTime),
                        categoryId = category?.id?.value,
                    )
                )
            }

            // when
            val suggestions = logic.suggest(title = null, categoryId = null, accountId = bank)

            // then
            suggestions shouldBe listOf(
                TitleSuggestion("Supermarket", groceries),
                TitleSuggestion("Pizza", orderFood),
                TitleSuggestion("Bar Roma", null),
            )
        }

    @Test
    fun `a title's category is the one it's in most, whatever its capitals, and none of a longer title's`() = runTest {
        // given
        save("CONAD", "Conad ", category = groceries.id.value)
        save("Conad", category = restaurant.id.value)
        save("Conad City", "Conad City", "Conad City", category = orderFood.id.value)
        save("Bar Roma")
        save("Gym", category = food)

        // then
        logic.categoryOf(" conad") shouldBe groceries
        logic.categoryOf("Conad%") shouldBe null
        logic.categoryOf("Bar Roma") shouldBe null
        // Its category was deleted since.
        logic.categoryOf("Gym") shouldBe null
    }

    private suspend fun save(vararg titles: String, category: UUID? = null) = titles.forEach { title ->
        dao.save(
            TransactionEntity(
                accountId = UUID.randomUUID(),
                type = TransactionType.EXPENSE,
                amount = 1.0,
                title = title,
                categoryId = category,
            )
        )
    }

    private fun category(name: String) = Category(
        name = NotBlankTrimmedString.unsafe(name),
        color = ColorInt(0),
        icon = null,
        id = CategoryId(UUID.nameUUIDFromBytes(name.toByteArray())),
        orderNum = 0.0,
    )
}
