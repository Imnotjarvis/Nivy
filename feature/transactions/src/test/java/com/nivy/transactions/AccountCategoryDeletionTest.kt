package com.nivy.transactions

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.model.Account
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.BudgetId
import com.nivy.data.model.CategoryId
import com.nivy.data.model.CreditCardId
import com.nivy.data.model.Expense
import com.nivy.data.model.Income
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.TransactionId
import com.nivy.data.model.TransactionMetadata
import com.nivy.data.model.Transfer
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.AccountValueRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.CreditCardRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.QuickAddRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.UndoOffers
import com.nivy.domain.Undoable
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.navigation.Navigation
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.coVerifyOrder
import io.mockk.coVerifySequence
import io.mockk.confirmVerified
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test
import java.time.Instant
import java.util.UUID

class AccountCategoryDeletionTest {

    private val oldBank = account("Old bank", Eur)
    private val revolut = account("Revolut", Usd)
    private val cash = account("Cash", Usd)

    private var transactions = listOf<Transaction>()
    private val saved = mutableListOf<Transaction>()

    private val accountRepository = mockk<AccountRepository>(relaxUnitFun = true) {
        coEvery { findById(oldBank.id) } returns oldBank
    }
    private val categoryRepository = mockk<CategoryRepository>(relaxUnitFun = true)
    private val transactionRepository = mockk<TransactionRepository>(relaxUnitFun = true) {
        coEvery { findAll() } answers { transactions }
        coEvery { save(capture(saved)) } returns Unit
    }
    private val plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository>(relaxUnitFun = true)
    private val creditCardRepository = mockk<CreditCardRepository>(relaxUnitFun = true)
    private val accountValueRepository = mockk<AccountValueRepository>(relaxUnitFun = true)
    private val quickAddRepository = mockk<QuickAddRepository>(relaxUnitFun = true)

    // The budgets, as saving and deleting leave them.
    private var budgets = listOf<Budget>()
    private val budgetRepository = mockk<BudgetRepository> {
        coEvery { findAll() } answers { budgets }
        coEvery { save(any()) } answers {
            val saved = firstArg<Budget>()
            budgets = budgets.map { if (it.id == saved.id) saved else it }
        }
        coEvery { deleteById(any()) } answers {
            val deleted = firstArg<BudgetId>()
            budgets = budgets.filterNot { it.id == deleted }
        }
    }
    private val baseCurrencyAmounts = mockk<BaseCurrencyAmountsUseCase>(relaxUnitFun = true)
    private val dueTransactions = mockk<DueTransactionsUseCase>(relaxUnitFun = true)
    private val nav = mockk<Navigation>(relaxed = true)

