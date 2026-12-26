package com.nivy.domain.usecase.creditcard

import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.CreditCardRepository
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

class CreditCardChargeUseCaseTest {
    private val creditCardRepository = mockk<CreditCardRepository>()

    private val useCase = CreditCardChargeUseCase(
        creditCardRepository = creditCardRepository,
        timeConverter = TestTimeConverter(),
    )

    @Test
    fun `a purchase is charged on the charge day of the next month`() {
        card(chargeDay = 15).chargeDateTime(LocalDateTime.of(2026, 10, 3, 18, 30)) shouldBe
            LocalDateTime.of(2026, 11, 15, 18, 30)
    }

    @Test
    fun `a purchase at the end of the year is charged in January`() {
        card(chargeDay = 10).chargeDateTime(LocalDateTime.of(2026, 12, 31, 9, 0)) shouldBe
            LocalDateTime.of(2027, 1, 10, 9, 0)
    }

    @Test
    fun `a charge day past the month's end falls on its last day`() {
        card(chargeDay = 31).chargeDateTime(LocalDateTime.of(2026, 1, 20, 12, 0)) shouldBe
            LocalDateTime.of(2026, 2, 28, 12, 0)
    }

    @Test
    fun `a purchase before the statement closes is charged on the next charge day`() {
        card(chargeDay = 5, statementClosingDay = 25).chargeDateTime(LocalDateTime.of(2026, 10, 20, 9, 0)) shouldBe
            LocalDateTime.of(2026, 11, 5, 9, 0)
    }

    @Test
    fun `a purchase on the closing day is in that statement`() {
        card(chargeDay = 5, statementClosingDay = 25).chargeDateTime(LocalDateTime.of(2026, 10, 25, 9, 0)) shouldBe
            LocalDateTime.of(2026, 11, 5, 9, 0)
    }

    @Test
    fun `a purchase after the statement closed is charged a month later`() {
        card(chargeDay = 5, statementClosingDay = 25).chargeDateTime(LocalDateTime.of(2026, 10, 27, 9, 0)) shouldBe
            LocalDateTime.of(2026, 12, 5, 9, 0)
    }

    @Test
    fun `a card can charge in the month its statement closes`() {
        card(chargeDay = 25, statementClosingDay = 5).chargeDateTime(LocalDateTime.of(2026, 11, 3, 9, 0)) shouldBe
            LocalDateTime.of(2026, 11, 25, 9, 0)
    }

    @Test
    fun `a moved charge is that many months away`() {
        val card = card(chargeDay = 5, statementClosingDay = 25)
        val purchase = LocalDateTime.of(2026, 10, 27, 9, 0)

        card.chargeDateTime(purchase, shift = 1) shouldBe LocalDateTime.of(2027, 1, 5, 9, 0)
        card.chargeDateTime(purchase, shift = -1) shouldBe LocalDateTime.of(2026, 11, 5, 9, 0)
    }

    @Test
    fun `a charge can't move to the purchase's day or before it`() {
        val card = card(chargeDay = 5, statementClosingDay = 25)
        val purchase = LocalDateTime.of(2026, 10, 27, 9, 0)

        card.minChargeShift(purchase) shouldBe -1
        card.chargeDateTime(purchase, shift = -3) shouldBe LocalDateTime.of(2026, 11, 5, 9, 0)
        card.minChargeShift(LocalDateTime.of(2026, 11, 5, 9, 0)) shouldBe 0
    }

