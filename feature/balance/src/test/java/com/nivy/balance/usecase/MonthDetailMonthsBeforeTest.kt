package com.nivy.balance.usecase

import arrow.core.None
import com.nivy.balance.detail.MonthDetail
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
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
import com.nivy.wallet.domain.pure.spending.Runway
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID

/**
 * What the Balance page sets a month against, all from its paid purchases: the month before, of which all
 * counts once the month is over, and the months whose spending says how long the balance lasts.
 */
class MonthDetailMonthsBeforeTest {
    private val spent = mutableListOf<Expense>()

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            spent.filter { it.time in firstArg<Instant>()..secondArg() }
        }
        coEvery { findAllDueToBetween(any(), any()) } returns emptyList()
        coEvery { findFirstPaidTime() } answers { spent.minOfOrNull { it.time } }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } returns emptyList()
    }
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    @Test
    fun `a month over is set against all of the month before, a longer or a shorter one`() = runTest {
        // given the same rent on each month's last day, September's 30th too
        spend(500.0, month = 9, day = 30)
        spend(500.0, month = 10, day = 31)
        spend(500.0, month = 11, day = 30)

        // when
        val today = LocalDate.of(2026, 12, 5)
        val october = month(10, today)
        val november = month(11, today)

        // then
        october.categoryChange() shouldBe 0.0
        october.pace.shouldNotBeNull().comparedTo shouldBe LocalDate.of(2026, 9, 30)
        november.categoryChange() shouldBe 0.0
        november.pace.shouldNotBeNull().comparedTo shouldBe LocalDate.of(2026, 10, 31)
    }

    @Test
    fun `a month over that starts on another day is set against all of the one before too`() = runTest {
        // given months from the 15th: October's 31 days end on November 14th, November's 30 a month later
        spend(500.0, month = 11, day = 14)
        spend(500.0, month = 12, day = 14)

        // when
        val november = month(11, today = LocalDate.of(2026, 12, 20), startDay = 15)

        // then
        november.categoryChange() shouldBe 0.0
        november.pace.shouldNotBeNull().comparedTo shouldBe LocalDate.of(2026, 11, 14)
    }

    @Test
    fun `a running month is set against the one before by the same day, on its last one too`() = runTest {
        // given a rent on October 31st, a day November doesn't have
        spend(100.0, month = 10, day = 30)
        spend(500.0, month = 10, day = 31)
        spend(150.0, month = 11, day = 30)

        // when
        val november = month(11, today = LocalDate.of(2026, 11, 30))

        // then
        november.categoryChange() shouldBe 0.5
        november.pace.shouldNotBeNull().comparedTo shouldBe LocalDate.of(2026, 10, 30)
    }

    @Test
    fun `on a day a shorter month before didn't have, a forecast stands in for it, or else all of it`() = runTest {
        // given
        spend(100.0, month = 2, day = 1)
        spend(150.0, month = 3, day = 2)

        // when March has a day left, then none
        val withForecast = month(3, today = LocalDate.of(2026, 3, 30))
        val lastDay = month(3, today = LocalDate.of(2026, 3, 31))

        // then
        withForecast.outlook.shouldNotBeNull()
        withForecast.pace.shouldNotBeNull().comparedTo.shouldBeNull()
        lastDay.outlook.shouldBeNull()
        lastDay.pace.shouldNotBeNull().comparedTo shouldBe LocalDate.of(2026, 2, 28)
        lastDay.categoryChange() shouldBe 0.5
    }

    @Test
    fun `how long the balance lasts isn't known until a month is tracked whole`() = runTest {
        // given 300 spent in November, the first of it on the 25th
        spend(300.0, month = 11, day = 25)
        month(12, today = LocalDate.of(2026, 12, 5)).runway.shouldBeNull()

        // when November was tracked from its first day
        spend(100.0, month = 11, day = 1)

        // then
        month(12, today = LocalDate.of(2026, 12, 5)).runway shouldBe
            Runway(months = Held / 400.0, monthly = 400.0, over = 1)
    }

    @Test
    fun `the month tracking began in, but not on its first day, is no part of a month's average spending`() = runTest {
        // given 300 in the last days of September, then two months tracked whole
        spend(300.0, month = 9, day = 25)
        spend(1_000.0, month = 10, day = 10)
        spend(1_400.0, month = 11, day = 10)

        // then
        month(12, today = LocalDate.of(2026, 12, 5)).runway shouldBe
            Runway(months = Held / 1_200.0, monthly = 1_200.0, over = 2)
    }

    private suspend fun month(month: Int, today: LocalDate, startDay: Int = 1): MonthDetail {
        val time = FixedTimeProvider(today.atTime(12, 0))
        val countedDueUseCase = CountedDueUseCase(
            transactionRepository = transactionRepository,
            creditCardChargeUseCase = CreditCardChargeUseCase(
                creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns emptyList() },
                timeConverter = TestTimeConverter(),
            ),
        )
        val useCase = MonthDetailUseCase(
            transactionRepository = transactionRepository,
            countedDueUseCase = countedDueUseCase,
            accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(Bank) },
            categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
            budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
            walletBalanceUseCase = mockk<WalletBalanceUseCase> {
                coEvery { balances(any(), any()) } answers { secondArg<List<Instant>>().map { Held } }
            },
            accountBalanceUseCase = mockk<AccountBalanceUseCase> {
                coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal(Held)) }
            },
            monthSplitUseCase = MonthSplitUseCase(
                transactionRepository = transactionRepository,
                countedDueUseCase = countedDueUseCase,
                exchangeUseCase = exchangeUseCase,
                appPreferences = mockk<AppPreferences> {
                    coEvery { salary() } returns 0.0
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
        return useCase.detail(TimePeriod(month = Month.fromMonthValue(month), year = 2026), startDay, "EUR")
    }

    private fun MonthDetail.categoryChange(): Double? = habits.shouldNotBeNull().categories.single().change

    private fun spend(amount: Double, month: Int, day: Int) {
        spent += Expense(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = LocalDate.of(2026, month, day).atTime(9, 0).toInstant(ZoneOffset.UTC),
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
    }

    private companion object {
        const val Held = 6_000.0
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
    }
}
