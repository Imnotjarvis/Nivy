package com.nivy.domain.usecase.split

import arrow.core.None
import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Account
import com.nivy.data.model.Category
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
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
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
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.data.LeftOut
import com.nivy.wallet.domain.pure.split.Broker
import com.nivy.wallet.domain.pure.split.Card
import com.nivy.wallet.domain.pure.split.Cent
import com.nivy.wallet.domain.pure.split.Dollars
import com.nivy.wallet.domain.pure.split.DueBill
import com.nivy.wallet.domain.pure.split.EatingOut
import com.nivy.wallet.domain.pure.split.Groceries
import com.nivy.wallet.domain.pure.split.Housing
import com.nivy.wallet.domain.pure.split.Investments
import com.nivy.wallet.domain.pure.split.Leisure
import com.nivy.wallet.domain.pure.split.MonthSplit
import com.nivy.wallet.domain.pure.split.MainBank
import com.nivy.wallet.domain.pure.split.Pesos
import com.nivy.wallet.domain.pure.split.SavingsBox
import com.nivy.wallet.domain.pure.split.Transport
import com.nivy.wallet.domain.pure.split.Utilities
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.util.UUID

class MonthSplitUseCaseTest {
    private var salary = 2_000.0
    private var setAside = 400.0
    private var share: Double? = null
    private var fromIncome = false
    private val accounts = listOf(MainBank, Card, Broker, SavingsBox, Dollars, Pesos)
    private val categories = listOf(Groceries, EatingOut, Leisure, Transport, Housing, Utilities)

    // The month's paid transactions, as Budgets reads them, of every account.
    private val paid = mutableListOf<Transaction>(
        income(day = 1, amount = 2_000.0, title = "Salary"),
        expense(day = 1, amount = 400.0, title = "Rent", category = Housing, recurring = true),
        expense(day = 5, amount = 25.0, title = "Phone", category = Utilities, recurring = true),
        // 80 dollars are 40 euros.
        expense(day = 10, amount = 80.0, title = "Internet", category = Utilities, account = Dollars, recurring = true),
        expense(day = 3, amount = 70.0, category = Groceries),
        expense(day = 12, amount = 48.40, category = Groceries, account = Card),
        expense(day = 7, amount = 62.30, category = EatingOut),
        expense(day = 14, amount = 24.0, category = Leisure),
        expense(day = 15, amount = 14.50, category = Transport),
        transfer(day = 2, from = MainBank, to = Broker, amount = 300.0),
    )

