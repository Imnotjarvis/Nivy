package com.nivy.balance.usecase

import com.nivy.balance.detail.MonthDetail
import com.nivy.base.model.AccountType
import com.nivy.base.model.IntervalType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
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
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.CreditCardRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.ui.testing.SplitNumbers
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.LastNTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.UUID

/**
 * What Balance says is planned by the period's end, on November 15, 2026, with 1,000 in the bank: with the
 * active balance, it makes the balance after planned payments. A card charges what it pays on the 5th of the
 * next month.
 */
class MonthDetailPlannedTest {
    private val transactions = mutableListOf<Transaction>()
    private val numbers = SplitNumbers(accounts = { listOf(Bank, Cash, Savings) }, cards = { listOf(Visa) }) {
        transactions
    }
    private val charges = CreditCardChargeUseCase(
        creditCardRepository = mockk<CreditCardRepository> { coEvery { findById(Visa.id) } returns Visa },
        timeConverter = TestTimeConverter(),
    )
    private val useCase = monthDetailOver(numbers, Today, held = { 1_000.0 }, wallet = walletOf(::heldAt))

    @Test
    fun `the card purchases charged by the month's end count with what's due by then`() = runTest {
        // given: 300 charged on the 20th, and 100 due
        transactions += expense(300.0, on = "2026-11-20T09:00:00Z", paid = true)
        transactions += expense(100.0, on = "2026-11-25T09:00:00Z")

        // when
        val november = detail(November)

        // then: 600 after planned payments
        november.plannedAmount shouldBe -400.0
        november.afterPlanned() shouldBe 600.0

        // and by the end of a month that's over, neither
        detail(October).plannedAmount shouldBe 0.0
    }

    @Test
    fun `what's due counts from this month's start to the period's own last day, which the page names`() = runTest {
        // given: what's due twice as much each time, and nothing paid before today
        listOf(
            "2026-10-31T23:00:00Z",
            "2026-11-01T00:00:00Z",
            "2026-11-15T23:00:00Z",
            "2026-11-16T09:00:00Z",
            "2026-11-30T23:00:00Z",
            "2026-12-10T23:00:00Z",
            "2026-12-11T00:00:00Z",
        ).forEachIndexed { index, due -> transactions += expense(1.0 * (1 shl index), on = due) }
        transactions += expense(5.0, on = "2026-11-15T09:00:00Z", paid = true)

        mapOf(
            November to (-30.0 to LocalDate.of(2026, 11, 30)),
            // Over.
            October to (0.0 to LocalDate.of(2026, 10, 31)),
            range(from = null, to = "2026-11-10T23:59:59.999999999Z") to (0.0 to LocalDate.of(2026, 11, 10)),
            // With only a first day, to today, or to that day when it's still to come.
            range(from = "2026-10-05T00:00:00Z", to = null) to (-6.0 to LocalDate.of(2026, 11, 15)),
            range(from = "2026-12-10T00:00:00Z", to = null) to (-62.0 to LocalDate.of(2026, 12, 10)),
            range(from = null, to = "2026-11-30T23:59:59.999999999Z") to (-30.0 to LocalDate.of(2026, 11, 30)),
            // All time is up to this time tomorrow, and the last N up to now.
            TimePeriod.allTime(Today) to (-14.0 to LocalDate.of(2026, 11, 16)),
            TimePeriod(lastNRange = LastNTimeRange(periodN = 2, periodType = IntervalType.MONTH)) to
                (-2.0 to LocalDate.of(2026, 11, 15)),
        ).forEach { (period, planned) ->
            withClue(period) {
                // when
                val detail = detail(period)

                // then
                (detail.plannedAmount to detail.plannedBy) shouldBe planned
            }
        }
    }

    @Test
    fun `what's planned is what it moves the accounts in the balance by`() = runTest {
        // given
        transactions += expense(50.0, on = "2026-11-20T09:00:00Z")
        transactions += income(8.0, on = "2026-11-21T09:00:00Z")
        transactions += expense(200.0, on = "2026-11-22T09:00:00Z", account = Savings)

        // then
        detail(November).plannedAmount shouldBe -42.0
    }