    @Test
    fun `an expense on a credit card moves to its charge date and keeps its purchase date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val purchase = Instant.parse("2026-10-03T18:30:00Z")

        val dated = useCase.dated(expense(card.id, time = purchase))

        dated.time shouldBe Instant.parse("2026-11-15T18:30:00Z")
        dated.metadata.purchaseDateTime shouldBe purchase
    }

    @Test
    fun `a transfer paid with a card moves to its charge date and keeps its purchase date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val purchase = Instant.parse("2026-10-03T18:30:00Z")
        val value = PositiveValue(PositiveDouble.unsafe(200.0), Eur)
        val transfer = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = purchase,
            settled = true,
            metadata = metadata(card.id),
            fromAccount = Bank,
            fromValue = value,
            toAccount = AccountId(UUID.randomUUID()),
            toValue = value,
        )

        val dated = useCase.dated(transfer)

        dated.time shouldBe Instant.parse("2026-11-15T18:30:00Z")
        dated.metadata.purchaseDateTime shouldBe purchase
    }

    @Test
    fun `dating an expense again counts from its purchase date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val purchase = Instant.parse("2026-10-03T18:30:00Z")

        val datedTwice = useCase.dated(useCase.dated(expense(card.id, time = purchase)))

        datedTwice.time shouldBe Instant.parse("2026-11-15T18:30:00Z")
        datedTwice.metadata.purchaseDateTime shouldBe purchase
    }

    @Test
    fun `an expense whose charge was moved is dated on the moved charge date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val expense = expense(card.id, time = Instant.parse("2026-10-03T18:30:00Z"))

        val dated = useCase.dated(expense.copy(metadata = expense.metadata.copy(chargeShift = 1)))

        dated.time shouldBe Instant.parse("2026-12-15T18:30:00Z")
    }

    @Test
    fun `a planned expense on a credit card stays on its due date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val planned = expense(card.id, time = Instant.parse("2026-10-03T18:30:00Z"), settled = false)

        useCase.dated(planned) shouldBe planned
    }

    @Test
    fun `income stays on its date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val refund: Transaction = Income(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse("2026-10-03T18:30:00Z"),
            settled = true,
            metadata = metadata(card.id),
            value = PositiveValue(PositiveDouble.unsafe(10.0), Eur),
            account = Bank,
        )

        useCase.dated(refund) shouldBe refund
    }

    @Test
    fun `an expense paid from the account stays on its date`() = runTest {
        val expense = expense(card = null, time = Instant.parse("2026-10-03T18:30:00Z"))

        useCase.dated(expense) shouldBe expense
    }

    @Test
    fun `an expense whose card is gone stays on its date`() = runTest {
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findById(card.id) } returns null
        val expense = expense(card.id, time = Instant.parse("2026-10-03T18:30:00Z"))

        useCase.dated(expense) shouldBe expense
    }

    @Test
    fun `planned payments not paid yet are dated as they will be once paid on their due day`() = runTest {
        // given: one charged as usual, one with its charge moved, and one on no card
        val card = card(chargeDay = 15)
        coEvery { creditCardRepository.findAll() } returns listOf(card)
        coEvery { creditCardRepository.findById(card.id) } returns card
        val due = Instant.parse("2026-10-03T18:30:00Z")
        val onCard = expense(card.id, time = due, settled = false)
        val moved = expense(card.id, time = due, settled = false).let {
            it.copy(metadata = it.metadata.copy(chargeShift = 1))
        }
        val onNone = expense(card = null, time = due, settled = false)

        // when
        val dated = useCase.oncePaid(listOf(onCard, moved, onNone))

        // then
        dated.map { it.time } shouldBe listOf("2026-11-15", "2026-12-15", "2026-10-03").map(::at)
        dated shouldBe listOf(onCard, moved, onNone).map { useCase.dated(it.copy(settled = true)).unpaid() }
    }

    @Test
    fun `purchases are charged at their charge times, and at once without a card or once it's gone`() = runTest {
        val card = card(chargeDay = 15)
        val gone = CreditCardId(UUID.randomUUID())
        coEvery { creditCardRepository.findById(card.id) } returns card
        coEvery { creditCardRepository.findById(gone) } returns null
        val purchases = listOf("2026-10-03", "2026-11-20").map(::at)

        useCase.chargeTimes(purchases, card.id) shouldBe listOf("2026-11-15", "2026-12-15").map(::at)
        useCase.chargeTimes(purchases, card = null) shouldBe purchases
        useCase.chargeTimes(purchases, gone) shouldBe purchases
    }

    private fun Transaction.unpaid(): Transaction = copy(settled = false)

    private fun at(day: String): Instant = Instant.parse("${day}T18:30:00Z")

    private fun card(chargeDay: Int, statementClosingDay: Int? = null) = CreditCard(
        id = CreditCardId(UUID.randomUUID()),
        account = Bank,
        name = NotBlankTrimmedString.unsafe("Visa"),
        chargeDay = chargeDay,
        statementClosingDay = statementClosingDay,
        creditLimit = PositiveDouble.unsafe(1500.0),
    )

    private fun expense(card: CreditCardId?, time: Instant, settled: Boolean = true) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = time,
        settled = settled,
        metadata = metadata(card),
        value = PositiveValue(PositiveDouble.unsafe(42.0), Eur),
        account = Bank,
    )

    private fun metadata(card: CreditCardId?) = TransactionMetadata(
        recurringRuleId = null,
        paidForDateTime = null,
        loanId = null,
        loanRecordId = null,
        purchaseDateTime = null,
        creditCard = card,
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Bank = AccountId(UUID.randomUUID())
    }
}
