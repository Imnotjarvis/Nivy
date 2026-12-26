package com.nivy.domain.usecase.planned

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType.EXPENSE
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.model.Account
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.mapper.PlannedPaymentRuleMapper
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Euros
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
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
 * month's bills and the balance after planned payments count it the same before and after it's paid.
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
            writePlannedPaymentRuleDao = rulesDao,
            mapper = PlannedPaymentRuleMapper(),
            dispatchersProvider = TestDispatchersProvider,
        ),
        tagRepository = home.tags,
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        accountRepository = home.accounts,
        plannedPaymentsGenerator = mockk(),
        creditCardChargeUseCase = CreditCardChargeUseCase(home.creditCards, timeConverter),
        countedDueUseCase = home.countedDue,
        exchangeUseCase = home.exchange,
        appPreferences = mockk(),
        timeProvider = Today,
        timeConverter = timeConverter,
        databaseTransaction = databaseTransaction,
        undoOffers = UndoOffers(mockk(relaxed = true)),
    )
    private val monthSplit = MonthSplitUseCase(
        transactionRepository = home.transactions,
        countedDueUseCase = home.countedDue,
        exchangeUseCase = home.exchange,
        appPreferences = mockk<AppPreferences> {
            coEvery { salary() } returns 1_000.0
            coEvery { salaryFromIncome() } returns false
            coEvery { setAsideShare() } returns null
            coEvery { settings() } returns null
        },
        timeProvider = Today,
        timeConverter = timeConverter,
        dispatchers = TestDispatchersProvider,
    )
    private val wallet = WalletBalanceUseCase(
        accountRepository = home.accounts,
        accountBalanceUseCase = home.accountBalance,
        exchangeUseCase = home.exchange,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a month has one bill, the one the card charges in it, whichever are paid`() = runTest {
        // given: October's, charged on November 5th, and November's, on December 5th
        val bank = bankWithBills()
        bills(November, bank).total shouldBe 50.0
        // and it's among those still due on the day it's charged
        bills(November, bank).due.map { it.day } shouldBe listOf(LocalDate.of(2026, 11, 5))

        // when: October's is paid, then November's
        pay(October15)
        val octoberPaid = bills(November, bank)
        pay(November15)
        val bothPaid = bills(November, bank)

        // then
        listOf(octoberPaid.total, bothPaid.total) shouldBe listOf(50.0, 50.0)
        bills(December, bank).total shouldBe 50.0
    }

    @Test
    fun `the balance after planned payments stays the same once a bill is paid`() = runTest {
        // given: 1,000 in the bank
        home.income(bankWithBills(), 1_000.0)
        afterPlannedPayments() shouldBe 950.0

        // when
        pay(October15)
        val octoberPaid = afterPlannedPayments()
        pay(November15)
        val bothPaid = afterPlannedPayments()

        // then
        listOf(octoberPaid, bothPaid) shouldBe listOf(950.0, 950.0)
    }

    @Test
    fun `the balance after planned payments stays the same once a transfer out of it is paid`() = runTest {
        // given: 1,000 in the bank, 300 to put aside on the 15th and, with a card that charges it on the 5th of
        // the month after, 40 last month and 70 this one
        val bank = home.account("Bank")
        val savings = home.account("Savings", included = false)
        val card = home.card(bank, chargeDay = 5)
        home.income(bank, 1_000.0)
        home.plannedTransfer(bank, savings, 40.0, due = October15, card = card)
        home.plannedTransfer(bank, savings, 300.0, due = November15)
        home.plannedTransfer(bank, savings, 70.0, due = November15.plusSeconds(1), card = card)
        // and what's planned on the savings themselves, which the balance never has
        home.planned(savings, EXPENSE, 200.0, due = November15.plusSeconds(2))
        val before = afterPlannedPayments()

        // when they're paid, one by one
        val paid = listOf(October15, November15, November15.plusSeconds(1), November15.plusSeconds(2)).map {
            pay(it)
            afterPlannedPayments()
        }

        // then
        before shouldBe 660.0
        paid shouldBe List(4) { 660.0 }
    }

    @Test
    fun `a transfer within the balance, overdue since last month on a card, leaves it the same, paid or not`() =
        runTest {
            // given: 1,000 in the bank, and 40 to cash due in October, charged on November 5th
            val bank = home.account("Bank")
            home.income(bank, 1_000.0)
            val card = home.card(bank, chargeDay = 5)
            home.plannedTransfer(bank, home.account("Cash"), 40.0, due = October15, card = card)
            val before = afterPlannedPayments()

            // when
            pay(October15)

            // then
            before shouldBe 1_000.0
            afterPlannedPayments() shouldBe 1_000.0
        }

    @Test
    fun `nothing is planned by the end of a month that's over, though its card charges it since`() = runTest {
        // given: 40 to cash due in October, charged on November 5th
        val bank = home.account("Bank")
        home.plannedTransfer(bank, home.account("Cash"), 40.0, due = October15, card = home.card(bank, chargeDay = 5))

        // when
        val planned = due.dueBalance(Nov1, to = October31)

        // then
        planned shouldBe 0.0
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

    private suspend fun bills(month: ClosedTimeRange, bank: Account): Bills = monthSplit.split(
        range = month,
        paid = home.transactions.findAllBetween(month.from, month.to),
        accounts = listOf(bank),
        categories = emptyList(),
        baseCurrency = Euros,
    ).bills

    // November's end, as the Balance page counts it.
    private suspend fun afterPlannedPayments(): Double =
        wallet.balance(Euros, ClosedTimeRange.to(Nov30)).toDouble() + due.dueBalance(Nov1, Nov30)

    private companion object {
        val October15: Instant = Instant.parse("2026-10-15T09:00:00Z")
        val October31: Instant = Instant.parse("2026-10-31T23:59:59Z")
        val November15: Instant = Instant.parse("2026-11-15T09:00:00Z")
        val November = ClosedTimeRange(Nov1, Nov30)
        val December = ClosedTimeRange(
            from = Instant.parse("2026-12-01T00:00:00Z"),
            to = Instant.parse("2026-12-31T23:59:59Z"),
        )
    }
}
