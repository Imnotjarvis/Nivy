package com.nivy.transactions

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.StandardTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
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
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getToAccount
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.account.AccountBalanceUseCase
import com.nivy.domain.usecase.creditcard.CreditCardChargeUseCase
import com.nivy.wallet.domain.pure.transaction.AccountValueFunctions
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

/**
 * What an account's next days are read from, on Checking, in EUR, on December 9, 2026, at noon: the
 * database's rows as its queries read them, and the balance as the account's page has it.
 */
class NextDaysLoaderTest {

    /** Every account's transactions, as the database holds them. */
    private var rows = listOf<Transaction>()
    private var clock = FixedTimeProvider(LocalDateTime.of(2026, 12, 9, 12, 0))

    private val transactionRepository = mockk<TransactionRepository> {
        // An account's own planned payments and those planned to it, by when they're due. AccountId, a
        // value class, comes as the UUID it wraps.
        coEvery { findAllDueToBetweenByAccount(any(), any(), any()) } answers {
            val due = firstArg<Instant>()..secondArg<Instant>()
            val account = AccountId(thirdArg<UUID>())
            rows.filter { !it.settled && it.time in due && account in listOf(it.getFromAccount(), it.getToAccount()) }
        }
        coEvery { findAllByAccountAndBetween(any(), any(), any()) } answers {
            val account = AccountId(firstArg<UUID>())
            val dated = secondArg<Instant>()..thirdArg<Instant>()
            rows.filter { it.settled && it.getFromAccount() == account && it.time in dated }
        }
        // A transfer paid with a card is in the receiving account from when it was made.
        coEvery { findAllToAccountAndBetween(any(), any(), any()) } answers {
            val account = AccountId(firstArg<UUID>())
            val dated = secondArg<Instant>()..thirdArg<Instant>()
            rows.filter { it.settled && it.getToAccount() == account && it.receivedAt() in dated }
        }
        coEvery { balance(any(), any(), any()) } answers {
            val account = AccountId(firstArg<UUID>())
            val dated = secondArg<Instant>()..thirdArg<Instant>()
            rows.filter { it.settled }
                .filter { if (it.getToAccount() == account) it.receivedAt() in dated else it.time in dated }
                .sumOf { AccountValueFunctions.balance(it, account.value) }
                .toDouble()
        }
    }
    private val accountRepository = mockk<AccountRepository> {
        listOf(Checking, Savings, Dollars).forEach { coEvery { findById(it.id) } returns it }
    }
    private val categoryRepository = mockk<CategoryRepository> {
        coEvery { findById(Housing.id) } returns Housing
    }
    private val creditCardRepository = mockk<CreditCardRepository> {
        coEvery { findByAccount(Checking.id) } returns listOf(Visa, Amex)
        coEvery { findAll() } returns listOf(Visa, Amex, SavingsVisa)
        listOf(Visa, Amex, SavingsVisa).forEach { coEvery { findById(it.id) } returns it }
    }

    private fun loader() = NextDaysLoader(
        transactionRepository = transactionRepository,
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        creditCardRepository = creditCardRepository,
        creditCardChargeUseCase = charges(),
        timeProvider = clock,
        timeConverter = StandardTimeConverter(clock),
        dispatchers = TestDispatchersProvider,
    )

    private fun charges() = CreditCardChargeUseCase(creditCardRepository, StandardTimeConverter(clock))

    // The balance as the account's page has it, to now.
    private suspend fun balanceNow(): Double =
        AccountBalanceUseCase(transactionRepository, mockk(), clock, TestDispatchersProvider)
            .balance(Checking).balance.toDouble()

    private suspend fun load(account: Account = Checking): NextDays? = loader().load(account, balanceNow())

    @Test
    fun `a bill paid early and a card's charge next week each count once`() = runTest {
        // given: 1,000 in on the 1st; Electricity, due tomorrow, paid yesterday; a purchase made on
        // the 1st that Visa charges on the 15th
        rows = listOf(
            income(1_000.0, at("2026-12-01T09:00:00Z")),
            expense(80.0, at("2026-12-08T09:00:00Z"), title = "Electricity")
                .copy(metadata = Metadata.copy(paidForDateTime = at("2026-12-10T09:00:00Z"))),
            purchase(Visa, 340.0, made = at("2026-12-01T18:00:00Z"), charged = at("2026-12-15T18:00:00Z")),
        )

        // when
        val days = checkNotNull(load())

        // then: the bill is in the balance and not scheduled; the charge isn't in it, and comes on the 15th
        days.closes.first() shouldBe 920.0
        days.closes[1] shouldBe 920.0
        days.closes[day(15)] shouldBe 580.0
        days.scheduled shouldBe listOf(entry(dec(15), -340.0, "Visa", TransactionType.EXPENSE, NextDayKind.Card(1)))
    }