    @Test
    fun `the balance after planned payments stays the same once a card's bill is paid`() = runTest {
        // given: October's, charged on November 5th, and November's, on December 5th
        transactions += expense(50.0, on = October15, card = Visa)
        transactions += expense(50.0, on = November15, card = Visa)

        // then
        afterPlannedAsEachIsPaid() shouldBe List(3) { 950.0 }
    }

    @Test
    fun `the balance after planned payments stays the same once a transfer out of it is paid`() = runTest {
        // given: 300 to put aside on the 15th and, by card, 40 last month and 70 this one
        transactions += transfer(40.0, on = October15, to = Savings, card = Visa)
        transactions += transfer(300.0, on = November15, to = Savings)
        transactions += transfer(70.0, on = November15, to = Savings, card = Visa)
        // and what's planned on the savings themselves, which the balance never has
        transactions += expense(200.0, on = November15, account = Savings)

        // then
        afterPlannedAsEachIsPaid() shouldBe List(5) { 660.0 }
    }

    @Test
    fun `a transfer within the balance, overdue since last month on a card, leaves it the same, paid or not`() =
        runTest {
            // given: 40 to cash due in October, charged on November 5th
            transactions += transfer(40.0, on = October15, to = Cash, card = Visa)

            // then nothing is planned by October's end either, though its card charges it since
            detail(October).plannedAmount shouldBe 0.0
            afterPlannedAsEachIsPaid() shouldBe List(2) { 1_000.0 }
        }

    private suspend fun detail(period: TimePeriod): MonthDetail = useCase.detail(period, startDayOfMonth = 1, "EUR")

    // As the page adds them up.
    private fun MonthDetail.afterPlanned(): Double = heldAt(Today.utcNow()) + plannedAmount

    // November's, with nothing paid, then with each of what's due paid, one after the other.
    private suspend fun afterPlannedAsEachIsPaid(): List<Double> =
        listOf(detail(November).afterPlanned()) + transactions.indices.map { index ->
            transactions[index] = charges.dated(transactions[index].copy(settled = true))
            detail(November).afterPlanned()
        }

    // 1,000, and what was paid by [time] in the bank and the cash.
    private fun heldAt(time: Instant): Double = 1_000.0 + transactions.filter { it.settled && it.time <= time }.sumOf {
        when (it) {
            is Income -> it.value.amount.value
            is Expense -> if (it.account == Savings.id) 0.0 else -it.value.amount.value
            is Transfer -> if (it.toAccount == Savings.id) -it.fromValue.amount.value else 0.0
        }
    }

    private companion object {
        const val October15 = "2026-10-15T09:00:00Z"
        const val November15 = "2026-11-15T09:00:00Z"
        val Today = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
        val November = TimePeriod(month = Month.fromMonthValue(11), year = 2026)
        val October = TimePeriod(month = Month.fromMonthValue(10), year = 2026)
        val Bank = account("Bank", n = 1)
        val Cash = account("Cash", n = 2)
        val Savings = account("Savings", n = 3, inBalance = false)
        val Visa = CreditCard(
            id = CreditCardId(UUID(4L, 1L)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 5,
            statementClosingDay = null,
            creditLimit = null,
        )

        fun range(from: String?, to: String?) =
            TimePeriod(fromToRange = FromToTimeRange(from?.let(Instant::parse), to?.let(Instant::parse)))

        fun account(name: String, n: Long, inBalance: Boolean = true) = Account(
            id = AccountId(UUID(1L, n)),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = inBalance,
            type = AccountType.BANK,
            archived = false,
            orderNum = n.toDouble(),
        )

        fun expense(
            amount: Double,
            on: String,
            account: Account = Bank,
            card: CreditCard? = null,
            paid: Boolean = false,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse(on),
            settled = paid,
            metadata = metadata(card),
            value = euros(amount),
            account = account.id,
        )

        fun income(amount: Double, on: String) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse(on),
            settled = false,
            metadata = metadata(card = null),
            value = euros(amount),
            account = Bank.id,
        )

        fun transfer(amount: Double, on: String, to: Account, card: CreditCard? = null) = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = Instant.parse(on),
            settled = false,
            metadata = metadata(card),
            fromAccount = Bank.id,
            fromValue = euros(amount),
            toAccount = to.id,
            toValue = euros(amount),
        )

        fun metadata(card: CreditCard?) = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
            creditCard = card?.id,
        )

        fun euros(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR)
    }
}
