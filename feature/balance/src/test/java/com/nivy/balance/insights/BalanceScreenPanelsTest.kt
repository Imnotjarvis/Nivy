package com.nivy.balance.insights

import arrow.core.None
import com.nivy.balance.detail.LikelyLowest
import com.nivy.balance.usecase.MonthDetailUseCase
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.Theme
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.insights.PanelFiller
import com.nivy.data.insights.PanelKind
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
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
import com.nivy.domain.usecase.split.MonthSplitUseCase
import com.nivy.domain.usecase.wallet.WalletBalanceUseCase
import com.nivy.wallet.domain.pure.forecast.Band
import com.nivy.wallet.ui.insights.PanelInput
import com.nivy.wallet.ui.insights.PanelsAsked
import com.nivy.wallet.ui.insights.ReadyPanel
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.doubles.plusOrMinus
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.junit.Test
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.util.UUID

/**
 * The panels Balance lends Insights' answers, asked for on November 9th, 2026, or on the 1st: which are
 * ready, and of which month each is, worked out by the page's own use case over a few months'
 * transactions, tracked since September 3rd.
 */
class BalanceScreenPanelsTest {
    private val transactions = mutableListOf(
        // September: 120 euros spent.
        income(month = 9, day = 3, amount = 2_000.0),
        expense(month = 9, day = 10, amount = 100.0),
        expense(month = 9, day = 28, amount = 20.0),
        // October: 240.
        income(month = 10, day = 2, amount = 2_000.0),
        expense(month = 10, day = 5, amount = 200.0),
        expense(month = 10, day = 31, amount = 40.0),
        // November, to its 9th: 150.30.
        income(month = 11, day = 3, amount = 2_000.0),
        expense(month = 11, day = 5, amount = 130.30),
        expense(month = 11, day = 9, amount = 20.0),
        // Planned.
        expense(month = 11, day = 10, amount = 35.0, paid = false),
        expense(month = 11, day = 25, amount = 550.0, paid = false),
    )
    private val accounts = mutableListOf(Bank)

    private val transactionRepository = mockk<TransactionRepository> {
        coEvery { findAllBetween(any(), any()) } answers { between(settled = true, firstArg(), secondArg()) }
        coEvery { findAllDueToBetween(any(), any()) } answers { between(settled = false, firstArg(), secondArg()) }
        coEvery { findFirstPaidTime() } answers { transactions.filter { it.settled }.minOfOrNull { it.time } }
        coEvery { findAllTransfersMadeBetween(any(), any()) } returns emptyList()
        coEvery { findAllIncomesPaidForBetween(any(), any()) } answers {
            between(settled = true, firstArg(), secondArg()).filterIsInstance<Income>()
        }
    }

    // What was paid by then, into and out of the accounts in the balance.
    private val walletBalanceUseCase = mockk<WalletBalanceUseCase> {
        coEvery { balances(any(), any()) } answers {
            val paid = transactions.filter { accounts.isNotEmpty() && it.settled }
            secondArg<List<Instant>>().map { to ->
                paid.filter { it.time <= to }.sumOf { if (it is Income) it.value.amount.value else -it.spent() }
            }
        }
    }

