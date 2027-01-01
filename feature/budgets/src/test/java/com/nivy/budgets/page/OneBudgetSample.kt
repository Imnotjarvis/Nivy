package com.nivy.budgets.page

import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.runtime.Composable
import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.budgets.range.BudgetRangeUseCase
import com.nivy.data.model.Account
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.Category
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.TransactionRepository
import com.nivy.design.system.colors.Palette
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.wallet.NivyPreview
import com.nivy.wallet.data.model.FromToTimeRange
import com.nivy.wallet.data.model.Month
import com.nivy.wallet.data.model.TimePeriod
import com.nivy.wallet.ui.component.Breakdown
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewCategory
import com.nivy.wallet.ui.previewTransaction
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.runBlocking
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneOffset
import java.util.UUID

// A budget's page as its own use case makes it, of the transactions a test gives: a food budget of
// 400.00 EUR a month over groceries and eating out, from June 2026 on, seen on November 12.

internal val Eur = AssetCode.unsafe("EUR")
internal val Usd = AssetCode.unsafe("USD")

/** November 12, 2026, noon, in UTC. */
internal val November12 = FixedTimeProvider(LocalDateTime.of(2026, 11, 12, 12, 0))

internal val Groceries = previewCategory("Groceries", Palette.Green, "groceries")
internal val EatingOut = previewCategory("Eating out", Palette.Orange, "fooddrink")
internal val Rent = previewCategory("Rent", Palette.Blue, "house")

internal val Card = previewAccount("Card", Palette.Blue3, currency = "EUR")
internal val Cash = previewAccount("Cash", Palette.Green2, currency = "EUR")
internal val Dollars = previewAccount("Dollars", Palette.Orange, currency = "USD")

/** The food budget: [amount] a month, over groceries and eating out from any account. */
internal fun foodBudget(amount: Double = 400.0, name: String = "Food") = Budget(
    id = BudgetId(UUID.nameUUIDFromBytes("Food".toByteArray())),
    name = NotBlankTrimmedString.unsafe(name),
    amount = PositiveDouble.unsafe(amount),
    categories = listOf(Groceries.id, EatingOut.id),
    accounts = emptyList(),
    orderNum = 0.0,
)

/** An expense at half past six in the evening of [date], its id from its [title] and its day. */
internal fun spent(
    date: String,
    amount: Double,
    category: Category? = Groceries,
    title: String = "Supermarket",
    account: Account = Card,
    leftOut: Boolean = false,
): Transaction = previewTransaction(
    type = TransactionType.EXPENSE,
    account = account,
    amount = amount,
    time = LocalDate.parse(date).atTime(18, 30).toInstant(ZoneOffset.UTC),
    title = title,
    category = category?.id,
    id = UUID.nameUUIDFromBytes("$date $title".toByteArray()),
    leftOut = leftOut,
)

/** What food took from June on, over its 400.00 EUR in August alone. */
internal val EarlierFood = listOf(
    spent("2026-06-10", 362.0),
    spent("2026-07-08", 388.5),
    spent("2026-08-14", 431.2),
    spent("2026-09-09", 374.0),
    spent("2026-10-16", 355.6),
)

/** The months from June on, with November's 318.40 EUR up to the 12th. */
internal val Food = EarlierFood + listOf(
    spent("2026-11-03", 66.0, EatingOut, "Sushi"),
    spent("2026-11-07", 150.2, Groceries, "Weekly shop"),
    spent("2026-11-12", 64.2, Groceries, "Supermarket"),
    spent("2026-11-12", 38.0, EatingOut, "Pizza night"),
)

/** The months from June on, with November's groceries paid from the card and its sushi in cash. */
internal val PaidFromTwo = EarlierFood + listOf(
    spent("2026-11-03", 66.0, EatingOut, "Sushi", account = Cash),
    spent("2026-11-07", 150.2, Groceries, "Weekly shop"),
)

/** The month [month] of 2026. */
internal fun month(month: Int) = TimePeriod(month = Month.fromMonthValue(month), year = 2026)

/** The dates from [from] to [to], both included. */
internal fun dates(from: String, to: String) = TimePeriod(
    fromToRange = FromToTimeRange(from = startOf(from), to = endOf(to)),
)

internal fun startOf(date: String): Instant = LocalDate.parse(date).atStartOfDay().toInstant(ZoneOffset.UTC)

internal fun endOf(date: String): Instant = LocalDate.parse(date).atTime(LocalTime.MAX).toInstant(ZoneOffset.UTC)

/** A database of these [transactions] alone. */
internal fun repositoryOf(transactions: () -> List<Transaction>) = mockk<TransactionRepository> {
    coEvery { findAllBetween(any(), any()) } answers {
        val (from, to) = firstArg<Instant>() to secondArg<Instant>()
        transactions().filter { it.time in from..to }
    }
    coEvery { findFirstPaidTime() } answers { transactions().minOfOrNull { it.time } }
}

/** The page's use case over [repository], on [today]. */
internal fun budgetPageUseCase(
    repository: TransactionRepository,
    today: FixedTimeProvider = November12,
): BudgetPageUseCase {
    // 1 USD = 0.5 EUR
    val exchangeUseCase = mockk<ExchangeUseCase> {
        coEvery { convert(any<PositiveValue>(), Eur) } answers {
            val value = firstArg<PositiveValue>()
            val rate = if (value.asset == Usd) 0.5 else 1.0
            Some(PositiveValue(PositiveDouble.unsafe(value.amount.value * rate), Eur))
        }
    }
    return BudgetPageUseCase(
        transactionRepository = repository,
        budgetRangeUseCase = BudgetRangeUseCase(
            transactionRepository = repository,
            currencyRepository = mockk(),
            monthSplitUseCase = mockk(),
            exchangeUseCase = exchangeUseCase,
            timeProvider = today,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        transactionsWithDateDividersUseCase = TransactionsWithDateDividersUseCase(
            exchangeUseCase = exchangeUseCase,
            tagRepository = mockk { coEvery { findByAssociatedId(any<List<AssociationId>>()) } returns emptyMap() },
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        exchangeUseCase = exchangeUseCase,
        timeProvider = today,
        timeConverter = TestTimeConverter(),
        dispatchers = TestDispatchersProvider,
    )
}

/** The page of [budget] on [period], once it's loaded. */
internal fun loadedPage(
    transactions: List<Transaction> = Food,
    period: TimePeriod = month(11),
    budget: Budget = foodBudget(),
    breakdown: Breakdown = Breakdown.Categories,
    categories: List<Category> = listOf(Groceries, EatingOut, Rent),
) = BudgetPageState(
    budget = budget,
    period = period,
    content = runBlocking {
        budgetPageUseCase(repositoryOf { transactions }).content(
            budget = budget,
            period = period,
            startDayOfMonth = 1,
            accounts = listOf(Card, Cash),
            categories = categories,
            baseCurrency = Eur,
        )
    },
    breakdown = breakdown,
)

/** [page] on November 12, 2026. */
@Composable
internal fun OnNovember12(dark: Boolean = false, page: @Composable BoxWithConstraintsScope.() -> Unit) {
    NivyPreview(if (dark) Theme.DARK else Theme.LIGHT, timeProvider = November12, content = page)
}
