package com.nivy.transaction

import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.mapper.TransactionMapper
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class TransactionDraftTest {

    private val bank = account("Bank", Eur)
    private val dollars = account("Dollars", Usd)

    private val mapper = TransactionMapper(
        mockk<AccountRepository> {
            listOf(bank, dollars).forEach { coEvery { findById(it.id) } returns it }
        }
    )

    @Test
    fun `a credit card expense opens on the day it was bought, with its card and charge move`() {
        val bought = Instant.parse("2026-11-15T12:00:00Z")
        val card = CreditCardId(UUID.randomUUID())
        val expense = expense(bank, 30.0, time = Instant.parse("2026-12-05T12:00:00Z")).copy(
            metadata = Metadata.copy(purchaseDateTime = bought, chargeShift = 1, creditCard = card),
        )

        val draft = expense.toDraft()

        draft.dateTime shouldBe bought
        draft.dueDate shouldBe null
        draft.chargeShift shouldBe 1
        draft.creditCardId shouldBe card.value
    }

    @Test
    fun `a planned payment opens with its due date and no date paid`() {
        val due = Instant.parse("2026-12-01T09:00:00Z")

        val draft = expense(bank, 30.0, time = due).copy(settled = false).toDraft()

        draft.dateTime shouldBe null
        draft.dueDate shouldBe due
    }

    @Test
    fun `a transfer opens with what each side moved`() {
        val transfer = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse("2026-11-15T12:00:00Z"),
            settled = true,
            metadata = Metadata,
            fromAccount = bank.id,
            fromValue = PositiveValue(PositiveDouble.unsafe(100.0), Eur),
            toAccount = dollars.id,
            toValue = PositiveValue(PositiveDouble.unsafe(110.0), Usd),
        )

        val draft = transfer.toDraft()

        draft.type shouldBe TransactionType.TRANSFER
        draft.accountId shouldBe bank.id.value
        draft.amount shouldBe 100.0
        draft.toAccountId shouldBe dollars.id.value
        draft.toAmount shouldBe 110.0
    }

    @Test
    fun `an unchanged draft saves as the transaction it was opened from`() = runTest {
        val transfer = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Savings"),
            description = NotBlankTrimmedString.unsafe("Monthly"),
            category = CategoryId(UUID.randomUUID()),
            time = Instant.parse("2026-11-15T12:00:00Z"),
            settled = true,
            metadata = Metadata,
            fromAccount = bank.id,
            fromValue = PositiveValue(PositiveDouble.unsafe(100.0), Eur),
            toAccount = dollars.id,
            toValue = PositiveValue(PositiveDouble.unsafe(110.0), Usd),
        )
        val expense = expense(bank, 30.0, time = Instant.parse("2026-11-15T12:00:00Z"))
        val cardExpense = expense.copy(
            time = Instant.parse("2026-12-05T12:00:00Z"),
            metadata = Metadata.copy(purchaseDateTime = expense.time, creditCard = CreditCardId(UUID.randomUUID())),
        )
        // Its card was removed: it still arrives when it was made, and leaves on the day it's charged.
        val onRemovedCard = transfer.copy(
            time = Instant.parse("2026-12-05T12:00:00Z"),
            metadata = Metadata.copy(purchaseDateTime = transfer.time),
        )

        transfer.toDraft().toDomain(mapper) shouldBe transfer
        onRemovedCard.toDraft().dateTime shouldBe transfer.time
        onRemovedCard.toDraft().toDomain(mapper) shouldBe onRemovedCard
        expense.toDraft().toDomain(mapper) shouldBe expense
        cardExpense.toDraft().toDomain(mapper) shouldBe cardExpense
    }

    @Test
    fun `a transaction left out of the statistics stays left out, saved again or copied`() = runTest {
        val leftOut = expense(bank, 10_000.0, time = Instant.parse("2026-11-15T12:00:00Z"))
            .copy(metadata = Metadata.copy(leftOut = true))

        val draft = leftOut.toDraft()

        draft.leftOut shouldBe true
        draft.toDomain(mapper) shouldBe leftOut
        draft.copy(id = UUID.randomUUID()).toDomain(mapper)?.metadata?.leftOut shouldBe true
    }

    @Test
    fun `a draft that isn't a valid transaction yet isn't saved`() = runTest {
        val now = Instant.parse("2026-11-15T12:00:00Z")
        val noAmount = TransactionDraft(bank.id.value, TransactionType.EXPENSE, amount = 0.0, dateTime = now)
        val noDestination = TransactionDraft(bank.id.value, TransactionType.TRANSFER, amount = 10.0, dateTime = now)
        val toItself = noDestination.copy(toAccountId = bank.id.value)

        noAmount.toDomain(mapper) shouldBe null
        noDestination.toDomain(mapper) shouldBe null
        toItself.toDomain(mapper) shouldBe null
    }

    private fun expense(account: Account, amount: Double, time: Instant) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe("Lunch"),
        description = null,
        category = CategoryId(UUID.randomUUID()),
        time = time,
        settled = true,
        metadata = Metadata,
        value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
        account = account.id,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )
    }
}
