package com.nivy.balance.usecase

import com.nivy.balance.detail.EarlierOver
import com.nivy.balance.detail.FreeToSpend
import com.nivy.balance.detail.MonthDetail
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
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
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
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
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.domain.usecase.split.LeftADayUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

/**
 * What earlier months carry into the running one, as Balance's "Spending money left" counts it: what
 * they went over takes from it, what they saved doesn't add to it. Its amount a day is the one Home
 * asks for ([LeftADayUseCase]), which `LeftADayAgreesTest`, in `feature:budgets`, holds to Budgets'
 * tile. On November 15, 2026, with a salary of 1,000 a month and nothing else taken out of it.
 */
class MonthDetailCarriedOverTest {
    private var transactions = listOf<Transaction>()
    private var due = listOf<Transaction>()
    private var salary = 1_000.0
    private var carrySince: YearMonth? = null

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.time in from..to }
        }
        coEvery { findFirstPaidTime() } answers { transactions.minOfOrNull { it.time } }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            due.filter { it.time in from..to }
        }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } returns emptyList()
    }
    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { salaryFromIncome() } returns false
        coEvery { setAsideShare() } returns null
        coEvery { settings() } returns
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0)
        coEvery { carrySince() } answers { carrySince }
    }
    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(Visa) },
            timeConverter = TestTimeConverter(),
        ),
    )
    private val monthSplitUseCase = MonthSplitUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        exchangeUseCase = mockk<ExchangeUseCase>(),
        appPreferences = appPreferences,
        timeProvider = Today,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
    private val carriedOverUseCase = CarriedOverUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplitUseCase,
        appPreferences = appPreferences,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `it says Home's amount a day, whatever is carried over, on whichever day months start`() = runTest {
        // Bills on a card, the one due in October charged in November and November's in December.
        due = listOf(cardBill("2026-10-25", 100.0), cardBill("2026-11-18", 40.0))
        // Months from the 20th: October's is the one running on November 15th.
        for (startDay in listOf(1, 10, 20)) {
            for (since in listOf(null, September, October, November)) {
                for (spentInOctober in listOf(400.0, 1_150.0, 3_000.0)) {
                    // given
                    carrySince = since
                    transactions = listOf(
                        expense("2026-09-25", 900.0),
                        expense("2026-10-15", spentInOctober),
                        expense("2026-11-12", 250.0),
                    )

                    // then
                    withClue("carrying over from $since, $spentInOctober spent in October, months from the $startDay") {
                        val home = home(startDay).shouldNotBeNull()
                        detail(startDay).freeToSpend.shouldNotBeNull().perDay shouldBe (home.amount plusOrMinus Tiny)
                    }
                }
            }
        }
    }

    @Test
    fun `what October went over takes from what's left, and from what's left a day`() = runTest {
        // given: 150 over in October
        carrySince = October
        transactions = listOf(expense("2026-10-15", 1_150.0), expense("2026-11-12", 250.0))

        // then: 600 over the 15 days to come
        detail().freeToSpend shouldBe FreeToSpend(
            perDay = 40.0,
            daysLeft = 15,
            spent = 250.0,
            left = 600.0,
            over = EarlierOver(150.0, first = October, last = October),
        )
    }

    @Test
    fun `a bill on a card takes from what's left in the month the card charges it, before it's paid too`() = runTest {
        // given: 100 due in October, charged on November 20th, and 40 due in November, charged in December
        transactions = listOf(expense("2026-11-12", 250.0))
        due = listOf(cardBill("2026-10-25", 100.0), cardBill("2026-11-18", 40.0))

        // then: 650 over the 15 days to come
        detail().freeToSpend.shouldNotBeNull().left shouldBe 650.0
        home(startDay = 1).shouldNotBeNull().amount shouldBe (650.0 / 15 plusOrMinus Tiny)
    }

    @Test
    fun `over by more than this month has left, there's nothing left to spend`() = runTest {
        // given: 100 kept in September, 900 over in October
        carrySince = September
        transactions = listOf(
            expense("2026-09-25", 900.0),
            expense("2026-10-15", 1_900.0),
            expense("2026-11-12", 250.0),
        )

        // then: 800 over in the two months, and 750 left of this one's
        val free = detail().freeToSpend.shouldNotBeNull()
        free.left shouldBe -50.0
        free.over shouldBe EarlierOver(800.0, first = September, last = October)
    }

    @Test
    fun `what October saved isn't more to spend, nor said`() = runTest {
        // given: 600 kept in October
        carrySince = October
        transactions = listOf(expense("2026-10-15", 400.0), expense("2026-11-12", 250.0))

        detail().freeToSpend shouldBe FreeToSpend(perDay = 50.0, daysLeft = 15, spent = 250.0, left = 750.0)
    }

    @Test
    fun `what's likely left at the month's end is of what's left once October's is taken off`() = runTest {
        // given: 150 over in October
        transactions = listOf(expense("2026-10-15", 1_150.0), expense("2026-11-12", 250.0))
        val without = detail().outlook?.left.shouldNotBeNull()

        // when
        carrySince = October

        // then
        val left = detail().outlook?.left.shouldNotBeNull()
        left.likely shouldBe (without.likely - 150.0 plusOrMinus Tiny)
        left.low shouldBe (without.low - 150.0 plusOrMinus Tiny)
        left.high shouldBe (without.high - 150.0 plusOrMinus Tiny)
    }

    @Test
    fun `another month, or one without a salary, asks for nothing carried over`() = runTest {
        // given
        carrySince = October
        transactions = listOf(expense("2026-10-15", 1_150.0), expense("2026-11-12", 250.0))

        // when
        detail(period = month(October))
        salary = 0.0
        detail()

        // then
        coVerify(exactly = 0) { appPreferences.carrySince() }
    }

    // The month running today, unless another, months starting on [startDay].
    private suspend fun detail(
        startDay: Int = 1,
        period: TimePeriod = TimePeriod.currentMonth(startDay, Today),
    ): MonthDetail = MonthDetailUseCase(
        transactionRepository = transactionRepository,
        countedDueUseCase = countedDueUseCase,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank) },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
        walletBalanceUseCase = mockk<WalletBalanceUseCase> {
            coEvery { balances(any(), any()) } answers { secondArg<List<Instant>>().map { 10.0 } }
        },
        accountBalanceUseCase = mockk<AccountBalanceUseCase> {
            coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal.TEN) }
        },
        monthSplitUseCase = monthSplitUseCase,
        carriedOverUseCase = carriedOverUseCase,
        exchangeUseCase = mockk<ExchangeUseCase>(),
        timeProvider = Today,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    ).detail(period, startDayOfMonth = startDay, baseCurrency = "EUR")

    private suspend fun home(startDay: Int): LeftADay? = LeftADayUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplitUseCase,
        carriedOverUseCase = carriedOverUseCase,
        appPreferences = appPreferences,
        timeProvider = Today,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    ).leftADay(startDay, accounts = listOf(Bank), categories = emptyList(), baseCurrency = "EUR")

    private companion object {
        const val Tiny = 1e-9

        /** November 15, 2026, noon, in UTC. */
        val Today = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
        val September: YearMonth = YearMonth.of(2026, 9)
        val October: YearMonth = YearMonth.of(2026, 10)
        val November: YearMonth = YearMonth.of(2026, 11)

        val Bank = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Bank"),
            asset = AssetCode.EUR,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )

        // Its statement closes with the month, and it charges on the 20th of the next.
        val Visa = CreditCard(
            id = CreditCardId(UUID(4L, 1L)),
            account = Bank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 20,
            statementClosingDay = null,
            creditLimit = null,
        )

        fun month(month: YearMonth) = TimePeriod(
            month = Month.fromMonthValue(month.monthValue),
            year = month.year,
        )

        // Bought by choice at nine in the morning of this day.
        fun expense(date: String, amount: Double) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = LocalDate.parse(date).atTime(9, 0).toInstant(ZoneOffset.UTC),
            settled = true,
            metadata = TransactionMetadata(
                recurringRuleId = null,
                paidForDateTime = null,
                loanRecordId = null,
                purchaseDateTime = null,
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
            account = Bank.id,
        )

        // A planned payment's bill due this day, to pay with the card.
        fun cardBill(date: String, amount: Double) = expense(date, amount).let {
            it.copy(
                settled = false,
                metadata = it.metadata.copy(recurringRuleId = UUID(8L, 8L), creditCard = Visa.id),
            )
        }
    }
}