    @Test
    fun `overdue income isn't counted, an overdue expense counts today, both listed`() = runTest {
        // given
        rows = listOf(
            income(50.0, at("2026-12-01T09:00:00Z")),
            income(60.0, at("2026-12-02T09:00:00Z"), settled = false, title = "Refund"),
            expense(25.0, at("2026-12-05T09:00:00Z"), settled = false, title = "Phone"),
        )

        // when
        val days = checkNotNull(load())

        // then
        days.closes.first() shouldBe 25.0
        days.overdue shouldBe listOf(
            entry(dec(2), 60.0, "Refund", TransactionType.INCOME, NextDayKind.Planned),
            entry(dec(5), -25.0, "Phone", TransactionType.EXPENSE, NextDayKind.Planned),
        )
        days.scheduled shouldBe emptyList()
    }

    @Test
    fun `a transfer counts what it takes out, and what it brings in from another currency`() = runTest {
        // given: 100 USD from Dollars that come in as 92 EUR, and 200 EUR put away in Savings
        rows = listOf(
            transfer(from = Dollars, to = Checking, sent = 100.0, received = 92.0, at("2026-12-11T09:00:00Z")),
            transfer(from = Checking, to = Savings, sent = 200.0, received = 200.0, at("2026-12-12T09:00:00Z")),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 150.0))

