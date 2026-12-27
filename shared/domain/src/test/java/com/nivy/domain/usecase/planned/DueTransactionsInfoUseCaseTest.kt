package com.nivy.domain.usecase.planned

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.getFromValue
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Euros
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** What's due in a range, as Home's upcoming and overdue cards add it up. */
class DueTransactionsInfoUseCaseTest {
    private val home = HomeNumbers()
    private val useCase = dueInfo(Today)
    private val november = ClosedTimeRange(from = Nov1, to = Nov30)

    @Test
    fun `the payments due in the range from today on, in the base currency`() = runTest {
        val bank = home.account("Bank")
        val dollars = home.account("Dollars", currency = "USD")
        home.rate("USD", perEuro = 1.1)
        home.planned(bank, TransactionType.EXPENSE, 50.0, due = Nov20)
        home.planned(dollars, TransactionType.EXPENSE, 11.0, due = Nov25)
        home.planned(bank, TransactionType.INCOME, 1_500.0, due = Nov28)
        // Overdue, so not upcoming; and paid, so not due at all.
        home.planned(bank, TransactionType.EXPENSE, 30.0, due = Nov5)
        home.expense(bank, 99.0)

        val upcoming = useCase.upcoming(november, Euros)

        upcoming.dueTrns.size shouldBe 3
        upcoming.dueIncomeExpense.expense.toDouble() shouldBe (60.0 plusOrMinus Cent)
        upcoming.dueIncomeExpense.income.toDouble() shouldBe (1_500.0 plusOrMinus Cent)
    }

    @Test
    fun `a payment due in a currency without a rate is listed, and counts as nothing`() = runTest {
        val bank = home.account("Bank")
        val pounds = home.account("Pounds", currency = "GBP")
        home.planned(bank, TransactionType.EXPENSE, 50.0, due = Nov20)
        home.planned(pounds, TransactionType.EXPENSE, 80.0, due = Nov25)

        val upcoming = useCase.upcoming(november, Euros)

        upcoming.dueTrns.size shouldBe 2
        upcoming.dueIncomeExpense.expense.toDouble() shouldBe (50.0 plusOrMinus Cent)
    }

    @Test
    fun `due as today starts, a payment is upcoming, and a moment before it's overdue`() = runTest {
        // given
        val bank = home.account("Bank")
        home.planned(bank, TransactionType.EXPENSE, 50.0, due = Midnight)
        home.planned(bank, TransactionType.EXPENSE, 30.0, due = Midnight.minusMillis(1))

        // then
        useCase.upcoming(november, Euros).amounts() shouldBe listOf(50.0)
        useCase.overdue(Nov30, Euros).amounts() shouldBe listOf(30.0)
    }

    @Test
    fun `today starts at midnight where the phone is`() = runTest {
        // given: due as November 15 starts in Rome, an hour before it does in UTC, and as it starts
        // in New York
        val inRome = Instant.parse("2026-11-14T23:00:00Z")
        val inNewYork = Instant.parse("2026-11-15T05:00:00Z")
        val bank = home.account("Bank")
        home.planned(bank, TransactionType.EXPENSE, 50.0, due = inRome)
        home.planned(bank, TransactionType.EXPENSE, 30.0, due = inNewYork)

        // when
        val rome = dueInfo(noonOnNov15("Europe/Rome"))
        val newYork = dueInfo(noonOnNov15("America/New_York"))

        // then
        rome.upcoming(november, Euros).amounts() shouldBe listOf(50.0, 30.0)
        rome.overdue(Nov30, Euros).amounts() shouldBe emptyList()
        newYork.upcoming(november, Euros).amounts() shouldBe listOf(30.0)
        newYork.overdue(Nov30, Euros).amounts() shouldBe listOf(50.0)
    }

    @Test
    fun `a payment stored as paid with a due date is listed by the day it was paid`() = runTest {
        // given: both due on November 20, one paid today and one days before
        val bank = home.account("Bank")
        listOf(50.0 to Today.utcNow(), 30.0 to Nov5).forEach { (amount, paidAt) ->
            home.transactionDao.save(
                TransactionEntity(
                    accountId = bank.id.value,
                    type = TransactionType.EXPENSE,
                    amount = amount,
                    dateTime = paidAt,
                    dueDate = Nov20,
                )
            )
        }

        // then
        useCase.upcoming(november, Euros).amounts() shouldBe listOf(50.0)
        useCase.overdue(Nov30, Euros).amounts() shouldBe listOf(30.0)
    }

    private fun dueInfo(clock: TimeProvider) = DueTransactionsInfoUseCase(
        transactionRepository = home.transactions,
        exchangeUseCase = home.exchange,
        timeProvider = clock,
        dispatchers = TestDispatchersProvider,
    )

    private fun DueTransactionsInfo.amounts() = dueTrns.map { it.getFromValue().amount.value }

    private fun noonOnNov15(zone: String) =
        FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0), ZoneId.of(zone))

    private companion object {
        const val Cent = 0.005

        /** As November 15, today, starts in UTC. */
        val Midnight: Instant = Instant.parse("2026-11-15T00:00:00Z")
        val Nov5: Instant = Instant.parse("2026-11-05T09:00:00Z")
        val Nov20: Instant = Instant.parse("2026-11-20T09:00:00Z")
        val Nov25: Instant = Instant.parse("2026-11-25T09:00:00Z")
        val Nov28: Instant = Instant.parse("2026-11-28T09:00:00Z")
    }
}