    // The database transaction's block runs as it is; inTransaction says when.
    private var inTransaction = false
    private val transaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return try {
                block()
            } finally {
                inTransaction = false
            }
        }
    }

    private val dataObserver = mockk<DataObserver>(relaxUnitFun = true)
    private val undoOffers = UndoOffers(dataObserver)

    private val deletion = AccountCategoryDeletion(
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        transactionRepository = transactionRepository,
        plannedPaymentRuleRepository = plannedPaymentRuleRepository,
        creditCardRepository = creditCardRepository,
        accountValueRepository = accountValueRepository,
        quickAddRepository = quickAddRepository,
        budgetRepository = budgetRepository,
        baseCurrencyAmountsUseCase = baseCurrencyAmounts,
        dueTransactionsUseCase = dueTransactions,
        transaction = transaction,
        dataObserver = dataObserver,
        undoOffers = undoOffers,
        dispatchers = TestDispatchersProvider,
        nav = nav,
    )

    @Test
    fun `deleting an account deletes what's on it, then the account, and leaves its page`() = runTest {
        // when
        deletion.deleteAccount(oldBank.id.value)

        // then
        coVerifySequence {
            transactionRepository.findAll()
            accountRepository.findById(oldBank.id)
            // While the account is still there, to say which currency its loans are in.
            baseCurrencyAmounts.convertLoansIn(oldBank.id)
            // Before what's due goes, which tells the plans left that it's gone.
            plannedPaymentRuleRepository.deleteAllByAccountId(oldBank.id)
            dueTransactions.deleteForGood(emptyList())
            transactionRepository.deleteAllByAccountId(oldBank.id)
            creditCardRepository.deleteAllByAccountId(oldBank.id)
            accountValueRepository.deleteAllByAccountId(oldBank.id)
            quickAddRepository.deleteAllByAccountId(oldBank.id)
            accountRepository.deleteById(oldBank.id)
            nav.back()
        }
    }

    @Test
    fun `an account or a category deleted for good ends the Undo of what was deleted from it`() = runTest {
        // given
        undoOffers.offer(Undoable.Skipped(emptyList())) {}

        // when
        deletion.deleteAccount(oldBank.id.value)

        // then
        undoOffers.current.value shouldBe null

        // given
        undoOffers.offer(Undoable.Skipped(emptyList())) {}

        // when
        deletion.deleteCategory(UUID.randomUUID())

        // then
        undoOffers.current.value shouldBe null
    }

    @Test
    fun `deleting an account writes in one database transaction, and leaves its page once it's done`() = runTest {
        // given: a transfer to keep, a budget to change, and each write and the page's leaving noting
        // where it happens
        transactions = listOf(transfer(revolut, 60.0, oldBank, 50.0))
        budgets = listOf(budget("Trips", accounts = listOf(oldBank.id, revolut.id)))
        val events = mutableListOf<String>()
        fun note(event: String) {
            events += if (inTransaction) event else "$event, outside the transaction"
        }
        coEvery { transactionRepository.save(any()) } answers { note("transfer kept") }
        coEvery { baseCurrencyAmounts.convertLoansIn(any()) } answers { note("loans converted") }
        coEvery { transactionRepository.deleteAllByAccountId(any()) } answers { note("transactions deleted") }
        coEvery { plannedPaymentRuleRepository.deleteAllByAccountId(any()) } answers { note("plans deleted") }
        coEvery { dueTransactions.deleteForGood(any()) } answers { note("what's due of others deleted") }
        coEvery { creditCardRepository.deleteAllByAccountId(any()) } answers { note("cards deleted") }
        coEvery { accountValueRepository.deleteAllByAccountId(any()) } answers { note("values deleted") }
        coEvery { quickAddRepository.deleteAllByAccountId(any()) } answers { note("quick adds deleted") }
        coEvery { budgetRepository.save(any()) } answers { note("budget changed") }
        coEvery { accountRepository.deleteById(any()) } answers { note("account deleted") }
        coEvery { dataObserver.post(DataWriteEvent.AccountsChanged) } answers { note("accounts announced") }
        every { nav.back() } answers {
            note("page left")
            true
        }

        // when
        deletion.deleteAccount(oldBank.id.value)

        // then
        events shouldBe listOf(
            "transfer kept",
            "loans converted",
            "plans deleted",
            "what's due of others deleted",
            "transactions deleted",
            "cards deleted",
            "values deleted",
            "quick adds deleted",
            "budget changed",
            "account deleted",
            "accounts announced, outside the transaction",
            "page left, outside the transaction",
        )
    }

    @Test
    fun `its transfers with other accounts stay on them, as expenses and incomes noting the deleted account`() =
        runTest {
            // given
            val savings = transfer(revolut, 60.0, oldBank, 50.0, description = "Savings")
            val refill = transfer(oldBank, 20.0, revolut, 24.0)
            val unrelated = transfer(revolut, 10.0, cash, 10.0)
            transactions = listOf(savings, refill, unrelated)

            // when
            deletion.deleteAccount(oldBank.id.value)

            // then
            saved shouldBe listOf(
                Expense(
                    id = savings.id,
                    title = null,
                    description = NotBlankTrimmedString.unsafe("Savings\nTransfer to Old bank, a deleted account"),
                    category = null,
                    time = savings.time,
                    settled = true,
                    metadata = Metadata,
                    value = savings.fromValue,
                    account = revolut.id,
                ),
                Income(
                    id = refill.id,
                    title = null,
                    description = NotBlankTrimmedString.unsafe("Transfer from Old bank, a deleted account"),
                    category = null,
                    time = refill.time,
                    settled = true,
                    metadata = Metadata,
                    value = refill.toValue,
                    account = revolut.id,
                ),
            )
            coVerifyOrder {
                transactionRepository.save(any())
                transactionRepository.save(any())
                transactionRepository.deleteAllByAccountId(oldBank.id)
            }
        }

    @Test
    fun `a transfer paid with its card stays an income of the day it was made, not the day it's charged`() = runTest {
        // given: made on the 3rd, charged in December
        val made = transfer(oldBank, 20.0, revolut, 24.0)
        val card = CreditCardId(UUID.randomUUID())
        transactions = listOf(
            made.copy(
                time = Instant.parse("2026-12-15T10:00:00Z"),
                metadata = Metadata.copy(purchaseDateTime = made.time, chargeShift = 1, creditCard = card),
            )
        )

        // when
        deletion.deleteAccount(oldBank.id.value)

        // then
        val kept = saved.single()
        kept.shouldBeInstanceOf<Income>()
        kept.time shouldBe made.time
        kept.metadata shouldBe Metadata
    }

    @Test
    fun `a planned transfer to come with it goes, as its planned payment does`() = runTest {
        // given: a transfer from Revolut into the deleted account, planned and not paid yet
        val planned = transfer(revolut, 60.0, oldBank, 50.0).copy(settled = false)
        transactions = listOf(planned)

        // when
        deletion.deleteAccount(oldBank.id.value)

        // then: it's not kept on Revolut as an expense, nor left a transfer to nowhere
        saved shouldBe emptyList()
        coVerify { dueTransactions.deleteForGood(listOf(planned)) }
        coVerify { plannedPaymentRuleRepository.deleteAllByAccountId(oldBank.id) }
    }

    @Test
    fun `deleting an account that's already gone keeps no transfer`() = runTest {
        // given
        val gone = AccountId(UUID.randomUUID())
        coEvery { accountRepository.findById(gone) } returns null

        // when
        deletion.deleteAccount(gone.value)

        // then
        coVerify(exactly = 0) { transactionRepository.save(any()) }
        coVerify(exactly = 1) { accountRepository.deleteById(gone) }
    }

    @Test
    fun `deleting a category keeps its transactions, and leaves its page`() = runTest {
        // given
        val id = UUID.randomUUID()

        // when
        deletion.deleteCategory(id)

        // then
        coVerifyOrder {
            categoryRepository.deleteById(CategoryId(id))
            nav.back()
        }
        confirmVerified(transactionRepository)
    }

    @Test
    fun `a deleted category leaves its budgets, and a budget of it alone goes too`() = runTest {
        // given: without a category left, a budget would count all spending
        val pets = CategoryId(UUID.randomUUID())
        val gifts = CategoryId(UUID.randomUUID())
        val everything = budget("Everything")
        val food = budget("Food", categories = listOf(gifts))
        budgets = listOf(
            everything,
            budget("Pets", categories = listOf(pets)),
            budget("Extras", categories = listOf(gifts, pets), accounts = listOf(cash.id)),
            food,
        )

        // when
        val deletedToo = deletion.budgetsDeletedWith(category = pets)
        deletion.deleteCategory(pets.value)

        // then
        deletedToo.map { it.name.value } shouldBe listOf("Pets")
        budgets.map { it.name.value } shouldBe listOf("Everything", "Extras", "Food")
        budgets[1].categories shouldBe listOf(gifts)
        budgets[1].accounts shouldBe listOf(cash.id)
        coVerify(exactly = 0) { budgetRepository.save(everything) }
        coVerify(exactly = 0) { budgetRepository.save(food) }
    }

    @Test
    fun `a deleted account leaves its budgets, and a budget of it alone goes too`() = runTest {
        // given
        val food = CategoryId(UUID.randomUUID())
        budgets = listOf(
            budget("Old bank", categories = listOf(food), accounts = listOf(oldBank.id)),
            budget("Food", categories = listOf(food), accounts = listOf(oldBank.id, cash.id)),
        )

        // when
        val deletedToo = deletion.budgetsDeletedWith(account = oldBank.id)
        deletion.deleteAccount(oldBank.id.value)

        // then
        deletedToo.map { it.name.value } shouldBe listOf("Old bank")
        budgets.map { it.name.value } shouldBe listOf("Food")
        budgets.single().accounts shouldBe listOf(cash.id)
    }

    private fun budget(
        name: String,
        categories: List<CategoryId> = emptyList(),
        accounts: List<AccountId> = emptyList(),
    ) = Budget(
        id = BudgetId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        amount = PositiveDouble.unsafe(100.0),
        categories = categories,
        accounts = accounts,
        orderNum = 0.0,
    )

    private fun transfer(
        from: Account,
        sent: Double,
        to: Account,
        received: Double,
        description: String? = null,
    ) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = description?.let(NotBlankTrimmedString::unsafe),
        category = null,
        time = Instant.parse("2026-11-03T10:00:00Z"),
        settled = true,
        metadata = Metadata,
        fromAccount = from.id,
        fromValue = PositiveValue(PositiveDouble.unsafe(sent), from.asset),
        toAccount = to.id,
        toValue = PositiveValue(PositiveDouble.unsafe(received), to.asset),
    )

    private companion object {
        val Eur = AssetCode.unsafe("EUR")
        val Usd = AssetCode.unsafe("USD")

        val Metadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )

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
    }
}