        // then
        days.scheduled shouldBe listOf(
            entry(dec(11), 92.0, null, TransactionType.TRANSFER, NextDayKind.Transfer("Dollars", out = false)),
            entry(dec(12), -200.0, null, TransactionType.TRANSFER, NextDayKind.Transfer("Savings", out = true)),
        )
        days.closes.take(4) shouldBe listOf(150.0, 150.0, 242.0, 42.0)
    }

    @Test
    fun `a card's charges on a day are one, under the card's name`() = runTest {
        // given: three Visa purchases, two charged on the 15th, and one by Amex the same day
        rows = listOf(
            purchase(Visa, 120.0, made = at("2026-11-20T10:00:00Z"), charged = at("2026-12-15T10:00:00Z")),
            purchase(Visa, 30.5, made = at("2026-11-28T10:00:00Z"), charged = at("2026-12-15T10:00:00Z")),
            purchase(Amex, 45.0, made = at("2026-11-25T10:00:00Z"), charged = at("2026-12-15T11:00:00Z")),
            purchase(Visa, 12.0, made = at("2026-12-05T10:00:00Z"), charged = at("2027-01-05T10:00:00Z")),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 500.0))

        // then
        days.scheduled shouldBe listOf(
            entry(dec(15), -150.5, "Visa", TransactionType.EXPENSE, NextDayKind.Card(2)),
            entry(dec(15), -45.0, "Amex", TransactionType.EXPENSE, NextDayKind.Card(1)),
            entry(jan(5), -12.0, "Visa", TransactionType.EXPENSE, NextDayKind.Card(1)),
        )
    }

    @Test
    fun `what's dated after now counts on its day, and what's dated earlier today is in the balance`() = runTest {
        // given: the morning's coffee, a dinner booked for tonight, and the rent entered for the 20th
        rows = listOf(
            income(100.0, at("2026-12-01T09:00:00Z")),
            expense(4.0, at("2026-12-09T08:00:00Z"), title = "Coffee"),
            expense(60.0, at("2026-12-09T20:00:00Z"), title = "Dinner"),
            expense(650.0, at("2026-12-20T09:00:00Z"), category = Housing.id),
        )

        // when
        val days = checkNotNull(load())

        // then
        days.closes.first() shouldBe 36.0
        days.scheduled shouldBe listOf(
            entry(dec(9), -60.0, "Dinner", TransactionType.EXPENSE, NextDayKind.Entered),
            entry(dec(20), -650.0, "Housing", TransactionType.EXPENSE, NextDayKind.Entered),
        )
    }

    @Test
    fun `a transfer paid with another account's card comes in when it's made`() = runTest {
        // given: Savings' card paid for one made on the 1st, charged on the 15th, already in the
        // balance; and for one to be made on the 12th, charged in January
        rows = listOf(
            transfer(from = Savings, to = Checking, sent = 70.0, received = 70.0, at("2026-12-15T09:00:00Z"))
                .copy(settled = true, metadata = Metadata.copy(purchaseDateTime = at("2026-12-01T09:00:00Z"))),
            transfer(from = Savings, to = Checking, sent = 30.0, received = 30.0, at("2027-01-15T09:00:00Z"))
                .copy(settled = true, metadata = Metadata.copy(purchaseDateTime = at("2026-12-12T09:00:00Z"))),
        )

        // when
        val days = checkNotNull(load())

        // then
        days.closes.first() shouldBe 70.0
        days.scheduled shouldBe listOf(
            entry(dec(12), 30.0, null, TransactionType.TRANSFER, NextDayKind.Transfer("Savings", out = false)),
        )
    }

    @Test
    fun `a planned payment on a card moves the balance the day the card charges it, before it's paid and after`() =
        runTest {
            // given: 100 now, 2,000 of pay due on January 5th, an insurance of 150 due today, which Amex
            // charges on the 28th, and a trip of 500 due that day, which Visa charges on January 15th
            val today = expense(150.0, at("2026-12-09T09:00:00Z"), settled = false, title = "Insurance", card = Amex)
            val later = expense(500.0, at("2026-12-28T09:00:00Z"), settled = false, title = "Travel", card = Visa)
            val pay = income(2_000.0, at("2027-01-05T09:00:00Z"), settled = false, title = "Pay")
            rows = listOf(income(100.0, at("2026-12-01T09:00:00Z")), pay, today, later)
            val planned = checkNotNull(load())

            // when: today's is paid
            val paid = charges().dated(today.copy(settled = true))
            rows = rows - today + paid
            val once = checkNotNull(load())

            // then: the trip's charge is past the 30 days
            planned.scheduled shouldBe listOf(
                entry(dec(28), -150.0, "Insurance", TransactionType.EXPENSE, NextDayKind.Planned, card = "Amex"),
                entry(jan(5), 2_000.0, "Pay", TransactionType.INCOME, NextDayKind.Planned),
            )
            planned.overdue shouldBe emptyList()
            planned.closes[day(27)] shouldBe 100.0
            planned.closes[day(28)] shouldBe -50.0
            once.closes shouldBe planned.closes
        }

    @Test
    fun `a card's payment due before today is overdue only once the day the card charges it is past`() = runTest {
        // given: due on December 2nd and on November 2nd, which Amex charges on the 28th of the same month
        rows = listOf(
            expense(30.0, at("2026-12-02T09:00:00Z"), settled = false, title = "Cloud", card = Amex),
            expense(20.0, at("2026-11-02T09:00:00Z"), settled = false, title = "Phone", card = Amex),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 100.0))

        // then
        days.scheduled shouldBe
            listOf(entry(dec(28), -30.0, "Cloud", TransactionType.EXPENSE, NextDayKind.Planned, card = "Amex"))
        days.overdue shouldBe
            listOf(entry(LocalDate.of(2026, 11, 2), -20.0, "Phone", TransactionType.EXPENSE, NextDayKind.Planned))
        days.closes.first() shouldBe 80.0
        days.closes[day(28)] shouldBe 50.0
    }

    @Test
    fun `a transfer planned with a card leaves when the card charges it, and comes in on its due day`() = runTest {
        // given: 70 in by Savings' card, 40 out by Amex, both due on the 10th and charged later
        val due = at("2026-12-10T09:00:00Z")
        rows = listOf(
            transfer(from = Savings, to = Checking, sent = 70.0, received = 70.0, due, card = SavingsVisa),
            transfer(from = Checking, to = Savings, sent = 40.0, received = 40.0, due, card = Amex),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 100.0))

        // then
        days.scheduled shouldBe listOf(
            entry(dec(10), 70.0, null, TransactionType.TRANSFER, NextDayKind.Transfer("Savings", out = false)),
            entry(dec(28), -40.0, null, TransactionType.TRANSFER, NextDayKind.Transfer("Savings", out = true), "Amex"),
        )
    }

    @Test
    fun `the days are the phone's, late on the last one in and just after it out`() = runTest {
        // given: in New York, where it's December 9 at noon; its days start at 05:00 in UTC
        clock = FixedTimeProvider(LocalDateTime.of(2026, 12, 9, 12, 0), ZoneId.of("America/New_York"))
        rows = listOf(
            // December 8, 23:00 there: overdue
            expense(10.0, at("2026-12-09T04:00:00Z"), settled = false, title = "Parking"),
            // January 7, 23:30 there: the last day
            expense(20.0, at("2027-01-08T04:30:00Z"), settled = false, title = "Insurance"),
            // January 8, 00:30 there: the day after
            expense(650.0, at("2027-01-08T05:30:00Z"), settled = false, title = "Rent"),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 100.0))

        // then
        days.today shouldBe dec(9)
        days.overdue.map { it.title } shouldBe listOf("Parking")
        days.scheduled.map { it.title to it.day } shouldBe listOf("Insurance" to jan(7))
        days.closes.last() shouldBe 70.0
    }

    @Test
    fun `an entry goes by its title, else its category's name, else by nothing`() = runTest {
        // given
        rows = listOf(
            expense(650.0, at("2026-12-20T09:00:00Z"), settled = false, category = Housing.id),
            expense(15.0, at("2026-12-21T09:00:00Z"), settled = false),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 1_000.0))

        // then
        days.scheduled.map { it.title } shouldBe listOf("Housing", null)
    }

    @Test
    fun `a loan come in ahead hides as one, and any other entry by its type`() = runTest {
        // given
        val loan = income(5_000.0, at("2026-12-20T09:00:00Z"))
        rows = listOf(
            loan.copy(metadata = Metadata.copy(loanId = UUID.randomUUID())),
            income(60.0, at("2026-12-21T09:00:00Z")),
            expense(15.0, at("2026-12-22T09:00:00Z"), settled = false),
        )

        // when
        val days = checkNotNull(loader().load(Checking, balance = 1_000.0))

        // then
        days.scheduled.map { it.amountKind } shouldBe
            listOf(AmountKind.Mixed, AmountKind.Income, AmountKind.Spending)
    }

    @Test
    fun `nothing scheduled, there are no next days`() = runTest {
        // given
        rows = listOf(income(1_000.0, at("2026-12-01T09:00:00Z")))

        // then
        load() shouldBe null
    }

    @Test
    fun `an investment and a credit card have no next days, and nothing is read for them`() = runTest {
        // given
        rows = listOf(expense(80.0, at("2026-12-10T09:00:00Z"), settled = false))

        // then
        listOf(AccountType.INVESTMENT, AccountType.CREDIT_CARD).forEach { type ->
            loader().load(Checking.copy(type = type), balance = 50.0) shouldBe null
        }
        listOf(AccountType.BANK, AccountType.CASH, AccountType.SAVINGS, AccountType.OTHER).forEach { type ->
            checkNotNull(loader().load(Checking.copy(type = type), balance = 50.0)).firstBelow shouldBe 1
        }
        coVerify(exactly = 4) { transactionRepository.findAllDueToBetweenByAccount(any(), any(), any()) }
    }

    private fun day(dayOfMonth: Int): Int = dayOfMonth - 9

    private fun entry(
        day: LocalDate,
        amount: Double,
        title: String?,
        type: TransactionType,
        kind: NextDayKind,
        card: String? = null,
    ) = NextDayEntry(day, amount, title, type, kind, card)

    private fun income(amount: Double, time: Instant, settled: Boolean = true, title: String? = null) = Income(
        id = TransactionId(UUID.randomUUID()),
        title = title?.let(NotBlankTrimmedString::unsafe),
        description = null,
        category = null,
        time = time,
        settled = settled,
        metadata = Metadata,
        value = eur(amount),
        account = Checking.id,
    )

    private fun expense(
        amount: Double,
        time: Instant,
        settled: Boolean = true,
        title: String? = null,
        category: CategoryId? = null,
        card: CreditCard? = null,
    ) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = title?.let(NotBlankTrimmedString::unsafe),
        description = null,
        category = category,
        time = time,
        settled = settled,
        metadata = Metadata.copy(creditCard = card?.id),
        value = eur(amount),
        account = Checking.id,
    )

    // Paid with [card]: dated when the card charges it, made earlier.
    private fun purchase(card: CreditCard, amount: Double, made: Instant, charged: Instant) =
        expense(amount, charged).copy(metadata = Metadata.copy(purchaseDateTime = made, creditCard = card.id))

    // Planned, not paid.
    private fun transfer(
        from: Account,
        to: Account,
        sent: Double,
        received: Double,
        time: Instant,
        card: CreditCard? = null,
    ) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = time,
        settled = false,
        metadata = Metadata.copy(creditCard = card?.id),
        fromAccount = from.id,
        fromValue = PositiveValue(PositiveDouble.unsafe(sent), from.asset),
        toAccount = to.id,
        toValue = PositiveValue(PositiveDouble.unsafe(received), to.asset),
    )

    // When the receiving account has it: a transfer paid with a card, from when it was made.
    private fun Transaction.receivedAt(): Instant = metadata.purchaseDateTime ?: time

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Checking = account("Checking", Eur)
        val Savings = account("Savings", Eur)
        val Dollars = account("Dollars", AssetCode.unsafe("USD"))
        val Visa = card("Visa")

        // Its statement closes on the 10th.
        val Amex = card("Amex").copy(chargeDay = 28, statementClosingDay = 10)
        val SavingsVisa = card("Savings Visa").copy(account = Savings.id)
        val Housing = Category(
            id = CategoryId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe("Housing"),
            color = ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun at(time: String): Instant = Instant.parse(time)

        fun dec(day: Int): LocalDate = LocalDate.of(2026, 12, day)

        fun jan(day: Int): LocalDate = LocalDate.of(2027, 1, day)

        fun eur(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), Eur)

        fun account(name: String, asset: AssetCode) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = asset,
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = 0.0,
        )

        fun card(name: String) = CreditCard(
            id = CreditCardId(UUID.randomUUID()),
            account = Checking.id,
            name = NotBlankTrimmedString.unsafe(name),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = null,
        )
    }
}