    private val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), any()) } returns None
    }

    private val appPreferences = mockk<AppPreferences> {
        coEvery { salary() } returns 0.0
        coEvery { setAsideShare() } returns null
        coEvery { salaryFromIncome() } returns false
        coEvery { settings() } returns
            AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0)
    }

    private val countedDueUseCase = CountedDueUseCase(
        transactionRepository = transactionRepository,
        creditCardChargeUseCase = CreditCardChargeUseCase(
            creditCardRepository = mockk<CreditCardRepository> { coEvery { findAll() } returns emptyList() },
            timeConverter = TestTimeConverter(),
        ),
    )

    private val panels = panels(today = november(9))

    // The panels as asked for at noon [today].
    private fun panels(today: LocalDate): BalanceScreenPanels {
        val time = FixedTimeProvider(today.atTime(12, 0))
        val split = MonthSplitUseCase(
            transactionRepository = transactionRepository,
            countedDueUseCase = countedDueUseCase,
            exchangeUseCase = exchangeUseCase,
            appPreferences = appPreferences,
            timeProvider = time,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        )
        return BalanceScreenPanels(
            monthDetailUseCase = MonthDetailUseCase(
                transactionRepository = transactionRepository,
                countedDueUseCase = countedDueUseCase,
                accountRepository = mockk<AccountRepository> { coEvery { findAll() } answers { accounts.toList() } },
                categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
                budgetRepository = mockk<BudgetRepository> { coEvery { findAll() } returns emptyList() },
                walletBalanceUseCase = walletBalanceUseCase,
                accountBalanceUseCase = mockk<AccountBalanceUseCase> {
                    coEvery { balance(any(), any()) } answers { AccountBalanceDetails(firstArg(), BigDecimal.TEN) }
                },
                monthSplitUseCase = split,
                carriedOverUseCase = mockk<CarriedOverUseCase>(),
                exchangeUseCase = exchangeUseCase,
                timeProvider = time,
                timeConverter = TestTimeConverter(),
                dispatchers = TestDispatchersProvider,
            ),
            transactionRepository = transactionRepository,
            timeProvider = time,
            timeConverter = TestTimeConverter(),
        )
    }

    @Test
    fun `it lends a month's balance, its days' spending and its pace, each filled by Nivy`() {
        panels.panels.map { it.kind } shouldBe Lent
        panels.panels.forEach { it.kind.filledBy shouldBe PanelFiller.Nivy }
    }

    @Test
    fun `without a month named, each is of the one the last day asked is in, worked out once`() = runTest {
        // when: the last three months to today
        val ready = panels.ready(asked(LocalDate.of(2026, 9, 1), november(9)))
        val balance = ready.balance().shouldNotBeNull()
        val spent = ready.spent().shouldNotBeNull()
        val pace = ready.pace().shouldNotBeNull()

        // then
        ready.map { it.kind } shouldBe Lent
        balance.firstDay shouldBe november(1)
        balance.today shouldBe november(9)
        // 1,880 euros at September's end, 3,640 at October's; 150.30 spent of November's 2,000, and 585 to go.
        balance.balances[8] shouldBe (5_489.70 plusOrMinus Cent)
        balance.balances.last() shouldBe (4_904.70 plusOrMinus Cent)
        balance.forecast.shouldNotBeNull().size shouldBe 22
        spent.firstDay shouldBe november(1)
        spent.spent[4] shouldBe (130.30 plusOrMinus Cent)
        spent.average shouldBe (16.70 plusOrMinus Cent)
        // On the 10th and the 25th.
        spent.planned shouldBe listOf(9, 24)
        pace.current.last() shouldBe (150.30 plusOrMinus Cent)
        pace.previous[8] shouldBe (200.0 plusOrMinus Cent)
        pace.comparedTo shouldBe october(9)
        coVerify(exactly = 1) { transactionRepository.findAllBetween(any(), any()) }
    }

    @Test
    fun `with months starting on the 25th, today's is October's, to November 24th`() = runTest {
        // when
        val ready = panels.ready(asked(october(25), november(9), startDayOfMonth = 25))
        val balance = ready.balance().shouldNotBeNull()
        val spent = ready.spent().shouldNotBeNull()
        val pace = ready.pace().shouldNotBeNull()

        // then
        balance.firstDay shouldBe october(25)
        balance.balances.size shouldBe 31
        balance.balances[15] shouldBe (5_489.70 plusOrMinus Cent)
        // October 31st, November 5th and November 9th, over 16 days.
        spent.spent[6] shouldBe (40.0 plusOrMinus Cent)
        spent.spent[11] shouldBe (130.30 plusOrMinus Cent)
        spent.spent[15] shouldBe (20.0 plusOrMinus Cent)
        spent.average shouldBe (190.30 / 16 plusOrMinus Cent)
        // Against the 220 from September 25th to October 24th, all spent by its 16th day.
        pace.firstDay shouldBe october(25)
        pace.current.last() shouldBe (190.30 plusOrMinus Cent)
        pace.previous.size shouldBe 30
        pace.previous.last() shouldBe (220.0 plusOrMinus Cent)
        pace.comparedTo shouldBe october(10)
    }

    @Test
    fun `a month the answer names is worked out on its own, October over and against all of September`() = runTest {
        // when: only this month asked
        val ready = panels.ready(asked(november(1), november(9)))
        val balance = ready.balance(October).shouldNotBeNull()
        val spent = ready.spent(October).shouldNotBeNull()
        val pace = ready.pace(October).shouldNotBeNull()

        // then: its lowest before the salary came in on the 2nd
        balance.firstDay shouldBe october(1)
        balance.today.shouldBeNull()
        balance.balances.last() shouldBe (3_640.0 plusOrMinus Cent)
        balance.lowest shouldBe LowestPoint(october(1), 1_880.0)
        spent.today.shouldBeNull()
        spent.average shouldBe (240.0 / 31 plusOrMinus Cent)
        // 240 euros in 31 days, 120 more than by September 30th.
        pace.current.size shouldBe 31
        pace.current.last() shouldBe (240.0 plusOrMinus Cent)
        pace.previous.size shouldBe 30
        pace.previous.last() shouldBe (120.0 plusOrMinus Cent)
        pace.comparedTo shouldBe LocalDate.of(2026, 9, 30)
        pace.forecast.shouldBeNull()
    }

    @Test
    fun `a month after today's, or before anything was tracked, has nothing to show`() = runTest {
        // when
        val ready = panels.ready(asked(november(1), november(9)))

        // then
        listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 8), YearMonth.of(2025, 11)).forEach { month ->
            ready.forEach { it.data(PanelInput(month = month)).shouldBeNull() }
        }
    }

    @Test
    fun `the first month tracked has a balance and its days, its lowest since then, but no month to set it against`() =
        runTest {
            // when
            val ready = panels.ready(asked(november(1), november(9)))
            val balance = ready.balance(September).shouldNotBeNull()

            // then: nothing written down before the 3rd
            balance.balances.take(2) shouldBe listOf(0.0, 0.0)
            balance.lowest shouldBe LowestPoint(LocalDate.of(2026, 9, 28), 1_880.0)
            ready.spent(September).shouldNotBeNull()
            ready.pace(September).shouldBeNull()

            // given nothing before November
            transactions.removeAll { it.time < november(1).at() }

            // then
            panels.ready(asked(november(1), november(9))).map { it.kind } shouldBe
                listOf(PanelKind.MonthBalance, PanelKind.DailyBars)
        }

    @Test
    fun `on a month's first day with nothing spent, what it has nothing of is ready for the month before`() = runTest {
        // given November 1st, and the last 30 days asked
        transactions.removeAll { it.time > november(1).at() && it.settled }
        val ready = panels(today = november(1)).ready(asked(october(3), november(1)))

        // then: the balance is November's, and the others wait for the answer to name October
        ready.map { it.kind } shouldBe Lent
        ready.balance().shouldNotBeNull().firstDay shouldBe november(1)
        ready.spent().shouldBeNull()
        ready.pace().shouldBeNull()
        ready.spent(October).shouldNotBeNull().firstDay shouldBe october(1)
        ready.pace(October).shouldNotBeNull().current.last() shouldBe (240.0 plusOrMinus Cent)
    }

    @Test
    fun `on a month's first day with only that month asked, what it has nothing of isn't ready`() = runTest {
        // given
        transactions.removeAll { it.time > november(1).at() && it.settled }

        // when
        val ready = panels(today = november(1)).ready(asked(november(1), november(1)))

        // then
        ready.map { it.kind } shouldBe listOf(PanelKind.MonthBalance)
    }

    @Test
    fun `nothing is ready without transactions, nor without an account in the balance`() = runTest {
        // given
        accounts.clear()

        // then
        panels.ready(asked(october(1), november(9))).shouldBeEmpty()

        // given
        accounts += Bank
        transactions.clear()

        // then
        panels.ready(asked(october(1), november(9))).shouldBeEmpty()
    }

    @Test
    fun `what an answer keeps of each panel draws, of a month running or over`() = runTest {
        // when
        val ready = panels.ready(asked(november(1), november(9)))

        // then
        listOf(PanelInput(), PanelInput(month = October)).forEach { input ->
            ready.forEach { panel ->
                val kept = panel.data(input).shouldNotBeNull()
                panels.panels.first { it.kind == panel.kind }.drawing(kept).shouldNotBeNull()
            }
        }
    }

    @Test
    fun `a month's balance is kept as this, and so a kept answer still draws`() {
        // given
        val shown = MonthBalanceShown(
            currency = "EUR",
            firstDay = november(1),
            balances = listOf(6_790.1, 8_407.8, 7_421.01),
            today = november(2),
            forecast = listOf(Band(8_407.8, 8_407.8, 8_407.8), Band(6_710.0, 6_950.0, 7_120.5)),
            likelyLowest = LikelyLowest(november(3), likely = 6_950.0, low = 6_710.0),
            lowest = LowestPoint(november(1), 6_790.1),
        )
        val kept = buildJsonObject {
            put("currency", "EUR")
            put("firstDay", "2026-11-01")
            putJsonArray("balances") {
                add(6_790.1)
                add(8_407.8)
                add(7_421.01)
            }
            put("today", "2026-11-02")
            putJsonArray("forecast") {
                addJsonObject {
                    put("low", 8_407.8)
                    put("likely", 8_407.8)
                    put("high", 8_407.8)
                }
                addJsonObject {
                    put("low", 6_710.0)
                    put("likely", 6_950.0)
                    put("high", 7_120.5)
                }
            }
            putJsonObject("likelyLowest") {
                put("day", "2026-11-03")
                put("likely", 6_950.0)
                put("low", 6_710.0)
            }
            putJsonObject("lowest") {
                put("day", "2026-11-01")
                put("amount", 6_790.1)
            }
        }

        // then
        Json.encodeToJsonElement(MonthBalanceShown.serializer(), shown) shouldBe kept
        panels.panels.first { it.kind == PanelKind.MonthBalance }.drawing(kept).shouldNotBeNull()
    }

    private fun between(settled: Boolean, from: Instant, to: Instant): List<Transaction> =
        transactions.filter { it.settled == settled && it.time in from..to }

    private suspend fun List<ReadyPanel>.balance(month: YearMonth? = null): MonthBalanceShown? =
        shown(PanelKind.MonthBalance, MonthBalanceShown.serializer(), month)

    private suspend fun List<ReadyPanel>.spent(month: YearMonth? = null): DailyBarsShown? =
        shown(PanelKind.DailyBars, DailyBarsShown.serializer(), month)

    private suspend fun List<ReadyPanel>.pace(month: YearMonth? = null): PaceShown? =
        shown(PanelKind.Pace, PaceShown.serializer(), month)

    // What the answer keeps of the ready panel of a [kind], of the [month] it names, read back.
    private suspend fun <T> List<ReadyPanel>.shown(kind: PanelKind, serializer: KSerializer<T>, month: YearMonth?): T? =
        first { it.kind == kind }.data(PanelInput(month = month))?.let { Json.decodeFromJsonElement(serializer, it) }

    private companion object {
        const val Cent = 0.01
        val Lent = listOf(PanelKind.MonthBalance, PanelKind.DailyBars, PanelKind.Pace)
        val September: YearMonth = YearMonth.of(2026, 9)
        val October: YearMonth = YearMonth.of(2026, 10)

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
        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

        fun november(day: Int): LocalDate = LocalDate.of(2026, 11, day)

        fun october(day: Int): LocalDate = LocalDate.of(2026, 10, day)

        fun asked(first: LocalDate, last: LocalDate, startDayOfMonth: Int = 1) =
            PanelsAsked(days = first..last, startDayOfMonth = startDayOfMonth, currency = "EUR")

        // Nine in the morning of this day.
        fun LocalDate.at(): Instant = atTime(9, 0).toInstant(ZoneOffset.UTC)

        fun Transaction.spent(): Double = (this as Expense).value.amount.value

        fun income(month: Int, day: Int, amount: Double) = Income(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Salary"),
            description = null,
            category = null,
            time = LocalDate.of(2026, month, day).at(),
            settled = true,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
            account = Bank.id,
        )

        fun expense(month: Int, day: Int, amount: Double, paid: Boolean = true) = Expense(
            id = TransactionId(UUID.randomUUID()),
            title = NotBlankTrimmedString.unsafe("Groceries"),
            description = null,
            category = null,
            time = LocalDate.of(2026, month, day).at(),
            settled = paid,
            metadata = Metadata,
            value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.EUR),
            account = Bank.id,
        )
    }
}
