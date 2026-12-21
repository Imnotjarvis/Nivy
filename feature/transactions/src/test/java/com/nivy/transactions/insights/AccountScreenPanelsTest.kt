package com.nivy.transactions.insights

import arrow.core.None
import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.AccountValue
import com.nivy.data.model.AccountValueId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NonNegativeDouble
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.transactions.AccountInvestmentData
import com.nivy.transactions.MonthValue
import com.nivy.transactions.NextDaysLoader
import com.nivy.transactions.insights.LentSample.Asked
import com.nivy.transactions.insights.LentSample.account
import com.nivy.transactions.insights.LentSample.dec
import com.nivy.wallet.PeriodState
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * The panels the account page lends Insights' answers, asked for on December 9, 2026, at noon: which are
 * ready, and of which account, worked out by the page's own loaders from the database's rows, with
 * accounts in euros and in dollars.
 */
class AccountScreenPanelsTest {
    private var accounts = listOf(MainBank, Dollars, Broker, Fund)

    /** Every account's transactions, and the values entered for the investments, as the database holds them. */
    private var rows = listOf<Transaction>()
    private var values = listOf<AccountValue>()

    /** What a dollar is worth in euros; null without a rate. */
    private var dollar: Double? = 0.5

    private val transactionRepository = mockk<TransactionRepository> {
        // AccountId, a value class, comes as the UUID it wraps.
        coEvery { findAllDueToBetweenByAccount(any(), any(), any()) } answers {
            val due = firstArg<Instant>()..secondArg<Instant>()
            val account = AccountId(thirdArg<UUID>())
            rows.filter { !it.settled && it.time in due && it.getFromAccount() == account }
        }
        coEvery { findAllByAccountAndBetween(any(), any(), any()) } returns emptyList()
        coEvery { findAllToAccountAndBetween(any(), any(), any()) } returns emptyList()
        coEvery { balance(any(), any(), any()) } answers {
            val account = AccountId(firstArg<UUID>())
            val dated = secondArg<Instant>()..thirdArg<Instant>()
            rows.filter { it.settled && it.time in dated && it.getFromAccount() == account }
                .sumOf { AccountValueFunctions.balance(it, account.value) }
                .toDouble()
        }
    }
    private val accountValueRepository = mockk<AccountValueRepository> {
        coEvery { findByAccount(any()) } answers { values.filter { it.account == AccountId(firstArg<UUID>()) } }
    }
    private val accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts } }
    private val accountBalanceUseCase =
        AccountBalanceUseCase(transactionRepository, accountValueRepository, Asked, TestDispatchersProvider)
    private val panels = AccountScreenPanels(
        accountRepository = accountRepository,
        accountBalanceUseCase = accountBalanceUseCase,
        exchangeUseCase = mockk<ExchangeUseCase> {
            coEvery { convert(any(), any()) } answers {
                val value = firstArg<PositiveValue>()
                val rate = dollar.takeIf { value.asset == Usd }
                if (rate == null) {
                    None
                } else {
                    Some(PositiveValue(PositiveDouble.unsafe(value.amount.value * rate), AssetCode.EUR))
                }
            }
        },
        nextDaysLoader = NextDaysLoader(
            transactionRepository = transactionRepository,
            accountRepository = accountRepository,
            categoryRepository = mockk(),
            creditCardRepository = mockk<CreditCardRepository> {
                coEvery { findByAccount(any()) } returns emptyList()
            },
            timeProvider = Asked,
            timeConverter = StandardTimeConverter(Asked),
            dispatchers = TestDispatchersProvider,
        ),
        accountInvestmentData = AccountInvestmentData(
            periodState = PeriodState(Asked),
            accountTransactionsUseCase = mockk(),
            accountBalanceUseCase = accountBalanceUseCase,
            accountValueRepository = accountValueRepository,
            timeProvider = Asked,
            timeConverter = StandardTimeConverter(Asked),
        ),
    )

    @Test
    fun `it lends an account's next days and an investment's value, each filled by Nivy`() {
        panels.panels.map { it.kind } shouldBe listOf(PanelKind.NextDays, PanelKind.AccountValue)
        panels.panels.forEach { it.kind.filledBy shouldBe PanelFiller.Nivy }
    }

    @Test
    fun `with a bill ahead and an investment valued since October, both are ready, from the balances now`() = runTest {
        // given
        belowZeroTomorrow()
        brokerSinceOctober()

        // when
        val ready = panels.ready(asked())

        // then
        ready.map { it.kind } shouldBe panels.panels.map { it.kind }
        val ahead = ready.nextDays().shouldNotBeNull()
        ahead.account shouldBe "Main Bank"
        ahead.days.currency shouldBe "EUR"
        ahead.days.today shouldBe dec(9)
        ahead.days.closes shouldBe listOf(50.0) + List(29) { -30.0 }
        ahead.days.need shouldBe 30.0
        ready.accountValue() shouldBe AccountValueShown(
            account = "Broker",
            currency = "EUR",
            months = listOf(
                MonthValue(YearMonth.of(2026, 10), value = 5_910.0, invested = 6_000.0),
                MonthValue(YearMonth.of(2026, 11), value = 7_820.0, invested = 7_000.0),
                MonthValue(YearMonth.of(2026, 12), value = 7_820.0, invested = 7_000.0),
            ),
            now = 7_820.0,
            putIn = 7_000.0,
        )
    }

    @Test
    fun `what an answer keeps of each panel draws`() = runTest {
        // given
        belowZeroTomorrow()
        brokerSinceOctober()

        // when
        val ready = panels.ready(asked())

        // then
        ready.size shouldBe 2
        ready.forEach { panel ->
            val kept = panel.data(PanelInput()).shouldNotBeNull()
            panels.panels.first { it.kind == panel.kind }.drawing(kept).shouldNotBeNull()
        }
    }

    @Test
    fun `they're as of today, whatever days are asked`() = runTest {
        // given
        belowZeroTomorrow()
        brokerSinceOctober()
        val lastYear = asked(LocalDate.of(2025, 1, 1)..LocalDate.of(2025, 12, 31))

        // then
        panels.ready(lastYear).nextDays() shouldBe panels.ready(asked()).nextDays()
        panels.ready(lastYear).accountValue() shouldBe panels.ready(asked()).accountValue()
    }

    @Test
    fun `with no accounts, or nothing scheduled and no value entered, nothing is ready`() = runTest {
        // given: money in each, and nothing ahead
        rows = listOf(income(MainBank, 50.0, "2026-12-01"), income(Broker, 6_000.0, "2026-10-05"))

        // then
        panels.ready(asked()).shouldBeEmpty()

        // given
        accounts = emptyList()

        // then
        panels.ready(asked()).shouldBeEmpty()
    }

    @Test
    fun `every account paid from is looked at, and no other`() = runTest {
        // given
        suspend fun kindsWith(type: AccountType): List<PanelKind> {
            val account = account("Wallet", type = type)
            accounts = listOf(account)
            rows = listOf(bill(account, 80.0, "2026-12-10"))
            return panels.ready(asked()).map { it.kind }
        }

        // then
        listOf(AccountType.CASH, AccountType.BANK, AccountType.SAVINGS, AccountType.OTHER).forEach { type ->
            kindsWith(type) shouldBe listOf(PanelKind.NextDays)
        }
        listOf(AccountType.INVESTMENT, AccountType.CREDIT_CARD).forEach { type -> kindsWith(type).shouldBeEmpty() }
    }

    @Test
    fun `an archived account is left out, for the next one that has something to show`() = runTest {
        // given: Main Bank falls below zero tomorrow and Dollars doesn't, Broker is larger than the fund
        belowZeroTomorrow()
        brokerSinceOctober()
        rows = rows + listOf(income(Dollars, 90.0, "2026-12-01"), bill(Dollars, 15.0, "2026-12-11"))
        rows = rows + income(Fund, 1_000.0, "2026-11-05")
        values = values + value(Fund, 1_000.0, "2026-11-20")

        // when
        accounts = listOf(MainBank.copy(archived = true), Dollars, Broker.copy(archived = true), Fund)
        val ready = panels.ready(asked())

        // then
        ready.nextDays()?.account shouldBe "Dollars"
        ready.accountValue()?.account shouldBe "Fund"

        // given
        accounts = accounts.map { it.copy(archived = true) }

        // then
        panels.ready(asked()).shouldBeEmpty()
    }

    @Test
    fun `the next days are the first account's to close below zero, in its own currency`() = runTest {
        // given: Main Bank does on the 12th, by 750 EUR, and Dollars the day before, by 5 USD
        rows = listOf(
            income(MainBank, 50.0, "2026-12-01"),
            bill(MainBank, 800.0, "2026-12-12"),
            income(Dollars, 10.0, "2026-12-01"),
            bill(Dollars, 15.0, "2026-12-11"),
        )

        // when
        val ahead = panels.ready(asked()).nextDays().shouldNotBeNull()

        // then
        ahead.account shouldBe "Dollars"
        ahead.days.currency shouldBe "USD"
        ahead.days.closes.take(4) shouldBe listOf(10.0, 10.0, -5.0, -5.0)
    }

    @Test
    fun `of two below zero from the same day, they're those of the one that goes lowest in euros`() = runTest {
        // given: 30 EUR below in one, 50 USD below in the other
        rows = listOf(
            income(MainBank, 50.0, "2026-12-01"),
            bill(MainBank, 80.0, "2026-12-10"),
            bill(Dollars, 50.0, "2026-12-10"),
        )

        // then: those are 25 EUR, 45 EUR, or can't be told
        panels.ready(asked()).nextDays()?.account shouldBe "Main Bank"
        dollar = 0.9
        panels.ready(asked()).nextDays()?.account shouldBe "Dollars"
        dollar = null
        panels.ready(asked()).nextDays()?.account shouldBe "Main Bank"
    }

    @Test
    fun `while none goes below zero, they're those of the one with the most scheduled, else of the first`() = runTest {
        // given: one bill in Main Bank, two in Dollars, and money for them
        val first = listOf(
            income(MainBank, 500.0, "2026-12-01"),
            bill(MainBank, 80.0, "2026-12-10"),
            income(Dollars, 900.0, "2026-12-01"),
            bill(Dollars, 15.0, "2026-12-11"),
        )
        rows = first + bill(Dollars, 15.0, "2026-12-30")

        // then
        panels.ready(asked()).nextDays()?.account shouldBe "Dollars"
        rows = first
        panels.ready(asked()).nextDays()?.account shouldBe "Main Bank"
    }

    @Test
    fun `the value is the largest investment's in euros`() = runTest {
        // given: 7,820 EUR, and 10,000 USD, worth 5,000 EUR and then 9,000
        brokerSinceOctober()
        rows = rows + income(Fund, 8_000.0, "2026-10-05")
        values = values + value(Fund, 10_000.0, "2026-10-20")

        // then
        panels.ready(asked()).accountValue()?.account shouldBe "Broker"
        dollar = 0.9
        val fund = panels.ready(asked()).accountValue().shouldNotBeNull()
        fund.account shouldBe "Fund"
        fund.currency shouldBe "USD"
        fund.now shouldBe 10_000.0
        fund.putIn shouldBe 8_000.0
        // Without a rate it can't be compared, however many dollars it has.
        dollar = null
        panels.ready(asked()).accountValue()?.account shouldBe "Broker"
    }

    @Test
    fun `without a rate for any of the investments, it's the largest by its own amount`() = runTest {
        // given: 10,000 USD and 90,000 JPY
        val yen = account("Yen fund", currency = "JPY", type = AccountType.INVESTMENT)
        accounts = listOf(Fund, yen)
        dollar = null
        rows = listOf(income(Fund, 8_000.0, "2026-10-05"), income(yen, 90_000.0, "2026-10-05"))
        values = listOf(value(Fund, 10_000.0, "2026-10-20"), value(yen, 90_000.0, "2026-10-20"))

        // then
        panels.ready(asked()).accountValue()?.account shouldBe "Yen fund"
    }

    @Test
    fun `a value entered this month only has no line yet, so the next largest investment is shown, if any`() = runTest {
        // given
        rows = listOf(income(Broker, 6_000.0, "2026-10-05"))
        values = listOf(value(Broker, 7_820.0, "2026-12-02"))

        // then
        panels.ready(asked()).shouldBeEmpty()

        // given: 1,000 USD, valued since November
        rows = rows + income(Fund, 1_000.0, "2026-11-05")
        values = values + value(Fund, 1_000.0, "2026-11-20")

        // then
        panels.ready(asked()).accountValue()?.account shouldBe "Fund"
    }

    @Test
    fun `the value's months start on the day asked`() = runTest {
        // given: valued on November 5th and on the 20th
        rows = listOf(income(Broker, 6_000.0, "2026-10-05"))
        values = listOf(value(Broker, 6_100.0, "2026-11-05"), value(Broker, 6_250.0, "2026-11-20"))

        // then: from the 1st, November and December; from the 10th, October's, to November 9th, and
        // November's, which today, December 9th, is in
        panels.ready(asked()).accountValue()?.months shouldBe listOf(
            MonthValue(YearMonth.of(2026, 11), value = 6_250.0, invested = 6_000.0),
            MonthValue(YearMonth.of(2026, 12), value = 6_250.0, invested = 6_000.0),
        )
        panels.ready(asked(startDayOfMonth = 10)).accountValue()?.months shouldBe listOf(
            MonthValue(YearMonth.of(2026, 10), value = 6_100.0, invested = 6_000.0),
            MonthValue(YearMonth.of(2026, 11), value = 6_250.0, invested = 6_000.0),
        )
    }

    // 50 EUR in Main Bank, and a bill of 80 tomorrow.
    private fun belowZeroTomorrow() {
        rows = rows + listOf(income(MainBank, 50.0, "2026-12-01"), bill(MainBank, 80.0, "2026-12-10"))
    }

    // 6,000 EUR put in Broker in October and 1,000 in November, valued in each.
    private fun brokerSinceOctober() {
        rows = rows + listOf(income(Broker, 6_000.0, "2026-10-05"), income(Broker, 1_000.0, "2026-11-10"))
        values = values + listOf(value(Broker, 5_910.0, "2026-10-20"), value(Broker, 7_820.0, "2026-11-20"))
    }

    private suspend fun List<ReadyPanel>.nextDays(): NextDaysShown? =
        shown(PanelKind.NextDays, NextDaysShown.serializer())

    private suspend fun List<ReadyPanel>.accountValue(): AccountValueShown? =
        shown(PanelKind.AccountValue, AccountValueShown.serializer())

    // What the answer keeps of the ready panel of a [kind], read back; null when it isn't ready.
    private suspend fun <T> List<ReadyPanel>.shown(kind: PanelKind, serializer: KSerializer<T>): T? =
        firstOrNull { it.kind == kind }?.data(PanelInput())?.let { Json.decodeFromJsonElement(serializer, it) }

    private companion object {
        val Usd = AssetCode.unsafe("USD")
        val MainBank = account("Main Bank")
        val Dollars = account("Dollars", currency = "USD")
        val Broker = account("Broker", type = AccountType.INVESTMENT)
        val Fund = account("Fund", currency = "USD", type = AccountType.INVESTMENT)

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun asked(
            days: ClosedRange<LocalDate> = LocalDate.of(2026, 1, 1)..dec(9),
            startDayOfMonth: Int = 1,
        ) = PanelsAsked(days = days, startDayOfMonth = startDayOfMonth, currency = "EUR")

        // Nine in the morning of this day.
        fun String.at(): Instant = Instant.parse("${this}T09:00:00Z")

        // Money put in an account, in its currency.
        fun income(account: Account, amount: Double, day: String) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = day.at(),
            settled = true,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        // Planned on an account, not paid.
        fun bill(account: Account, amount: Double, day: String) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Bill"),
            description = null,
            category = null,
            time = day.at(),
            settled = false,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        fun value(account: Account, amount: Double, day: String) = AccountValue(
            id = AccountValueId(UUID.randomUUID()),
            account = account.id,
            time = day.at(),
            value = NonNegativeDouble.unsafe(amount),
            cash = null,
        )
    }
}
