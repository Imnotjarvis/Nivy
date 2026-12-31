package com.nivy.transactions

import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.IntervalType
import com.nivy.base.model.TransactionType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeTagAssociationDao
import com.nivy.data.db.dao.fake.FakeTagDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.model.Account
import com.nivy.data.model.Expense
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.AccountMapper
import com.nivy.data.repository.mapper.PlannedPaymentRuleMapper
import com.nivy.data.repository.mapper.TagMapper
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.design.system.colors.Palette
import com.nivy.domain.UndoOffers
import com.nivy.domain.usecase.exchange.ExchangeUseCase
import com.nivy.domain.usecase.planned.DueTransactionsUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.wallet.ui.previewAccount
import com.nivy.wallet.ui.previewPlannedPaymentRule
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.util.UUID

/**
 * A planned payment can be moved to another account on its page. That account deleted, the payment goes
 * with it, and its plan, of the account it was planned for, goes on as if it was skipped. Over the real
 * repositories and generator of planned payments, on November 15, 2026.
 */
class PlansOfOtherAccountsTest {
    private val inPlace = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R = block()
    }
    private val accountDao = FakeAccountDao()
    private val transactionDao = FakeTransactionDao(accountDao)
    private val rulesDao = FakePlannedPaymentDao()
    private val tagLinkDao = FakeTagAssociationDao(transactions = transactionDao)
    private val tagDao = FakeTagDao(associations = tagLinkDao)

    private val accounts = AccountRepository(
        mapper = AccountMapper(mockk()),
        accountDao = accountDao,
        writeAccountDao = accountDao,
        dispatchersProvider = TestDispatchersProvider,
        memoFactory = fakeRepositoryMemoFactory(),
    )
    private val tags = TagRepository(
        mapper = TagMapper(),
        tagDao = tagDao,
        tagAssociationDao = tagLinkDao,
        writeTagDao = tagDao,
        writeTagAssociationDao = tagLinkDao,
        dispatchersProvider = TestDispatchersProvider,
        memoFactory = fakeRepositoryMemoFactory(),
        databaseTransaction = inPlace,
    )
    private val transactions = TransactionRepository(
        mapper = TransactionMapper(accounts),
        transactionDao = transactionDao,
        writeTransactionDao = transactionDao,
        dispatchersProvider = TestDispatchersProvider,
        tagRepository = tags,
        databaseTransaction = inPlace,
    )
    private val rules = PlannedPaymentRuleRepository(
        plannedPaymentRuleDao = rulesDao,
        writePlannedPaymentRuleDao = rulesDao,
        mapper = PlannedPaymentRuleMapper(),
        dispatchersProvider = TestDispatchersProvider,
    )
    private val generator = PlannedPaymentsGenerator(
        transactionRepository = transactions,
        accountRepository = accounts,
        plannedPaymentRuleRepository = rules,
        exchangeUseCase = ExchangeUseCase(mockk(), mockk()),
        timeProvider = Today,
        databaseTransaction = inPlace,
        tagRepository = tags,
    )
    private val undoOffers = UndoOffers(mockk(relaxed = true))
    private val due = DueTransactionsUseCase(
        transactionRepository = transactions,
        plannedPaymentRuleRepository = rules,
        tagRepository = tags,
        currencyRepository = mockk(),
        accountRepository = mockk(),
        plannedPaymentsGenerator = generator,
        creditCardChargeUseCase = mockk(),
        countedDueUseCase = mockk(),
        exchangeUseCase = mockk(),
        appPreferences = mockk(),
        timeProvider = Today,
        timeConverter = mockk(),
        databaseTransaction = inPlace,
        undoOffers = undoOffers,
    )

    private val deletion = AccountCategoryDeletion(
        accountRepository = accounts,
        categoryRepository = mockk(),
        transactionRepository = transactions,
        plannedPaymentRuleRepository = rules,
        creditCardRepository = mockk(relaxUnitFun = true),
        accountValueRepository = mockk(relaxUnitFun = true),
        quickAddRepository = mockk(relaxUnitFun = true),
        budgetRepository = mockk { coEvery { findAll() } returns emptyList() },
        baseCurrencyAmountsUseCase = mockk(relaxUnitFun = true),
        dueTransactionsUseCase = due,
        transaction = inPlace,
        dataObserver = DataObserver(),
        undoOffers = undoOffers,
        dispatchers = TestDispatchersProvider,
        nav = mockk(relaxed = true),
    )

    @Before
    fun setUp() = runTest { listOf(Bank, Savings, Cash).forEach { accounts.save(it) } }

    @Test
    fun `a payment made once, moved to the deleted account, ends its plan`() = runTest {
        // given
        val dentist = plan("Dentist", from = "2026-11-20")
        dentist.unpaid().single().movedTo(Cash)

        // when
        deletion.deleteAccount(Cash.id.value)

        // then
        dentist.rows() shouldBe emptyList()
        rules.findById(dentist.id) shouldBe null
    }

    @Test
    fun `a plan every five years, its payment moved to the deleted account, has its next one planned`() = runTest {
        // given
        val passport = plan("Passport", from = "2026-11-20", every = 5 to IntervalType.YEAR)
        passport.unpaid().single().movedTo(Cash)

        // when
        deletion.deleteAccount(Cash.id.value)

        // then: on its own account
        passport.rows().size shouldBe 1
        val next = passport.unpaid().single() as Expense
        next.time shouldBe at("2031-11-20")
        next.account shouldBe Bank.id
    }

    @Test
    fun `a planned transfer, its other account changed to the deleted one, ends its plan too`() = runTest {
        // given
        val aside = plan("Set aside", from = "2026-11-20", to = Savings)
        val payment = aside.unpaid().single() as Transfer
        transactions.save(payment.copy(toAccount = Cash.id))

        // when
        deletion.deleteAccount(Cash.id.value)

        // then
        aside.rows() shouldBe emptyList()
        rules.findById(aside.id) shouldBe null
    }

    @Test
    fun `a monthly plan loses the payment moved there alone, and the deleted account's plans go whole`() = runTest {
        // given: a coffee paid with it, and what goes into it
        val gym = plan("Gym", from = "2026-11-20", every = 1 to IntervalType.MONTH)
        val coffee = plan("Coffee", from = "2026-11-20", every = 1 to IntervalType.MONTH, account = Cash)
        val pocketMoney = plan("Pocket money", from = "2026-11-20", every = 1 to IntervalType.MONTH, to = Cash)
        val planned = gym.unpaid().map { it.time }
        gym.unpaid().first().movedTo(Cash)

        // when
        deletion.deleteAccount(Cash.id.value)

        // then: it isn't planned again
        gym.unpaid().map { it.time }.take(planned.size - 1) shouldBe planned.drop(1)
        gym.rows().map { it.accountId }.toSet() shouldBe setOf(Bank.id.value)
        listOf(coffee, pocketMoney).forEach {
            it.rows() shouldBe emptyList()
            rules.findById(it.id) shouldBe null
        }
    }

    /** A plan saved with its payments, as its editor does: once, or [every] so often, a transfer with [to]. */
    private suspend fun plan(
        title: String,
        from: String,
        every: Pair<Int, IntervalType>? = null,
        account: Account = Bank,
        to: Account? = null,
    ): PlannedPaymentRule {
        val rule = previewPlannedPaymentRule(
            account = account.id,
            title = title,
            category = null,
            amount = 20.0,
            startDate = at(from),
            type = if (to == null) TransactionType.EXPENSE else TransactionType.TRANSFER,
            interval = every,
            toAccount = to?.id,
        )
        rules.save(rule)
        generator.generate(rule, previous = null)
        return rule
    }

    private suspend fun PlannedPaymentRule.unpaid(): List<Transaction> =
        transactions.findAllByRecurringRuleId(id.value).filterNot { it.settled }.sortedBy { it.time }

    /** Its payments as the database keeps them: the repository leaves out one whose account is gone. */
    private suspend fun PlannedPaymentRule.rows() = transactionDao.findAllByRecurringRuleId(id.value)

    /** Changes the account it's paid with, as its page does. */
    private suspend fun Transaction.movedTo(account: Account) =
        transactions.save((this as Expense).copy(account = account.id))

    private companion object {
        val Today = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))

        val Bank = previewAccount("Bank", Palette.Blue, currency = "EUR", id = UUID(0, 1))
        val Savings = previewAccount("Savings", Palette.Green, currency = "EUR", id = UUID(0, 2))
        val Cash = previewAccount("Cash", Palette.Orange, currency = "EUR", id = UUID(0, 3))

        /** Noon of [date], in UTC. */
        fun at(date: String): Instant = Instant.parse("${date}T12:00:00Z")
    }
}
