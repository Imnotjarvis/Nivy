package com.nivy.balance.usecase

import arrow.core.None
import com.nivy.balance.detail.MonthDetail
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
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
 * November on the Balance page, on the 15th, with bills on a card that charges on the 20th of the next
 * month: they count from the day the card charges them, before they're paid too.
 */
class MonthDetailCardBillTest {
    // October's is charged in November, and November's in December.
    private val phone = bill("Phone", 40.0, due = LocalDate.of(2026, 10, 25))
    private val cloud = bill("Cloud", 30.0, due = LocalDate.of(2026, 11, 18))
    private var transactions = listOf<Transaction>(phone, cloud)

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { it.settled && it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            transactions.filter { !it.settled && it.time in from..to }
        }
        coEvery { findFirstPaidTime() } returns null
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } returns emptyList()
    }
    private val charges = CreditCardChargeUseCase(
        creditCardRepository = mockk<CreditCardRepository> {
            coEvery { findAll() } returns listOf(Visa)
            coEvery { findById(Visa.id) } returns Visa
        },
        timeConverter = TestTimeConverter(),
    )
    private val countedDueUseCase = CountedDueUseCase(transactionRepository, charges)
    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val useCase = MonthDetailUseCase(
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
            timeProvider = Today,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        carriedOverUseCase = mockk<CarriedOverUseCase> {
            coEvery { carriedInto(any(), any(), any(), any(), any()) } returns null
        },
        exchangeUseCase = exchangeUseCase,
        timeProvider = Today,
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

    private suspend fun november(): MonthDetail =
        useCase.detail(TimePeriod(month = Month.fromMonthValue(11), year = 2026), startDayOfMonth = 1, "EUR")

    private companion object {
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
    }
}
