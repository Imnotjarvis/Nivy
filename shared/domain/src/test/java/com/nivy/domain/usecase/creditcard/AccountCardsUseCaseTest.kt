package com.nivy.domain.usecase.creditcard

import com.nivy.base.model.TransactionType
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.io.IOException
import java.time.Instant
import java.util.UUID

/** A card whose statement closes with the month, charged on the 5th, its days changed on November 15, 2026. */
class AccountCardsUseCaseTest {
    private val home = HomeNumbers()

    // How many database transactions ran; none can while the disk is full.
    private var ran = 0
    private var diskFull = false
    private val useCase = AccountCardsUseCase(
        creditCardRepository = home.creditCards,
        transactionRepository = home.transactions,
        creditCardChargeUseCase = CreditCardChargeUseCase(home.creditCards, timeConverter),
        timeProvider = Today,
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R {
                if (diskFull) throw IOException("disk full")
                ran++
                return block()
            }
        },
    )

    @Test
    fun `what a card is still to charge is dated by its new charge day, what it charged stays`() = runTest {
        // given: bought in October and charged, bought in November and not charged yet, and moved to January
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val charged = bought(card, "2026-10-10", charged = "2026-11-05")
        val uncharged = bought(card, "2026-11-10", charged = "2026-12-05")
        val moved = bought(card, "2026-11-11", charged = "2027-01-05", shift = 1)

        // when
        useCase.save(bank.id, listOf(card.copy(chargeDay = 20)))

        // then
        home.creditCards.findById(card.id)?.chargeDay shouldBe 20
        dates(charged) shouldBe (at("2026-11-05") to at("2026-10-10"))
        dates(uncharged) shouldBe (at("2026-12-20") to at("2026-11-10"))
        dates(moved) shouldBe (at("2027-01-20") to at("2026-11-11"))
        ran shouldBe 1
    }

    @Test
    fun `a transfer paid with the card still arrives on the day it was made`() = runTest {
        // given
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val transfer = bought(card, "2026-11-10", charged = "2026-12-05", to = home.account("Cash"))

        // when
        useCase.save(bank.id, listOf(card.copy(chargeDay = 20)))

        // then
        dates(transfer) shouldBe (at("2026-12-20") to at("2026-11-10"))
    }

    @Test
    fun `a new closing day moves a purchase to the statement it falls in`() = runTest {
        // given
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val purchase = bought(card, "2026-11-10", charged = "2026-12-05")

        // when: the statement closes on the 8th
        useCase.save(bank.id, listOf(card.copy(statementClosingDay = 8)))

        // then
        dates(purchase) shouldBe (at("2027-01-05") to at("2026-11-10"))
    }

    @Test
    fun `a purchase the new days charged on a day gone by is charged from then on`() = runTest {
        // given
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val purchase = bought(card, "2026-11-03", charged = "2026-12-05")

        // when: the statement closed on the 5th, charged on the 12th; then it's charged on the 20th
        useCase.save(bank.id, listOf(card.copy(chargeDay = 12, statementClosingDay = 5)))
        val redated = dates(purchase)
        useCase.save(bank.id, listOf(card.copy(chargeDay = 20, statementClosingDay = 5)))

        // then
        listOf(redated, dates(purchase)) shouldBe List(2) { at("2026-11-12") to at("2026-11-03") }
    }

    @Test
    fun `purchases stay as they are when the card's days do, and so do another card's`() = runTest {
        // given: one a file dated on another day than the card's, and one on another card
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val other = card.copy(id = CreditCardId(UUID.randomUUID()))
        useCase.save(bank.id, listOf(card, other))
        val imported = bought(card, "2026-11-10", charged = "2026-12-09")
        val onOther = bought(other, "2026-11-10", charged = "2026-12-05")

        // when: one has another name, and the other another charge day
        val renamed = card.copy(name = NotBlankTrimmedString.unsafe("Mastercard"))
        useCase.save(bank.id, listOf(renamed, other))
        useCase.save(bank.id, listOf(renamed, other.copy(chargeDay = 20)))

        // then
        dates(imported) shouldBe (at("2026-12-09") to at("2026-11-10"))
        dates(onOther) shouldBe (at("2026-12-20") to at("2026-11-10"))
    }

    @Test
    fun `the card and its purchases are saved together, or neither is`() = runTest {
        // given
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val purchase = bought(card, "2026-11-10", charged = "2026-12-05")
        diskFull = true

        // when
        shouldThrow<IOException> { useCase.save(bank.id, listOf(card.copy(chargeDay = 20))) }

        // then
        home.creditCards.findById(card.id) shouldBe card
        dates(purchase) shouldBe (at("2026-12-05") to at("2026-11-10"))
    }

    // An expense paid with the [card] on the day [made], or a transfer with it to an account, dated on the
    // day it's [charged].
    private suspend fun bought(
        card: CreditCard,
        made: String,
        charged: String,
        shift: Int = 0,
        to: Account? = null,
    ): UUID {
        val entity = TransactionEntity(
            accountId = card.account.value,
            type = if (to == null) TransactionType.EXPENSE else TransactionType.TRANSFER,
            amount = 40.0,
            toAccountId = to?.id?.value,
            toAmount = if (to == null) null else 40.0,
            dateTime = at(charged),
            purchaseDateTime = at(made),
            chargeShift = shift,
            creditCardId = card.id.value,
        )
        home.transactionDao.save(entity)
        return entity.id
    }

    // When the transaction counts, and when it was made.
    private suspend fun dates(id: UUID): Pair<Instant?, Instant?>? =
        home.transactionDao.findById(id)?.let { it.dateTime to it.purchaseDateTime }

    private fun at(day: String): Instant = Instant.parse("${day}T09:00:00Z")
}
