package com.nivy.accounts

import androidx.compose.ui.graphics.Color
import com.nivy.accounts.usecase.AccountDataUseCase
import com.nivy.base.SaveHaptics
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.impl.FixedTimeProvider
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.DataObserver
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.AccountMapper
import com.nivy.domain.UserWrites
import com.nivy.domain.usecase.account.AdjustAccountBalanceUseCase
import com.nivy.ui.testing.runComposeTest
import com.nivy.ui.testing.runTest
import com.nivy.wallet.PeriodState
import com.nivy.wallet.data.model.AccountData
import com.nivy.wallet.domain.logic.AccountCreator
import com.nivy.wallet.domain.logic.model.CreateAccountData
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.LocalDateTime
import java.util.UUID

/** What the tab shows last once its accounts change under it, with the real repository and account creator. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChangedAccountsTest {

    private val dataObserver = DataObserver()
    private val userWrites = UserWrites(mockk(relaxed = true), SaveHaptics())
    private val currencies = mockk<CurrencyRepository> {
        coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR")
    }
    private val accountDao = FakeAccountDao()
    private val accounts = AccountRepository(
        mapper = AccountMapper(currencies),
        accountDao = accountDao,
        writeAccountDao = accountDao,
        dispatchersProvider = TestDispatchersProvider,
        memoFactory = fakeRepositoryMemoFactory(dataObserver),
    )

    // What the accounts hold, as the tab reads it: what a database transaction writes is there once it ends.
    private val balances = mutableMapOf<AccountId, Double>()
    private val written = mutableMapOf<AccountId, Double>()
    private var inTransaction = false
    private val databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return block().also {
                inTransaction = false
                balances += written
            }
        }
    }

    // The starting balance is written last, when the tab has had the time to load again.
    private val startingBalance = CompletableDeferred<Unit>()
    private val adjustBalance = mockk<AdjustAccountBalanceUseCase> {
        coEvery { adjust(any(), any(), any()) } coAnswers {
            startingBalance.await()
            written[firstArg<Account>().id] = secondArg()
            if (!inTransaction) balances += written
        }
    }
    private val creator = AccountCreator(
        adjustAccountBalanceUseCase = adjustBalance,
        accountRepository = accounts,
        accountCardsUseCase = mockk(relaxUnitFun = true),
        loanTransactionsUseCase = mockk(),
        databaseTransaction = databaseTransaction,
        dataObserver = dataObserver,
        userWrites = userWrites,
        dispatchers = TestDispatchersProvider,
    )

    private var loads = 0
    private lateinit var viewModel: AccountsViewModel

    @Before
    fun setUp() {
        // The view model collects the data changes from where it's made.
        Dispatchers.setMain(UnconfinedTestDispatcher())
        viewModel = AccountsViewModel(
            periodState = PeriodState(FixedTime),
            appPreferences = mockk(relaxed = true),
            currencyRepository = currencies,
            accountDataUseCase = mockk<AccountDataUseCase> {
                coEvery { accountsData(any(), any(), any(), any()) } answers {
                    loads++
                    firstArg<List<Account>>().map { it.data() }.toImmutableList()
                }
            },
            accountRepository = accounts,
            dataObserver = dataObserver,
            features = mockk(relaxed = true),
            timeProvider = FixedTime,
            timeConverter = TestTimeConverter(),
            dispatchers = TestDispatchersProvider,
            userWrites = userWrites,
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `an account added on the tab shows its starting balance, and is in the total`() {
        val savings = CreateAccountData(
            name = "Savings",
            currency = "EUR",
            color = Color.Blue,
            icon = null,
            balance = 1_000.0,
        )

        runComposeTest(
            present = { viewModel.uiState() },
            actions = {
                CoroutineScope(TestDispatchersProvider.io).launch { creator.createAccount(savings) {} }
                startingBalance.complete(Unit)
            },
        ) {
            accountsData.map { it.account.name.value to it.balance } shouldBe listOf("Savings" to 1_000.0)
            totalBalanceWithExcluded shouldBe 1_000.0
        }
        // As it opened, and once for the account.
        loads shouldBe 2
    }

    @Test
    fun `a new order shows once it's saved`() {
        val bank = account("Bank", orderNum = 0.0)
        val cash = account("Cash", orderNum = 1.0)
        runBlocking { accounts.saveMany(listOf(bank, cash)) }

        viewModel.runTest(events = listOf(AccountsEvent.OnReorder(listOf(cash.data(), bank.data())))) {
            accountsData.map { it.account.name.value } shouldBe listOf("Cash", "Bank")
        }
        // As it opened, and once for the order.
        loads shouldBe 2
    }

    private fun Account.data() = AccountData(
        account = this,
        balance = balances[id] ?: 0.0,
        balanceBaseCurrency = null,
        monthlyExpenses = 0.0,
        monthlyIncome = 0.0,
        creditCards = persistentListOf(),
    )

    private companion object {
        fun account(name: String, orderNum: Double) = Account(
            id = AccountId(UUID.randomUUID()),
            name = NotBlankTrimmedString.unsafe(name),
            asset = AssetCode.unsafe("EUR"),
            color = ColorInt(0),
            icon = null,
            includeInBalance = true,
            type = AccountType.BANK,
            archived = false,
            orderNum = orderNum,
        )

        /** November 15, 2026, noon, in UTC. */
        val FixedTime = FixedTimeProvider(LocalDateTime.of(2026, 11, 15, 12, 0))
    }
}
