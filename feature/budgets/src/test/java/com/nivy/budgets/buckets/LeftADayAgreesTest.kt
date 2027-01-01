package com.nivy.budgets.buckets

import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.BudgetScreenEvent
import com.nivy.budgets.BudgetScreenState
import com.nivy.budgets.BudgetViewModel
import com.nivy.budgets.BudgetsPeriod
import com.nivy.budgets.range.BudgetRangeUseCase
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
import com.nivy.data.repository.BudgetRepository
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.split.LeftADay
import com.nivy.domain.usecase.split.RunningMonthUseCase
import com.nivy.ui.testing.ComposeViewModelTest
import com.nivy.ui.testing.SplitNumbers
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import io.kotest.assertions.withClue
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

/**
 * Home and the Budget tab each say what's left a day. Neither can see the other, so what Home asks for
 * ([RunningMonthUseCase]) is put here beside what the tab's tile says, over the same months: a salary of
 * 1,000 a month, months before the running one that saved, went over a little or by more than it has
 * left, and months that start on the 1st or the 10th.
 */
class LeftADayAgreesTest : ComposeViewModelTest() {
    private var transactions = listOf<Transaction>()
    private var due = listOf<Transaction>()
    private val numbers = SplitNumbers(accounts = { listOf(Bank) }, cards = { listOf(Visa) }) { transactions + due }
        .apply { salary = 1_000.0 }
    private var fromIncome by numbers::fromIncome
    private var carrySince by numbers::carrySince
    private var startDay by numbers::startDay

    @Test
    fun `Home says the tile's number, whatever the months before carried over, on whichever day months start`() {
        // Bills on a card, the one due in October charged in November and November's in December.
        due = listOf(cardBill("2026-10-25", 100.0), cardBill("2026-11-18", 40.0))
        for (day in listOf(1, 10)) {
            for (since in listOf(null, September, October, November)) {
                for (spentInOctober in listOf(400.0, 1_150.0, 3_000.0)) {
                    // given
                    startDay = day
                    carrySince = since
                    transactions = listOf(
                        expense("2026-09-20", 900.0),
                        expense("2026-10-20", spentInOctober),
                        expense("2026-11-12", 250.0),
                    )

                    // when
                    val tab = tab()
                    val home = home()

                    // then
                    withClue("carrying over from $since, $spentInOctober spent in October, months from the $day") {
                        home.shouldNotBeNull().amount shouldBe (tile(tab).shouldNotBeNull() plusOrMinus Tiny)
                        home.lastDay shouldBe false
                    }
                }
            }
        }
    }

    @Test
    fun `a bill on a card takes from the month the card charges it in, before it's paid too, on the tab and at Home`() {
        // given: 100 due in October, charged on November 20th, and 40 due in November, charged in December
        transactions = listOf(expense("2026-11-12", 250.0))
        due = listOf(cardBill("2026-10-25", 100.0), cardBill("2026-11-18", 40.0))

        // then: 650 over the 15 days to come
        tile(tab()).shouldNotBeNull() shouldBe (650.0 / 15 plusOrMinus Tiny)
        home().shouldNotBeNull().amount shouldBe (650.0 / 15 plusOrMinus Tiny)
    }

    @Test
    fun `waiting for the month's income, neither says it`() {
        fromIncome = true
        transactions = listOf(expense("2026-10-20", 400.0), expense("2026-11-12", 250.0))

        tile(tab()).shouldBeNull()
        home().shouldBeNull()
    }

    @Test
    fun `on the month's last day the tile is gone, and Home says what the tab has left`() {
        // given
        val lastDay = FixedTimeProvider(LocalDateTime.of(2026, 11, 30, 12, 0))
        transactions = listOf(expense("2026-10-20", 400.0), expense("2026-11-12", 250.0))

        // when
        val tab = tab(lastDay)

        // then
        tile(tab).shouldBeNull()
        home(lastDay) shouldBe LeftADay(amount = tab.split.shouldNotBeNull().left, lastDay = true)
    }

    // The Budget tab as it opens, on the running month.
    private fun tab(today: FixedTimeProvider = Today): BudgetScreenState {
        val viewModel = BudgetViewModel(
            appPreferences = numbers.preferences,
            deleteWithUndo = mockk(),
            budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
            periodState = PeriodState(today),
            categoryRepository = numbers.categoryRepository,
            accountRepository = numbers.accountRepository,
            currencyRepository = numbers.currencyRepository,
            transactionRepository = numbers.transactionRepository,
            exchangeUseCase = numbers.exchange,
            timeProvider = today,
            timeConverter = TestTimeConverter(),
            userWrites = UserWrites(mockk(relaxed = true), SaveHaptics()),
            monthSplitUseCase = numbers.monthSplit(today),
            budgetRangeUseCase = BudgetRangeUseCase(
                transactionRepository = numbers.transactionRepository,
                currencyRepository = numbers.currencyRepository,
                monthSplitUseCase = numbers.monthSplit(today),
                exchangeUseCase = numbers.exchange,
                timeProvider = today,
                timeConverter = TestTimeConverter(),
                dispatchers = TestDispatchersProvider,
            ),
            carriedOverUseCase = numbers.carriedOver(today),
            budgetsPeriod = BudgetsPeriod(PeriodState(today), today),
        )
        var shown: BudgetScreenState? = null
        viewModel.runTest(listOf(BudgetScreenEvent.OnOpen), context = paparazzi.context) { shown = this }
        return checkNotNull(shown)
    }

    // What the "Left a day" tile says, as the tab picks it: null without the tile.
    private fun tile(tab: BudgetScreenState): Double? {
        val split = checkNotNull(tab.split)
        val carried = carryLines(split, tab.buckets.carrySince, tab.carried)?.let { carriedADay(split, it) }
        return if (carried != null) carried.aDay else tileFigures(split)?.perDay
    }

    private fun home(today: FixedTimeProvider = Today): LeftADay? =
        runBlocking { numbers.runningMonth(today).leftADay(startDay) }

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
