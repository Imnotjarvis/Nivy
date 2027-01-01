package com.nivy.transactions

import androidx.compose.foundation.text.BasicText
import com.nivy.base.model.TransactionType
import com.nivy.navigation.TransactionsScreen
import com.nivy.ui.testing.BackToPageTest
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import io.kotest.matchers.floats.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Test
import java.time.Instant
import java.util.UUID

/** Where an account's and a category's pages, opened one from the other, are once they're gone back to. */
class TransactionsBackTest : BackToPageTest() {
    private val food = previewCategory("Food")
    private val bankPage = PageSample.State.copy(
        content = PageSample.Content.copy(
            history = (1L..12L).map { id ->
                TransactionHistoryEntry(
                    previewTransaction(
                        type = TransactionType.EXPENSE,
                        account = PageSample.Bank,
                        amount = 3.8,
                        time = Instant.parse("2026-11-24T08:00:00Z"),
                        title = "Coffee",
                        category = food.id,
                        id = UUID(1, id),
                    )
                )
            }.toImmutableList(),
            categories = persistentListOf(food),
        ),
    )
    private val foodPage = bankPage.copy(content = bankPage.content.copy(account = null, category = food))

    @Test
    fun `back from an editor, then from the account it's in, the category's page is where it was left`() {
        val ofFood = TransactionsScreen(categoryId = food.id.value)
        var category: Float? = null
        var account: Float? = null
        var back = 0
        var backAgain = 0

        // when
        go(
            { navigation.navigateTo(ofFood) },
            scrollDown,
            { category = places.last() },
            tap("Bank"),
            scrollDown,
            scrollDown,
            { account = places.last() },
            tap("Coffee"),
            {
                places.last() shouldBe null
                back = places.size
                navigation.back()
            },
            {
                backAgain = places.size
                navigation.back()
            },
            timeProvider = PageSample.Today24,
        ) { shown ->
            if (shown is TransactionsScreen) {
                UI(screen = shown, state = if (shown == ofFood) foodPage else bankPage, onEvent = {})
            } else {
                BasicText("Another page")
            }
        }

        // then
        navigation.currentScreen shouldBe ofFood
        checkNotNull(category) shouldBeGreaterThan 0f
        account shouldNotBe category
        places.subList(back, backAgain).filterNotNull().distinct() shouldBe listOf(account)
        places.drop(backAgain).filterNotNull().distinct() shouldBe listOf(category)
    }
}
