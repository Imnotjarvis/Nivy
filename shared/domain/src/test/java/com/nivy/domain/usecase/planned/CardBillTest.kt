package com.nivy.domain.usecase.planned

import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.model.Account
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.mapper.PlannedPaymentRuleMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.split.Bills
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * A monthly bill of 50 on a card that charges it on the 5th of the next month, on November 15, 2026: a
 * month's bills count it the same before and after it's paid.
 */
class CardBillTest {
    private val home = HomeNumbers()
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R = block()
    }
    private val rulesDao = FakePlannedPaymentDao()
    private val due = DueTransactionsUseCase(
        transactionRepository = home.transactions,
        plannedPaymentRuleRepository = PlannedPaymentRuleRepository(
            plannedPaymentRuleDao = rulesDao,
            mapper = PlannedPaymentRuleMapper(),
        ),
        tagRepository = home.tags,
        plannedPaymentsGenerator = mockk(),
        creditCardChargeUseCase = CreditCardChargeUseCase(home.creditCards, timeConverter),
        exchangeUseCase = home.exchange,
        appPreferences = mockk(),
        timeProvider = Today,
        timeConverter = timeConverter,
        databaseTransaction = databaseTransaction,
        undoOffers = UndoOffers(mockk(relaxed = true)),
    )
    private val monthSplit = home.monthSplit(
        mockk<AppPreferences> {
            coEvery { salary() } returns 1_000.0
            coEvery { salaryFromIncome() } returns false
            coEvery { setAsideShare() } returns null
            coEvery { settings() } returns null
        }
    )

    @Test
    fun `a month has one bill, the one the card charges in it, whichever are paid`() = runTest {
        // given: October's, charged on November 5th, and November's, on December 5th
        bankWithBills()
        bills(November).total shouldBe 50.0
        // and it's among those still due on the day it's charged
        bills(November).due.map { it.day } shouldBe listOf(LocalDate.of(2026, 11, 5))

        // when: October's is paid, then November's
        pay(October15)
        val octoberPaid = bills(November)
        pay(November15)
        val bothPaid = bills(November)

        // then
        listOf(octoberPaid.total, bothPaid.total) shouldBe listOf(50.0, 50.0)
        bills(December).total shouldBe 50.0
    }

    private suspend fun bankWithBills(): Account {
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        listOf(October15, November15).forEach {
            home.planned(bank, EXPENSE, 50.0, due = it, rule = UUID(8L, 8L), card = card)
        }
        return bank
    }

    private suspend fun pay(dueDay: Instant) {
        val unpaid = home.transactions.findAllDueToBetween(dueDay, dueDay).filter { !it.settled }
        due.pay(unpaid.single())
    }

    private suspend fun bills(month: ClosedTimeRange): Bills =
        monthSplit.split(month, paid = home.transactions.findAllBetween(month.from, month.to)).bills

    private companion object {
        val October15: Instant = Instant.parse("2026-10-15T09:00:00Z")
        val November15: Instant = Instant.parse("2026-11-15T09:00:00Z")
        val November = ClosedTimeRange(Nov1, Nov30)
        val December = ClosedTimeRange(
            from = Instant.parse("2026-12-01T00:00:00Z"),
            to = Instant.parse("2026-12-31T23:59:59Z"),
        )
    }
}
