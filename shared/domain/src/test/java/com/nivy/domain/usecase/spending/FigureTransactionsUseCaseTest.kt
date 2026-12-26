package com.nivy.domain.usecase.spending

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.model.Account
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCard
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.repository.CategoryRepository
import com.nivy.domain.usecase.HomeNumbers
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov1
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov3
import com.nivy.domain.usecase.HomeNumbers.Companion.Nov30
import com.nivy.domain.usecase.HomeNumbers.Companion.Oct20
import com.nivy.domain.usecase.HomeNumbers.Companion.Today
import com.nivy.domain.usecase.HomeNumbers.Companion.timeConverter
import com.nivy.wallet.domain.pure.data.ClosedTimeRange
import com.nivy.wallet.domain.pure.spending.Figure
import com.nivy.wallet.domain.pure.spending.FigureCategories
import com.nivy.wallet.domain.pure.spending.FigureKind
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/** The transactions a tapped figure lists, seen on November 15th. */
class FigureTransactionsUseCaseTest {
    private val home = HomeNumbers()
    private var startDay = 1

    private val useCase = FigureTransactionsUseCase(
        transactionRepository = home.transactions,
        countedDueUseCase = home.countedDue,
        accountRepository = home.accounts,
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns listOf(Food) },
        appPreferences = mockk<AppPreferences> { coEvery { startDayOfMonth() } answers { startDay } },
        exchangeUseCase = home.exchange,
        timeProvider = Today,
        timeConverter = timeConverter,
        dispatchers = TestDispatchersProvider,
    )

    @Test
    fun `a month's expenses are those paid in it from the accounts in the balance, none left out`() = runTest {
        // given
        val bank = home.account("Bank")
        val hidden = home.account("Savings box", included = false)
        val lunch = home.expense(bank, 12.0)
        val shoes = home.expense(bank, 80.0)
        home.income(bank, 1_650.0)
        home.expense(bank, 40.0, on = Oct20)
        home.expense(bank, 10_000.0, leftOut = true)
        home.expense(hidden, 99.0)
        home.transfer(bank, hidden, 300.0)
        home.planned(bank, TransactionType.EXPENSE, 60.0, due = Nov25)

        // when
        val found = useCase.transactions(Figure(FigureKind.Expenses, November), Eur)

        // then
        found.paid.map { it.id.value }.toSet() shouldBe setOf(lunch, shoes)
        found.planned shouldBe emptyList()
        found.count shouldBe 2
        found.total shouldBe 92.0
        found.biggest?.id?.value shouldBe shoes
    }

    @Test
    fun `one category's purchases, and those without one`() = runTest {
        // given
        val bank = home.account("Bank")
        val lunch = home.expense(bank, 12.0, category = Food.id.value)
        val shoes = home.expense(bank, 80.0)

        // when
        val food = useCase.transactions(purchasesIn(FigureCategories.Only(Food.id)), Eur)
        val without = useCase.transactions(purchasesIn(FigureCategories.Only(null)), Eur)
        val others = useCase.transactions(purchasesIn(FigureCategories.AllBut(setOf(Food.id))), Eur)

        // then
        food.paid.single().id.value shouldBe lunch
        food.biggest?.category shouldBe Food
        without.paid.single().id.value shouldBe shoes
        others.paid.single().id.value shouldBe shoes
    }

    @Test
    fun `another currency's amount counts at its rate, and one without a rate isn't there`() = runTest {
        // given a dollar worth half a euro, and no rate for the pound
        home.rate("USD", perEuro = 2.0)
        home.expense(home.account("Bank"), 10.0)
        val museum = home.expense(home.account("Travel", currency = "USD"), 50.0)
        home.expense(home.account("London", currency = "GBP"), 70.0)

        // when
        val found = useCase.transactions(Figure(FigureKind.Expenses, November), Eur)

        // then
        found.count shouldBe 2
        found.total shouldBe (35.0 plusOrMinus Cent)
        found.biggest?.id?.value shouldBe museum
        found.biggest?.amount shouldBe 25.0
    }

    @Test
    fun `what's dated after now isn't counted yet`() = runTest {
        // given
        val bank = home.account("Bank")
        home.expense(bank, 12.0)
        home.expense(bank, 80.0, on = Nov25)

        // then
        useCase.transactions(Figure(FigureKind.Expenses, November), Eur).total shouldBe 12.0
    }

    @Test
    fun `the fixed costs are the bills of the balance's accounts, paid and still due, soonest first`() = runTest {
        // given
        val bank = home.account("Bank")
        val rent = bill(bank, 550.0, on = Nov3)
        val electricity = bill(bank, 60.0, on = Nov25, paid = false)
        val phone = bill(bank, 25.0, on = Instant.parse("2026-11-20T09:00:00Z"), paid = false)
        val overdue = bill(bank, 15.0, on = Nov3, paid = false)
        bill(bank, 35.0, on = Instant.parse("2026-12-02T09:00:00Z"), paid = false)
        bill(home.account("Savings box", included = false), 200.0, on = Nov25, paid = false)
        home.expense(bank, 12.0)

        // when
        val found = useCase.transactions(Figure(FigureKind.Fixed, November), Eur)

        // then
        found.paid.map { it.id.value } shouldBe listOf(rent)
        found.planned.map { it.id?.value } shouldBe listOf(overdue, phone, electricity)
        found.count shouldBe 4
        found.total shouldBe 650.0
        found.biggest?.id?.value shouldBe rent

        // and the other kinds count only what's paid
        useCase.transactions(Figure(FigureKind.Purchases, November), Eur).total shouldBe 562.0
    }

    @Test
    fun `a bill due before the running month began isn't counted, wherever that month starts`() = runTest {
        // given months from the 10th
        startDay = 10
        val bank = home.account("Bank")
        bill(bank, 15.0, on = Nov3, paid = false)
        val phone = bill(bank, 25.0, on = Nov25, paid = false)

        // when
        val found = useCase.transactions(Figure(FigureKind.Fixed, ClosedTimeRange(Oct20, Nov30)), Eur)

        // then
        found.planned.map { it.id?.value } shouldBe listOf(phone)
    }

    @Test
    fun `a bill on a card is among those of the month the card charges it in, on its due day`() = runTest {
        // given: one due in October, charged on November 5th, and one due in November, charged in December
        val bank = home.account("Bank")
        val card = home.card(bank, chargeDay = 5)
        val october = bill(bank, 40.0, on = Oct20, paid = false, card = card)
        val november = bill(bank, 25.0, on = Nov25, paid = false, card = card)

        // when
        val found = useCase.transactions(Figure(FigureKind.Fixed, November), Eur)
        val next = useCase.transactions(Figure(FigureKind.Fixed, December), Eur)

        // then
        found.planned.map { it.id?.value to it.day } shouldBe listOf(october to LocalDate.of(2026, 10, 20))
        found.total shouldBe 40.0
        next.planned.map { it.id?.value to it.day } shouldBe listOf(november to LocalDate.of(2026, 11, 25))
    }

    @Test
    fun `a paid bill its card charges later in the month is among the fixed costs, not among the purchases`() =
        runTest {
            // given: October's, bought by card and charged on November 25th
            val bank = home.account("Bank")
            val rent = bill(bank, 550.0, on = Nov3)
            val phone = bill(bank, 40.0, on = Nov25, card = home.card(bank, chargeDay = 25))

            // when
            val found = useCase.transactions(Figure(FigureKind.Fixed, November), Eur)

            // then
            found.paid.map { it.id.value } shouldBe listOf(phone, rent)
            found.planned shouldBe emptyList()
            found.total shouldBe 590.0
            useCase.transactions(Figure(FigureKind.Purchases, November), Eur).total shouldBe 550.0
        }

    @Test
    fun `without any, there's no biggest and it comes to nothing`() = runTest {
        useCase.transactions(Figure(FigureKind.Income, November), Eur) shouldBe FigureTransactions(
            paid = emptyList(),
            planned = emptyList(),
            total = 0.0,
            biggest = null,
        )
    }

    private fun purchasesIn(categories: FigureCategories) = Figure(FigureKind.Purchases, November, categories)

    // A planned payment's expense: paid [on] a day, or due on it, to pay with [card].
    private suspend fun bill(
        account: Account,
        amount: Double,
        on: Instant,
        paid: Boolean = true,
        card: CreditCard? = null,
    ): UUID {
        val entity = TransactionEntity(
            accountId = account.id.value,
            type = TransactionType.EXPENSE,
            amount = amount,
            dateTime = on.takeIf { paid },
            dueDate = on.takeIf { !paid },
            recurringRuleId = UUID(8L, 8L),
            creditCardId = card?.id?.value,
        )
        home.transactionDao.save(entity)
        return entity.id
    }

    private companion object {
        const val Cent = 0.01
        val Eur = AssetCode.EUR
        val November = ClosedTimeRange(Nov1, Nov30)
        val December = ClosedTimeRange(
            from = Instant.parse("2026-12-01T00:00:00Z"),
            to = Instant.parse("2026-12-31T23:59:59Z"),
        )
        val Nov25: Instant = Instant.parse("2026-11-25T09:00:00Z")
        val Food = Category(
            id = CategoryId(UUID(9L, 1L)),
            name = NotBlankTrimmedString.unsafe("Food"),
            color = ColorInt(0),
            icon = null,
            orderNum = 0.0,
        )
    }
}
