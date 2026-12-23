package com.nivy.search.usecase

import com.nivy.base.TestDispatchersProvider
import com.nivy.data.model.AccountId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Tag
import com.nivy.data.model.TagAssociation
import com.nivy.data.model.TagId
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.TagRepository
import com.nivy.design.system.colors.Palette
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class SearchTransactionsUseCaseTest {
    private val eatingOut = previewCategory("Eating out", id = UUID(1, 1))
    private val groceries = previewCategory("Groceries", id = UUID(1, 2))
    private val bank = previewAccount("Main Bank", Palette.Blue, id = UUID(2, 1))
    private val cash = previewAccount("Cash", Palette.Green, id = UUID(2, 2))
    private val oldCard = previewAccount("Old card", Palette.Red3, id = UUID(2, 3)).copy(archived = true)

    private val pizza = expense("Pizzeria da Gino", 24.5, category = eatingOut.id, note = "With Anna")
    private val market = expense("Market", 45.9, category = groceries.id, account = cash.id)
    private val untitled = expense(title = null, 12.0, account = oldCard.id)
    private val withdrawal = transfer("Withdrawal", from = 100.0 to "EUR", to = 108.4 to "USD")
    private val all = listOf(pizza, market, untitled, withdrawal)

    private val holiday = tag("Holiday")
    private val withFriends = tag("With friends")
    private val unused = tag("Unused")
    private val links = mapOf(holiday.id to listOf(pizza, withdrawal), withFriends.id to listOf(untitled))
    private val tagRepository = mockk<TagRepository> {
        coEvery { findAll() } returns listOf(holiday, withFriends, unused)
        coEvery { findByAllAssociatedIdForTagId(any()) } answers {
            firstArg<List<TagId>>().filter { it in links }.associateWith { tag ->
                links.getValue(tag).map { TagAssociation(tag, AssociationId(it.id.value)) }
            }
        }
    }

    private val useCase = SearchTransactionsUseCase(tagRepository, TestDispatchersProvider)

    @Test
    fun `a transaction is found by its title or its note`() = runTest {
        search("pizzeria") shouldBe listOf(pizza)
        search("anna") shouldBe listOf(pizza)
    }

    @Test
    fun `a transaction is found by its category's name`() = runTest {
        search("eating out") shouldBe listOf(pizza)
        search("grocer") shouldBe listOf(market)
    }

    @Test
    fun `a transaction is found by its account's name, an archived one's too`() = runTest {
        search("old card") shouldBe listOf(untitled)
    }

    @Test
    fun `a transfer is found by either account's name`() = runTest {
        search("main bank") shouldBe listOf(pizza, withdrawal)
        search("cash") shouldBe listOf(market, withdrawal)
    }

    @Test
    fun `a transaction is found by a tag's name, with its # or without`() = runTest {
        search("holiday") shouldBe listOf(pizza, withdrawal)
        search("#holi") shouldBe listOf(pizza, withdrawal)
        search("#with friends") shouldBe listOf(untitled)
        search("unused").shouldBeEmpty()
    }

    @Test
    fun `a # alone finds only what has one in its words`() = runTest {
        val numbered = expense("Ticket #12", 3.0)

        search("#", all + numbered) shouldBe listOf(numbered)
    }

    @Test
    fun `a transaction is found by its amount, a transfer by what arrived too`() = runTest {
        search("24.50") shouldBe listOf(pizza)
        search("45,9") shouldBe listOf(market)
        search("100") shouldBe listOf(withdrawal)
        search("108.40 USD") shouldBe listOf(withdrawal)
        search("108.40 EUR").shouldBeEmpty()
    }

    @Test
    fun `a number is found in words and in amounts`() = runTest {
        val route = expense("Bus 24", 2.0)

        search("24", all + route) shouldBe listOf(pizza, route)
    }

    @Test
    fun `what's typed is found once, whatever its case and the spaces around it`() = runTest {
        // "with" is in the pizza's note, the withdrawal's title and a tag's name.
        search("  WITH ") shouldBe listOf(pizza, untitled, withdrawal)
    }

    @Test
    fun `nothing matches a blank query, or one that's nowhere`() = runTest {
        search("").shouldBeEmpty()
        search("  ").shouldBeEmpty()
        search("dentist").shouldBeEmpty()
    }

    @Test
    fun `the tags' links are read only when a tag's name matches`() = runTest {
        search("pizzeria")
        coVerify(exactly = 0) { tagRepository.findByAllAssociatedIdForTagId(any()) }

        search("holiday")
        coVerify(exactly = 1) { tagRepository.findByAllAssociatedIdForTagId(listOf(holiday.id)) }
    }

    private suspend fun search(query: String, transactions: List<Transaction> = all) = useCase.matching(
        query = query,
        transactions = transactions,
        categories = listOf(eatingOut, groceries),
        accounts = listOf(bank, cash, oldCard),
    )

    private fun expense(
        title: String?,
        amount: Double,
        category: CategoryId? = null,
        account: AccountId = bank.id,
        note: String? = null,
    ) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = title?.let(NotBlankTrimmedString::unsafe),
        description = note?.let(NotBlankTrimmedString::unsafe),
        category = category,
        time = Time,
        settled = true,
        metadata = Metadata,
        value = value(amount, "EUR"),
        account = account,
    )

    private fun transfer(title: String, from: Pair<Double, String>, to: Pair<Double, String>) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe(title),
        description = null,
        category = null,
        time = Time,
        settled = true,
        metadata = Metadata,
        fromAccount = bank.id,
        fromValue = value(from.first, from.second),
        toAccount = cash.id,
        toValue = value(to.first, to.second),
    )

    private fun tag(name: String) = Tag(TagId(UUID.randomUUID()), NotBlankTrimmedString.unsafe(name), Time)

    private fun value(amount: Double, currency: String) =
        PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe(currency))

    private companion object {
        val Time: Instant = Instant.parse("2026-11-01T10:00:00Z")
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )
    }
}
