package com.nivy.transactions.figure

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.model.Expense
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.AssociationId
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.TagRepository
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase.Companion.AdjustTitle
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.spending.FigureTransactions
import com.nivy.domain.usecase.spending.FigureTransactionsUseCase
import com.nivy.domain.usecase.transaction.TransactionsWithDateDividersUseCase
import com.nivy.ui.testing.runTest
import com.nivy.wallet.domain.data.TransactionHistoryDateDivider
import com.nivy.wallet.domain.data.TransactionHistoryEntry
import com.nivy.wallet.ui.previewTransaction
import com.nivy.wallet.utils.AmountKind
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** The page of a figure's transactions, over the month's expenses of the sample. */
class FigureViewModelTest {
    private val figure = FigureSample.Expenses.figure
    private var found = figure(laptop(1_240.0))

    private val viewModel = FigureViewModel(
        figureTransactionsUseCase = mockk<FigureTransactionsUseCase> {
            coEvery { transactions(figure, AssetCode.EUR) } answers { found }
        },
        transactionsWithDateDividersUseCase = TransactionsWithDateDividersUseCase(
            exchangeUseCase = mockk<ExchangeUseCase>(),
            tagRepository = mockk<TagRepository> {
                coEvery { findByAssociatedId(any<List<AssociationId>>()) } returns emptyMap()
            },
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
        ),
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        accountRepository = mockk<AccountRepository> { coEvery { findAll() } returns listOf(FigureSample.Bank) },
        categoryRepository = mockk<CategoryRepository> { coEvery { findAll() } returns emptyList() },
        features = mockk(relaxed = true),
    )

    @Test
    fun `until a figure is asked for, there's nothing to show`() {
        viewModel.runTest { content shouldBe null }
    }

    @Test
    fun `a figure's transactions come by day, with what they come to`() {
        viewModel.runTest(events = listOf(FigureEvent.Load(figure))) {
            content.shouldNotBeNull().run {
                total shouldBe 1_240.0
                count shouldBe 1
                baseData.baseCurrency shouldBe "EUR"
                history shouldContainExactly listOf(
                    TransactionHistoryDateDivider(LocalDate.of(2026, 3, 14), income = 0.0, expenses = 1_240.0),
                    TransactionHistoryEntry(found.paid.single()),
                )
            }
        }
    }

    @Test
    fun `what's still planned and the biggest come with those paid`() {
        // given the month's fixed costs, two of them still due
        val sample = checkNotNull(FigureSample.FixedState.content)
        found = figure(laptop(1_240.0)).copy(planned = sample.planned, biggest = sample.biggest)

        // then
        viewModel.runTest(events = listOf(FigureEvent.Load(figure))) {
            content.shouldNotBeNull().run {
                planned shouldBe sample.planned
                biggest shouldBe sample.biggest.shouldNotBeNull()
                count shouldBe 1 + sample.planned.size
            }
        }
    }

    @Test
    fun `the biggest hides by what it is, a balance's adjustment as more than money out`() {
        // given
        val adjusted = laptop(1_240.0, title = AdjustTitle)
        val sample = checkNotNull(checkNotNull(FigureSample.ExpensesState.content).biggest)
        fun kind(biggest: Transaction): AmountKind? {
            found = figure(laptop(35.0), biggest).copy(biggest = sample.copy(id = biggest.id))
            var kind: AmountKind? = null
            viewModel.runTest(events = listOf(FigureEvent.Load(figure))) { kind = content?.biggestKind }
            return kind
        }

        // then
        kind(biggest = laptop(1_240.0)) shouldBe AmountKind.Spending
        kind(biggest = adjusted) shouldBe AmountKind.Mixed
    }

    @Test
    fun `asked for again, as back from one of them, it's read as it is by then`() {
        viewModel.runTest(events = listOf(FigureEvent.Load(figure))) { content?.total shouldBe 1_240.0 }
        found = figure(laptop(1_190.0))
        viewModel.runTest(events = listOf(FigureEvent.Load(figure))) { content?.total shouldBe 1_190.0 }
    }

    private fun figure(vararg paid: Transaction) = FigureTransactions(
        paid = paid.toList(),
        planned = emptyList(),
        total = paid.sumOf { (it as Expense).value.amount.value },
        biggest = null,
    )

    private fun laptop(amount: Double, title: String = "Laptop") = previewTransaction(
        type = TransactionType.EXPENSE,
        account = FigureSample.Bank,
        amount = amount,
        time = Instant.parse("2026-03-14T16:00:00Z"),
        title = title,
    )
}