    // What's still due in the month: the repository's.
    private val due = mutableListOf<Transaction>(
        expense(day = 22, amount = 60.0, title = "Electricity", category = Utilities, recurring = true, paid = false),
        expense(day = 20, amount = 35.0, title = "Gym", category = Leisure, recurring = true, paid = false),
    )

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            paid.filter { it.time in from..to }
        }
        coEvery { findAllDueToBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            due.filter { it.time in from..to }
        }
        // The paid transfers by the day they were made: one paid by card is dated when it's charged.
        coEvery { findAllTransfersMadeBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            paid.filter { it is Transfer && it.settled && (it.metadata.purchaseDateTime ?: it.time) in from..to }
        }
        // The received incomes by the day they were due, or, never planned, the day they came in.
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            val (from, to) = firstArg<Instant>() to secondArg<Instant>()
            paid.filter { it is Income && it.settled && (it.metadata.paidForDateTime ?: it.time) in from..to }
        }
    }

    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } answers { salary }
        coEvery { setAsideShare() } answers { share }
        coEvery { salaryFromIncome() } answers { fromIncome }
        coEvery { settings() } answers {
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = setAside)
        }
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns listOf(Visa) },
            timeConverter = TestTimeConverter(),
        ),
    )

    private val useCase = MonthSplitUseCase(
        transactionRepository = transactionRepository,
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns accounts },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns categories },
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns Eur },
        countedDueUseCase = countedDueUseCase,
        exchangeUseCase = mockk<ExchangeUseCase> {
            // 1 USD = 0.5 EUR; pesos have no rate.
            coEvery { convert(any<PositiveValue>(), Eur) } answers {
                val value = firstArg<PositiveValue>()
                when (value.asset) {
                    Usd -> Some(PositiveValue(PositiveDouble.unsafe(value.amount.value * 0.5), Eur))
                    Eur -> Some(value)
                    else -> None
                }
            }
        },
        appPreferences = appPreferences,
        timeProvider = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0)),
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `the sample month splits from the settings, the month's transactions and what's still due`() = runTest {
        // when
        val split = split()

        // then
        split.salary shouldBe 2_000.0
        split.setAside shouldBe 400.0
        split.bills.paid shouldBe (465.0 plusOrMinus Cent)
        split.bills.due shouldBe listOf(
            DueBill(LocalDate.of(2026, 11, 20), "Gym", "Main Bank", 35.0),
            DueBill(LocalDate.of(2026, 11, 22), "Electricity", "Main Bank", 60.0),
        )
        split.investments shouldBe Investments(moved = 300.0, planned = 0.0, accounts = persistentListOf("Broker"))
        split.firstDay shouldBe LocalDate.of(2026, 11, 1)
        split.days shouldBe 30
        split.current shouldBe true
        split.elapsed shouldBe 15
        split.spent shouldBe (219.20 plusOrMinus Cent)
        split.whereItWent.map { it.name } shouldBe listOf("Groceries", "Eating out", "Leisure", "Transport")
        split.free shouldBe (740.0 plusOrMinus Cent)
        split.left shouldBe (520.80 plusOrMinus Cent)
        split.aheadOfEvenPace shouldBe (150.80 plusOrMinus Cent)
        coVerify { transactionRepository.findAllDueToBetween(November.from, November.to) }
    }

    @Test
    fun `a purchase paid by card counts in the month the card charges it`() = runTest {
        // given bought on November 12th, charged and paid on December 3rd
        paid += expense(day = 3, month = 12, amount = 80.0, category = Leisure, account = Card, boughtOn = 12)

        // when
        val november = split()
        val december = split(range = December)

        // then
        november.spent shouldBe (219.20 plusOrMinus Cent)
        december.current shouldBe false
        december.chargedLaterByDay[2] shouldBe 80.0
        december.spent shouldBe 80.0
        december.left shouldBe (december.free - 80.0 plusOrMinus Cent)
    }

    @Test
    fun `a transfer into investments paid by card counts in the month it was made, not the one it's charged in`() =
        runTest {
            // given made by card on November 28th and charged on December 15th, and one made on
            // October 30th and charged on November 10th
            paid += transfer(day = 15, month = 12, from = MainBank, to = Broker, amount = 200.0, made = at(28))
            paid += transfer(day = 10, from = MainBank, to = Broker, amount = 150.0, made = at(30, month = 10))

            // when
            val november = split()
            val december = split(range = December)

            // then: November's 300 and the 200 made in it
            november.investments.moved shouldBe 500.0
            december.investments.moved shouldBe 0.0
        }

    @Test
    fun `taken from each month's income, the salary is the month's incomes, paid and planned, but a loan's`() =
        runTest {
            // given: the 2,000 salary paid, a refund of 150 planned on the 25th, and 500 borrowed on the 8th
            fromIncome = true
            share = 0.2
            due += income(day = 25, amount = 150.0, title = "Refund", paid = false)
            paid += income(day = 8, amount = 500.0, title = "Borrowed", loan = true)

            // when
            val split = split()

            // then
            split.fromIncome shouldBe true
            split.salary shouldBe 2_150.0
            split.setAside shouldBe (430.0 plusOrMinus Cent)
        }

    @Test
    fun `taken from each month's income, one received after the month it was due counts in that month`() =
        runTest {
            // given: a bonus due on November 30th, marked received on December 1st
            fromIncome = true
            paid += income(day = 1, month = 12, amount = 1_000.0, title = "Bonus", paidFor = at(30))

            // when
            val november = split()
            val december = split(range = December)

            // then
            november.salary shouldBe 3_000.0
            december.salary shouldBe 0.0
        }

    @Test
    fun `taken from each month's income, one received early for a later month counts in that month`() = runTest {
        // given: December's bonus, due on December 1st, received on November 28th
        fromIncome = true
        paid += income(day = 28, amount = 1_000.0, title = "Bonus", paidFor = at(1, month = 12))

        // when
        val november = split()
        val december = split(range = December)

        // then
        november.salary shouldBe 2_000.0
        december.salary shouldBe 1_000.0
    }

    @Test
    fun `taken from each month's income, one never planned counts in the month it came in`() = runTest {
        // given: a gift on November 30th, never planned
        fromIncome = true
        paid += income(day = 30, amount = 1_000.0, title = "Gift")

        // when
        val november = split()
        val december = split(range = December)

        // then
        november.salary shouldBe 3_000.0
        december.salary shouldBe 0.0
    }

    @Test
    fun `taken from each month's income, a planned one counts once before and once after it's marked received`() =
        runTest {
            // given: a bonus due on November 30th
            fromIncome = true
            val planned = income(day = 30, amount = 1_000.0, title = "Bonus", paid = false)
            due += planned

            // when: planned, received on the 29th, received on December 1st instead
            val whilePlanned = split()
            due -= planned
            val early = income(day = 29, amount = 1_000.0, title = "Bonus", paidFor = at(30))
            paid += early
            val receivedInIt = split()
            paid -= early
            paid += income(day = 1, month = 12, amount = 1_000.0, title = "Bonus", paidFor = at(30))
            val receivedAfter = split()
            val december = split(range = December)

            // then
            whilePlanned.salary shouldBe 3_000.0
            receivedInIt.salary shouldBe 3_000.0
            receivedAfter.salary shouldBe 3_000.0
            december.salary shouldBe 0.0
        }

    @Test
    fun `before a salary and an amount set aside are set, both are 0`() = runTest {
        // given
        salary = 0.0
        coEvery { appPreferences.settings() } returns null

        // when
        val split = split()

        // then
        split.salary shouldBe 0.0
        split.setAside shouldBe 0.0
    }

    @Test
    fun `over part of a month, the salary and what's set aside are that part of the settings'`() = runTest {
        // when: half of November, as a period that cuts it counts it
        val split = splits(MonthPart(November, share = 0.5)).single()

        // then
        split.salary shouldBe 1_000.0
        split.setAside shouldBe 200.0
        split.spent shouldBe (219.20 plusOrMinus Cent)
    }

    @Test
    fun `split together, each month is as it's split alone, from what's read once for all of them`() = runTest {
        // given: the salary taken from each month's income, and what one month has by its date and the
        // other counts: made by card in November, a purchase and a transfer charged in December, and
        // November's bonus, received in it
        fromIncome = true
        paid += expense(day = 3, month = 12, amount = 80.0, category = Leisure, account = Card, boughtOn = 12)
        paid += transfer(day = 15, month = 12, from = MainBank, to = Broker, amount = 200.0, made = at(28))
        paid += income(day = 1, month = 12, amount = 1_000.0, title = "Bonus", paidFor = at(30))
        paid += income(day = 2, month = 12, amount = 1_900.0, title = "Salary")
        due += income(day = 26, amount = 150.0, title = "Refund", paid = false)
        val november = split()
        val december = split(range = December)

        // when
        val together = splits(MonthPart(November), MonthPart(December))

        // then
        together shouldBe listOf(november, december)
        together.map { it.salary } shouldBe listOf(3_150.0, 1_900.0)
        together.map { it.investments.moved } shouldBe listOf(500.0, 0.0)
        coVerify(exactly = 1) {
            transactionRepository.findAllDueToBetween(November.from, December.to)
            transactionRepository.findAllTransfersMadeBetween(November.from, December.to)
            transactionRepository.findAllIncomesPaidForBetween(November.from, December.to)
        }
        splits() shouldBe emptyList()
    }

    @Test
    fun `only what's settled is paid`() = runTest {
        // given: Budgets hands over a transaction not yet paid
        paid.clear()
        paid += expense(day = 3, amount = 50.0, category = Groceries, paid = false)

        // when
        val split = split()

        // then
        split.spent shouldBe 0.0
    }

    @Test
    fun `what's paid from an account outside the balance isn't counted`() = runTest {
        // given
        paid.clear()
        paid += expense(day = 3, amount = 50.0, category = Groceries, account = SavingsBox)
        paid += expense(day = 4, amount = 10.0, category = Groceries)

        // when
        val split = split()

        // then
        split.spent shouldBe 10.0
    }

    @Test
    fun `amounts in another currency count in the base currency, without a rate not at all`() = runTest {
        // given
        paid.clear()
        paid += expense(day = 3, amount = 50.0, category = Groceries, account = Dollars)
        paid += expense(day = 4, amount = 1_000.0, category = Groceries, account = Pesos)
        paid += transfer(day = 5, from = Dollars, to = Broker, amount = 100.0, received = 50.0)
        paid += transfer(day = 6, from = Pesos, to = Broker, amount = 1_000.0, received = 50.0)
        due.clear()
        due += expense(day = 20, amount = 30.0, title = "Gym", account = Dollars, recurring = true, paid = false)
        due += expense(day = 21, amount = 300.0, title = "Rent", account = Pesos, recurring = true, paid = false)

        // when
        val split = split()

        // then
        split.spent shouldBe 25.0
        split.investments.moved shouldBe 50.0
        split.bills.due shouldBe listOf(DueBill(LocalDate.of(2026, 11, 20), "Gym", "Dollars", 15.0))
    }

    @Test
    fun `a transfer into an investment account still due is planned, a loan's payment still due isn't a bill`() =
        runTest {
            // given
            due.clear()
            due += transfer(day = 25, from = MainBank, to = Broker, amount = 100.0, paid = false)
            due += expense(day = 26, amount = 200.0, title = "Loan's instalment", loan = true, paid = false)
            due += income(day = 27, amount = 50.0, title = "Refund", paid = false)

            // when
            val split = split()

            // then
            split.investments.planned shouldBe 100.0
            split.bills.due shouldBe emptyList()
        }

    @Test
    fun `a planned transfer into investments, once paid by card, counts once, by the day it was made`() = runTest {
        // given: 100 planned to the broker on the 25th, by a card that charges it on December 15th
        val planned = transfer(day = 25, from = MainBank, to = Broker, amount = 100.0, paid = false).by(Visa)
        due += planned
        val whilePlanned = split()

        // when: paid on the 25th
        due -= planned
        paid += transfer(day = 15, month = 12, from = MainBank, to = Broker, amount = 100.0, made = at(25))
        val november = split()
        val december = split(range = December)

        // then
        whilePlanned.investments.moved shouldBe 300.0
        whilePlanned.investments.planned shouldBe 100.0
        november.investments.moved shouldBe 400.0
        november.investments.planned shouldBe 0.0
        december.investments.moved shouldBe 0.0
        december.investments.planned shouldBe 0.0
    }

    @Test
    fun `a planned bill, once paid, counts once in the bills`() = runTest {
        // given: the electricity, due on the 22nd
        val electricity = due.first { it.title?.value == "Electricity" }

        // when: paid on the 23rd
        due -= electricity
        paid += expense(day = 23, amount = 60.0, title = "Electricity", category = Utilities, recurring = true)
        val split = split()

        // then: the 465 paid before and the 60
        split.bills.paid shouldBe (525.0 plusOrMinus Cent)
        split.bills.due shouldBe listOf(DueBill(LocalDate.of(2026, 11, 20), "Gym", "Main Bank", 35.0))
    }

    @Test
    fun `a transfer is never spending, nor income`() = runTest {
        // given: only transfers, paid and planned, into and out of the accounts in the balance
        fromIncome = true
        paid.clear()
        paid += transfer(day = 3, from = SavingsBox, to = MainBank, amount = 500.0)
        paid += transfer(day = 4, from = MainBank, to = SavingsBox, amount = 200.0)
        paid += transfer(day = 5, from = MainBank, to = Card, amount = 50.0)
        due.clear()
        due += transfer(day = 20, from = SavingsBox, to = MainBank, amount = 300.0, paid = false)
        due += transfer(day = 21, from = MainBank, to = Card, amount = 40.0, paid = false)

        // when
        val split = split()

        // then
        split.salary shouldBe 0.0
        split.spent shouldBe 0.0
        split.whereItWent shouldBe emptyList()
        split.bills.paid shouldBe 0.0
        split.bills.due shouldBe emptyList()
    }

    @Test
    fun `left out of the statistics, spending, bills, incomes and moves to and from investments count for nothing`() =
        runTest {
            // given: the salary taken from the month's income, and the split without them
            fromIncome = true
            val without = split()
            paid += expense(day = 9, amount = 10_000.0, category = Leisure).leftOut()
            paid += expense(day = 9, amount = 100.0, title = "Insurance", category = Utilities, recurring = true)
                .leftOut()
            due += expense(day = 25, amount = 50.0, title = "Water", recurring = true, paid = false).leftOut()
            paid += income(day = 4, amount = 10_000.0, title = "Refund").leftOut()
            due += income(day = 26, amount = 300.0, title = "Bonus", paid = false).leftOut()
            paid += transfer(day = 6, from = MainBank, to = Broker, amount = 1_000.0).leftOut()
            paid += transfer(day = 8, from = Broker, to = MainBank, amount = 100.0).leftOut()
            due += transfer(day = 27, from = MainBank, to = Broker, amount = 200.0, paid = false).leftOut()

            // when
            val split = split()

            // then: the same split, the salary too, and what was left out of it
            split.copy(leftOut = LeftOut()) shouldBe without
            split.salary shouldBe without.salary
            split.leftOut shouldBe
                LeftOut(spending = 10_000.0, bills = 150.0, income = 10_300.0, invested = 1_200.0, withdrawn = 100.0)
        }

    @Test
    fun `what's spent by choice and the bills left out are what each would gain counted again`() = runTest {
        // given: a purchase by choice, one charged later, a bill paid and one due, a purchase still
        // due, a loan's money, and one out of an account outside the balance, all left out
        val (counted, split) = countedAndLeftOut(
            expense(day = 9, amount = 10_000.0, category = Leisure),
            expense(day = 28, amount = 40.0, category = Groceries, account = Card, boughtOn = 13),
            expense(day = 9, amount = 100.0, title = "Insurance", category = Utilities, recurring = true),
            expense(day = 25, amount = 50.0, title = "Water", recurring = true, paid = false),
            expense(day = 26, amount = 30.0, title = "Shoes", paid = false),
            expense(day = 10, amount = 700.0, title = "Loan paid back", loan = true),
            expense(day = 11, amount = 90.0, category = Leisure, account = SavingsBox),
        )

        // then
        split.leftOut.spending shouldBe (counted.spent - split.spent plusOrMinus Cent)
        split.leftOut.spending shouldBe (10_040.0 plusOrMinus Cent)
        split.leftOut.bills shouldBe (counted.bills.total - split.bills.total plusOrMinus Cent)
        split.leftOut.bills shouldBe (180.0 plusOrMinus Cent)
    }

    @Test
    fun `the income left out is what the month's income would gain counted again`() = runTest {
        // given: the salary taken from the month's income; received, planned and a loan's, left out
        fromIncome = true
        val (counted, split) = countedAndLeftOut(
            income(day = 4, amount = 10_000.0, title = "Refund"),
            income(day = 26, amount = 300.0, title = "Bonus", paid = false),
            income(day = 6, amount = 900.0, title = "Loan", loan = true),
        )

        // then
        split.leftOut.income shouldBe (counted.income - split.income plusOrMinus Cent)
        split.leftOut.income shouldBe (counted.salary - split.salary plusOrMinus Cent)
        split.leftOut.income shouldBe (10_300.0 plusOrMinus Cent)
    }

    @Test
    fun `what was moved to investments and left out is what they'd gain counted again`() = runTest {
        // given: moved to the broker and planned to it, and moved between accounts, left out
        val (counted, split) = countedAndLeftOut(
            transfer(day = 6, from = MainBank, to = Broker, amount = 1_000.0),
            transfer(day = 27, from = MainBank, to = Broker, amount = 200.0, paid = false),
            transfer(day = 7, from = MainBank, to = Card, amount = 50.0),
        )

        // then
        split.leftOut.invested shouldBe (counted.investments.total - split.investments.total plusOrMinus Cent)
        split.leftOut.invested shouldBe (1_200.0 plusOrMinus Cent)
        split.leftOut.withdrawn shouldBe 0.0
    }

    @Test
    fun `what was taken out of investments and left out is what they'd lose counted again`() = runTest {
        // given: of the 300 moved to the broker, 100 taken back out, left out
        val (counted, split) = countedAndLeftOut(transfer(day = 8, from = Broker, to = MainBank, amount = 100.0))

        // then: nothing moved to them is said, and what they'd lose is
        split.leftOut.invested shouldBe 0.0
        split.leftOut.withdrawn shouldBe (split.investments.total - counted.investments.total plusOrMinus Cent)
        split.leftOut.withdrawn shouldBe (100.0 plusOrMinus Cent)
    }

    // The month's split with [transactions] among its own, counted, and with them left out of the
    // statistics: the paid ones among the paid, the others among those due.
    private suspend fun countedAndLeftOut(vararg transactions: Transaction): Pair<MonthSplit, MonthSplit> {
        val (ownPaid, ownDue) = paid.toList() to due.toList()
        fun with(added: List<Transaction>) {
            paid.clear()
            paid += ownPaid + added.filter { it.settled }
            due.clear()
            due += ownDue + added.filterNot { it.settled }
        }
        with(transactions.toList())
        val counted = split()
        with(transactions.map { it.leftOut() })
        return counted to split()
    }

    private suspend fun splits(vararg parts: MonthPart) = useCase.splits(parts.toList(), paid)

    // The paid transactions in the [range], as Budgets reads them: by the day they're dated.
    private suspend fun split(range: ClosedTimeRange = November) =
        useCase.split(range, paid = paid.filter { it.time in range.from..range.to })

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val November = ClosedTimeRange(
            from = Instant.parse("2026-11-01T00:00:00Z"),
            to = Instant.parse("2026-11-30T23:59:59.999Z"),
        )
        val December = ClosedTimeRange(
            from = Instant.parse("2026-12-01T00:00:00Z"),
            to = Instant.parse("2026-12-31T23:59:59.999Z"),
        )

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        // Its statement closes with the month, and it charges on the 15th of the next.
        val Visa = CreditCard(
            id = CreditCardId(UUID(4L, 1L)),
            account = MainBank.id,
            name = NotBlankTrimmedString.unsafe("Visa"),
            chargeDay = 15,
            statementClosingDay = null,
            creditLimit = null,
        )

        fun Transaction.leftOut(): Transaction = copy(metadata = metadata.copy(leftOut = true))

        fun Transaction.by(card: CreditCard): Transaction = copy(metadata = metadata.copy(creditCard = card.id))

        fun at(day: Int, month: Int = 11): Instant = LocalDateTime.of(2026, month, day, 9, 0).toInstant(ZoneOffset.UTC)

        fun expense(
            day: Int,
            amount: Double,
            title: String? = null,
            category: Category? = null,
            account: Account = MainBank,
            recurring: Boolean = false,
            loan: Boolean = false,
            paid: Boolean = true,
            month: Int = 11,
            // The day of November it was bought by card, when it's dated the day it's charged.
            boughtOn: Int? = null,
        ) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = title?.let(NotBlankTrimmedString::unsafe),
            description = null,
            category = category?.id,
            time = at(day, month),
            settled = paid,
            metadata = Metadata.copy(
                recurringRuleId = if (recurring) UUID(8L, 8L) else null,
                loanId = if (loan) UUID(7L, 7L) else null,
                purchaseDateTime = boughtOn?.let { at(it) },
            ),
            value = PositiveValue(PositiveDouble.unsafe(amount), account.asset),
            account = account.id,
        )

        fun income(
            day: Int,
            amount: Double,
            title: String,
            paid: Boolean = true,
            loan: Boolean = false,
            month: Int = 11,
            // When it was due, when it was planned and then marked received.
            paidFor: Instant? = null,
        ) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe(title),
            description = null,
            category = null,
            time = at(day, month),
            settled = paid,
            metadata = Metadata.copy(loanId = if (loan) UUID(7L, 7L) else null, paidForDateTime = paidFor),
            value = PositiveValue(PositiveDouble.unsafe(amount), Eur),
            account = MainBank.id,
        )

        fun transfer(
            day: Int,
            from: Account,
            to: Account,
            amount: Double,
            received: Double = amount,
            paid: Boolean = true,
            month: Int = 11,
            // When it was made by card, when it's dated the day the card charges it.
            made: Instant? = null,
        ): Transaction = Transfer(
            id = TransactionId(UUID.randomUUID()),
            title = null,
            description = null,
            category = null,
            time = at(day, month),
            settled = paid,
            metadata = Metadata.copy(purchaseDateTime = made),
            fromAccount = from.id,
            fromValue = PositiveValue(PositiveDouble.unsafe(amount), from.asset),
            toAccount = to.id,
            toValue = PositiveValue(PositiveDouble.unsafe(received), to.asset),
        )
    }
}
