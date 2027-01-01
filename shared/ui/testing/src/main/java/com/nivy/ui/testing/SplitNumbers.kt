package com.nivy.ui.testing

import arrow.core.None
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.Theme
import com.nivy.base.time.TimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CreditCard
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.CountedDueUseCase
import com.nivy.domain.usecase.split.CarriedOverUseCase
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.split.RunningMonthUseCase
import io.mockk.coEvery
import io.mockk.mockk
import java.time.Instant
import java.time.YearMonth

/**
 * The real use cases that split a month's salary and say what's left of it, over what a test gives
 * them: the [transactions], paid and still due, and the [accounts], [categories] and [cards], read
 * again each time, so that a test can change them, and what the settings hold, its own to set. Euros
 * are the base currency, and no other has a rate.
 */
class SplitNumbers(
    private val accounts: () -> List<Account>,
    private val categories: List<Category> = emptyList(),
    private val cards: () -> List<CreditCard> = { emptyList() },
    private val transactions: () -> List<Transaction>,
) {
    var salary = 0.0
    var fromIncome = false
    var setAside = 0.0
    var carrySince: YearMonth? = null
    var startDay = 1

    val preferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { salaryFromIncome() } answers { fromIncome }
        coEvery { setAsideShare() } returns null
        coEvery { settings() } answers { AppSettings(Theme.AUTO, baseCurrency = "EUR", bufferAmount = setAside) }
        coEvery { carrySince() } answers { carrySince }
        coEvery { startDayOfMonth() } answers { startDay }
    }
    val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers { dated(firstArg(), secondArg()) }
        coEvery { findAllDueToBetween(any(), any()) } answers { dated(firstArg(), secondArg(), settled = false) }
        coEvery { findFirstPaidTime() } answers { transactions().filter { it.settled }.minOfOrNull { it.time } }
        // By the day they were made: one paid by card is dated when it's charged.
        coEvery { findAllTransfersMadeBetween(any(), any()) } answers {
            dated(firstArg(), secondArg()) { it.metadata.purchaseDateTime ?: it.time }.filterIsInstance<Transfer>()
        }
        // By the day they were due, or, never planned, the day they came in.
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            dated(firstArg(), secondArg()) { it.metadata.paidForDateTime ?: it.time }.filterIsInstance<Income>()
        }
    }
    val accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts() } }
    val categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns categories }
    val currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR }
    val exchange = mockk<ExchangeUseCase> { coEvery { convert(any<PositiveValue>(), any()) } returns None }
    val countedDue = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } answers { cards() } },
            timeConverter = TestTimeConverter(),
        ),
    )

    fun monthSplit(today: TimeProvider) = MonthSplitUseCase(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        currencyRepository = currencyRepository,
        countedDueUseCase = countedDue,
        exchangeUseCase = exchange,
        appPreferences = preferences,
        timeProvider = today,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    fun carriedOver(today: TimeProvider) = CarriedOverUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplit(today),
        appPreferences = preferences,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    fun runningMonth(today: TimeProvider) = RunningMonthUseCase(
        transactionRepository = transactionRepository,
        monthSplitUseCase = monthSplit(today),
        carriedOverUseCase = carriedOver(today),
        appPreferences = preferences,
        timeProvider = today,
        timeConverter = TestTimeConverter(),
    )

    private fun dated(
        from: Instant,
        to: Instant,
        settled: Boolean = true,
        at: (Transaction) -> Instant = Transaction::time,
    ): List<Transaction> = transactions().filter { it.settled == settled && at(it) in from..to }
}
