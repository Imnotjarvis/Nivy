package com.nivy.balance.usecase

import arrow.core.None
import com.nivy.balance.detail.MonthDetail
import com.nivy.balance.detail.Portion
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.copy
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceDetails
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

/**
 * November on the Balance page, on the 15th, with bills and purchases on a card that charges on the 20th of
 * the next month: they count from the day the card charges them, the bills before they're paid too.
 */
class MonthDetailCardBillTest {
    // October's is charged in November, and November's in December.
    private val phone = bill("Phone", 40.0, due = LocalDate.of(2026, 10, 25))
    private val cloud = bill("Cloud", 30.0, due = LocalDate.of(2026, 11, 18))
    private var transactions = listOf<Transaction>(phone, cloud)
    private var card = Visa

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.settled && it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { !it.settled && it.time in from..to }
        }
        coEvery { findFirstPaidTime() } answers { transactions.filter { it.settled }.minOfOrNull { it.time } }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } returns emptyList()
    }
    private val charges = CreditCardChargeUseCase(
        creditCardRepository = mockk<CreditCardRepository> {
            coEvery { findAll() } answers { listOf(card) }
            coEvery { findById(Visa.id) } answers { card }
        },
        timeConverter = TestTimeConverter(),
    )
    private val countedDueUseCase = CountedDueUseCase(transactionRepository, charges)
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private fun useCase(time: TimeProvider) = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank) },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
        // 1,000 in the bank, less what's paid by then.
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balances(any(), any()) } answers {
                secondArg<List<Instant>>().map { to ->
                    val paid = transactions.filterIsInstance<Expense>().filter { it.settled && it.time <= to }
                    1_000.0 - paid.sumOf { it.value.amount.value }
                }
            }
        },
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal.valueOf(1_000.0)) }
        },
        monthSplitUseCase = MonthSplitUseCase(
            transactionRepository = transactionRepository,
            countedDueUseCase = countedDueUseCase,
            exchangeUseCase = exchangeUseCase,
            appPreferences = mockk<AppPreferences> {
                coEvery { salary() } returns 500.0
                coEvery { setAsideShare() } returns null
                coEvery { salaryFromIncome() } returns false
                coEvery { settings() } returns null
            },
            timeProvider = time,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        carriedOverUseCase = mockk<CarriedOverUseCase> {
            coEvery { carriedInto(any(), any(), any(), any(), any()) } returns null
        },
        exchangeUseCase = exchangeUseCase,
        timeProvider = time,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `the balances ahead and what's left to spend are the same before the bills are paid and after`() = runTest {
        // given
        val unpaid = november()

        // when
        transactions = listOf(phone, cloud).map { charges.dated(it.copy(settled = true)) }
        val paid = november()

        // then: October's 40 goes on the 20th, November's 30 next month
        unpaid.balances[18] shouldBe 1_000.0
        unpaid.balances.drop(19) shouldBe List(11) { 960.0 }
        unpaid.freeToSpend.shouldNotBeNull().left shouldBe 460.0
        paid.balances shouldBe unpaid.balances
        paid.freeToSpend shouldBe unpaid.freeToSpend
    }

    @Test
    fun `coming up has a bill on its due day, and the days ahead with one planned the day it's charged`() = runTest {
        // when
        val detail = november()

        // then
        detail.comingUp.map { it.title to it.day } shouldBe listOf("Cloud" to LocalDate.of(2026, 11, 18))
        detail.plannedDays shouldBe setOf(LocalDate.of(2026, 11, 20))
    }

    @Test
    fun `fixed costs have the bills the card charges by the month's end, the same once they're paid`() = runTest {
        // given
        val unpaid = everyday() + listOf(phone, cloud)
        val paid = everyday() + listOf(phone, cloud).map { charges.dated(it.copy(settled = true)) }

        listOf(Today, FixedTimeProvider(LocalDateTime.of(2026, 11, 25, 12, 0))).forEach { time ->
            // when
            transactions = unpaid
            val before = november(time)
            transactions = paid
            val after = november(time)

            // then October's 40 counts, before the 20th and after it, and November's 30 is December's
            before.habits.shouldNotBeNull().fixed shouldBe Portion(amount = 40.0, count = 1)
            after.habits.shouldNotBeNull().fixed shouldBe before.habits.fixed
            after.habits.flexible shouldBe before.habits.flexible
            after.outlook.shouldNotBeNull().spending shouldBe before.outlook.shouldNotBeNull().spending
        }
    }

    @Test
    fun `where the spending is heading has what's paid but dated later, from its day on`() = runTest {
        // given a sofa bought by card in October, and a flight dated the 28th
        transactions = everyday()
        val without = november().outlook.shouldNotBeNull()
        transactions += purchase("Sofa", 400.0, on = LocalDate.of(2026, 10, 28), card = Visa)
        transactions += purchase("Flight", 60.0, on = LocalDate.of(2026, 11, 28))

        // when
        val outlook = november().outlook.shouldNotBeNull()

        // then, from today, the 15th
        val later = List(5) { 0.0 } + List(8) { 400.0 } + List(3) { 460.0 }
        outlook.spending.map { it.likely } shouldBe without.spending.zip(later) { band, ahead -> band.likely + ahead }
        outlook.balances.map { it.likely } shouldBe without.balances.zip(later) { band, ahead -> band.likely - ahead }
        outlook.spending.last().likely shouldBe 150.0 + 460.0 + 150.0
    }

    @Test
    fun `a usual card bill counts once where the spending is heading, before the card charges it and after`() =
        runTest {
            // given 10 a day, and 400 on a card that charges on the 2nd, bought the month before
            card = Visa.copy(chargeDay = 2)
            val bills = (7..10).map { month -> purchase("Shoes", 400.0, on = LocalDate.of(2026, month, 28), card) }

            // when seen on each of the first days of November
            val heading = (1..5).map { day ->
                val today = LocalDate.of(2026, 11, day)
                transactions = everyday(from = LocalDate.of(2026, 8, 1), to = today) + bills
                val detail = november(FixedTimeProvider(today.atTime(12, 0)))
                val outlook = detail.outlook.shouldNotBeNull()
                outlook.balances.last().likely shouldBe (detail.balances.last() - 10.0 * (30 - day) plusOrMinus Cent)
                outlook.spending.last().likely
            }

            // then
            heading shouldBe List(5) { 400.0 + 30 * 10.0 }
        }

    @Test
    fun `of what the card usually charges, only what's beyond the purchases it has already is expected`() = runTest {
        // given 10 a day, and on a card that charges on the 20th what it closed on the 10th, 400 each month
        card = Visa.copy(statementClosingDay = 10)
        val today = LocalDate.of(2026, 11, 3)
        val before = everyday(from = LocalDate.of(2026, 8, 1), to = today) +
            (7..9).map { month -> purchase("Shoes", 400.0, on = LocalDate.of(2026, month, 28), card) }

        listOf(100.0 to 400.0, 1_000.0 to 1_000.0).forEach { (bought, charged) ->
            // when
            transactions = before + purchase("Sofa", bought, on = LocalDate.of(2026, 10, 28), card)
            val outlook = november(FixedTimeProvider(today.atTime(12, 0))).outlook.shouldNotBeNull()

            // then the usual 400, or what's bought where it's more
            outlook.spending.last().likely shouldBe (charged + 30 * 10.0 plusOrMinus Cent)
        }
    }

    private suspend fun november(time: TimeProvider = Today): MonthDetail =
        useCase(time).detail(TimePeriod(month = Month.fromMonthValue(11), year = 2026), startDayOfMonth = 1, "EUR")

    private suspend fun purchase(title: String, amount: Double, on: LocalDate, card: CreditCard? = null) =
        charges.dated(expense(title, amount, on, card))

    // 10 spent every day.
    private fun everyday(
        from: LocalDate = LocalDate.of(2026, 9, 1),
        to: LocalDate = LocalDate.of(2026, 11, 15),
    ): List<Transaction> =
        generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }
            .map { expense("Bakery", 10.0, it, card = null) }.toList()

    private companion object {
        const val Cent = 0.01
        val Today = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
        val Bank = Account(
            id = AccountId(UUID(1L, 1L)),
            name = NotBlankTrimmedString.unsafe("Bank"),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )

        // Its statement closes with the month.
        val Visa = CreditCard(
            id = CreditCardId(UUID(4L, 1L)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 20,
            statementClosingDay = null,
            creditLimit = null,
        )

        fun bill(title: String, amount: Double, due: LocalDate) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe(title),
            description = null,
            category = null,
            time = due.atTime(9, 0).toInstant(ZoneOffset.UTC),
            settled = false,
            metadata = TransactionMetadata(
                recurringRuleId = UUID(8L, 8L),
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = null,
                creditCard = Visa.id,
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
            account = Bank.id,
        )

        fun expense(title: String, amount: Double, on: LocalDate, card: CreditCard?): Expense {
            val bill = bill(title, amount, due = on)
            val metadata = bill.metadata.copy(recurringRuleId = null, creditCard = card?.id)
            return bill.copy(settled = true, metadata = metadata)
        }
    }
}
