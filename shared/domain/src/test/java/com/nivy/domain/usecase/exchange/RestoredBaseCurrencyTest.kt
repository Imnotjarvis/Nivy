package com.nivy.domain.usecase.exchange

import android.database.sqlite.SQLiteFullException
import arrow.core.Either
import arrow.core.left
import arrow.core.right
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.LoanRecordType
import com.nivy.base.model.LoanType
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.backup.BackupDataUseCase
import com.nivy.data.backup.NivyCompleteData
import com.nivy.data.backup.SettingsBackup
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeExchangeRatesDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.BudgetEntity
import com.nivy.data.db.entity.ExchangeRateEntity
import com.nivy.data.db.entity.LoanEntity
import com.nivy.data.db.entity.LoanRecordEntity
import com.nivy.data.file.FileSystem
import com.nivy.data.model.MissingRate
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.preferences.BucketsSettings
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.remote.RemoteExchangeRatesDataSource
import com.nivy.data.remote.responses.ExchangeRatesResponse
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.fake.fakeRepositoryMemoFactory
import com.nivy.data.repository.mapper.AccountMapper
import com.nivy.data.repository.mapper.BudgetMapper
import com.nivy.data.repository.mapper.ExchangeRateMapper
import com.nivy.data.repository.mapper.LoanMapper
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import org.junit.Test
import java.io.IOException
import java.time.Instant

/**
 * A backup in dollars restored into a wallet in euros that has things of its own, where 1 EUR = 2 USD = 0.5 GBP
 * once the rates are downloaded: the real use cases over in-memory DAOs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RestoredBaseCurrencyTest {
    private val json = KotlinxSerializationModule.provideJson()
    private val preferences = spyk(AppPreferences(InMemoryPreferencesDataStore())).also {
        runBlocking { it.saveSettings(AppSettings(Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 0.0)) }
    }
    private val currencies = CurrencyRepository(preferences, TestDispatchersProvider)
    private val accountDao = FakeAccountDao()
    private val budgetDao = FakeBudgetDao()
    private val loanDao = FakeLoanDao()
    private val recordDao = FakeLoanRecordDao()
    private val ratesDao = FakeExchangeRatesDao()

    // How many database transactions run, one within the other, how many outer ones were kept, whether each
    // download was made in one, and the base currency as the outer one ended.
    private var transactions = 0
    private var kept = 0
    private val downloads = mutableListOf<Boolean>()
    private var baseAsItEnded: String? = null

    // Whether the database has no room for the outer one, which SQLite can say only as it ends.
    private var databaseFull = false
    private val transaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            transactions++
            try {
                return block().also {
                    if (transactions == 1) {
                        baseAsItEnded = preferences.baseCurrency()
                        if (databaseFull) throw SQLiteFullException("database or disk is full")
                        kept++
                    }
                }
            } finally {
                transactions--
            }
        }
    }

    private val dataObserver = DataObserver()

    private var download: Either<String, ExchangeRatesResponse> =
        ExchangeRatesResponse(mapOf("eur" to 1.0, "usd" to 2.0, "gbp" to 0.5)).right()
    private val rates = ExchangeRatesRepository(
        mapper = ExchangeRateMapper(),
        exchangeRatesDao = ratesDao,
        remoteExchangeRatesDataSource = mockk<RemoteExchangeRatesDataSource> {
            coEvery { fetchEurExchangeRates() } answers {
                downloads += transactions > 0
                download
            }
        },
        dispatchers = TestDispatchersProvider,
    )
    private val syncExchangeRates = SyncExchangeRatesUseCase(
        repository = rates,
        appPreferences = preferences,
        timeProvider = mockk<TimeProvider> { every { utcNow() } returns Instant.parse("2026-11-11T10:00:00Z") },
        dataObserver = dataObserver,
    )
    private val fileSystem = mockk<FileSystem> { every { isZip(any()) } returns false }
    private val amounts = BaseCurrencyAmountsUseCase(
        currencyRepository = currencies,
        exchangeUseCase = ExchangeUseCase(rates, currencies),
        exchangeRatesRepository = rates,
        syncExchangeRatesUseCase = syncExchangeRates,
        appPreferences = preferences,
        accountRepository = AccountRepository(
            mapper = AccountMapper(currencies),
            accountDao = accountDao,
            memoFactory = fakeRepositoryMemoFactory(),
        ),
        budgetRepository = BudgetRepository(budgetDao, BudgetMapper()),
        loanRepository =
        LoanRepository(loanDao, recordDao, LoanMapper()),
        databaseTransaction = transaction,
        dataObserver = dataObserver,
    )
    private val backups = backupDataUseCase()

    @Test
    fun `the wallet's own amounts are converted, and the backup's come in as they are`() = runTest {
        // given: a budget and a loan of the wallet's own, a payment without an account, and a budget the backup has too
        rate("EUR", "USD", 2.0)
        budgetDao.saveMany(listOf(budget("Food", 500.0), Trips))
        val anna = loan("Anna", 1_000.0)
        loanDao.save(anna)
        recordDao.save(payment(anna, 100.0))
        preferences.setBuckets(BucketsSettings(salary = 3_000.0, setAside = 300.0, share = null))

        // when: a backup from before the buckets, which has no salary
        val result = restore(inDollars(budgets = listOf(Trips.copy(amount = 700.0)), loans = listOf(loan("Ben", 80.0))))

        // then
        budgets() shouldBe mapOf("Food" to 1_000.0, "Trips" to 700.0)
        loanDao.findAll().associate { it.name to it.amount } shouldBe mapOf("Anna" to 2_000.0, "Ben" to 80.0)
        recordDao.findAll().map { it.amount } shouldBe listOf(200.0)
        preferences.buckets().salary shouldBe 6_000.0
        preferences.settings() shouldBe AppSettings(Theme.LIGHT, baseCurrency = "USD", bufferAmount = 40.0)
        result.missingRate shouldBe null
        downloads shouldBe emptyList()
        baseAsItEnded shouldBe "USD"
    }

    @Test
    fun `a payment of the wallet's own on a loan the backup has too is converted`() = runTest {
        // given
        rate("EUR", "USD", 2.0)
        val anna = loan("Anna", 1_000.0)
        loanDao.save(anna)
        val inBoth = payment(anna, 100.0)
        val since = payment(anna, 50.0)
        recordDao.saveMany(listOf(inBoth, since))

        // when
        restore(
            inDollars(loans = listOf(anna.copy(amount = 1_900.0)), loanRecords = listOf(inBoth.copy(amount = 190.0)))
        )

        // then
        loanDao.findAll().single().amount shouldBe 1_900.0
        recordDao.findAll().associate { it.id to it.amount } shouldBe mapOf(inBoth.id to 190.0, since.id to 100.0)
    }

    @Test
    fun `a rate the phone doesn't have is downloaded before the restore's transaction`() = runTest {
        // given
        budgetDao.save(budget("Food", 500.0))

        // when
        val result = restore(inDollars())

        // then
        budgets() shouldBe mapOf("Food" to 1_000.0)
        downloads shouldBe listOf(false)
        result.missingRate shouldBe null
    }

    @Test
    fun `with no rate to be had the numbers stay, and the result says so`() = runTest {
        // given
        download = "No connection".left()
        budgetDao.save(budget("Food", 500.0))
        preferences.setBuckets(BucketsSettings(salary = 3_000.0, setAside = 0.0, share = null))

        // when
        val result = restore(inDollars())

        // then
        budgets() shouldBe mapOf("Food" to 500.0)
        preferences.buckets().salary shouldBe 3_000.0
        preferences.baseCurrency() shouldBe "USD"
        result.missingRate shouldBe MissingRate(from = AssetCode.EUR, to = AssetCode.USD)
    }

    @Test
    fun `a restore with nothing of the wallet's own to convert needs no rate`() = runTest {
        // given
        download = "No connection".left()

        // when: into an empty wallet
        restore(inDollars(budgets = listOf(Trips))).missingRate shouldBe null

        // when: into one whose every amount the backup has too, the salary with them
        preferences.saveSettings(AppSettings(Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 0.0))
        preferences.setBuckets(BucketsSettings(salary = 3_000.0, setAside = 300.0, share = null))
        restore(inDollars(budgets = listOf(Trips), salary = 5_000.0)).missingRate shouldBe null

        // when: in the wallet's currency, or without one
        budgetDao.save(budget("Food", 500.0))
        restore(inDollars()).missingRate shouldBe null
        restore(NivyCompleteData()).missingRate shouldBe null

        // then
        downloads shouldBe emptyList()
        budgets() shouldBe mapOf("Trips" to Trips.amount, "Food" to 500.0)
        preferences.buckets().salary shouldBe 5_000.0
    }

    @Test
    fun `a restore stopped while it's saved is saved whole, and what's in memory is read again`() = runTest {
        // given
        rate("EUR", "USD", 2.0)
        budgetDao.save(budget("Food", 500.0))
        every { fileSystem.read(any(), any()) } returns json.encodeToString(inDollars(budgets = listOf(Trips))).right()
        val told = mutableListOf<DataWriteEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { dataObserver.writeEvents.toList(told) }

        // when: its page goes while the backup's rows come in
        val restore = launch {
            val page = coroutineContext.job
            backups.importBackupFile(mockk()) { if (transactions > 0) page.cancel() }
        }
        restore.join()

        // then
        restore.isCancelled shouldBe true
        budgets() shouldBe mapOf("Food" to 1_000.0, "Trips" to 40.0)
        preferences.baseCurrency() shouldBe "USD"
        told shouldBe listOf(DataWriteEvent.AllDataChange)
    }

    @Test
    fun `a setting that can't be saved leaves the base currency as it was, as the rows are`() = runTest {
        // given
        coEvery { preferences.setNumberFormat(any()) } throws IOException("No space left on device")
        val backup = inDollars()
        backup.sharedPrefs["number_format"] = NumberDisplayFormat.Default.name

        // when
        shouldThrow<IOException> { restore(backup) }

        // then
        preferences.baseCurrency() shouldBe "EUR"
    }

    @Test
    fun `a restore in the wallet's own currency is saved whole or not at all, its settings with it`() = runTest {
        // given: room for the rows and for some of the settings, but not for all of them
        coEvery { preferences.setNumberFormat(any()) } throws IOException("No space left on device")
        val inEuros = NivyCompleteData(
            settings = listOf(SettingsBackup(Theme.DARK, currency = "EUR", bufferAmount = 40.0, name = "")),
            budgets = listOf(Trips),
        )

        listOf(inEuros, inEuros.copy(settings = emptyList())).forEach { backup ->
            backup.sharedPrefs["hide_amounts"] = "true"
            backup.sharedPrefs["number_format"] = NumberDisplayFormat.COMMA.name

            // when
            shouldThrow<IOException> { restore(backup) }

            // then
            kept shouldBe 0
            preferences.hideAmounts.first() shouldBe false
            preferences.settings() shouldBe AppSettings(Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 0.0)
        }

        // when: there's room again
        coEvery { preferences.setNumberFormat(any()) } answers { callOriginal() }
        restore(inEuros)

        // then
        kept shouldBe 1
        budgets() shouldBe mapOf("Trips" to 40.0)
        preferences.hideAmounts.first() shouldBe true
        preferences.settings() shouldBe AppSettings(Theme.DARK, baseCurrency = "EUR", bufferAmount = 40.0)
    }

    @Test
    fun `a restore the database has no room for leaves every setting as it was, as the rows are`() = runTest {
        // given
        rate("EUR", "USD", 2.0)
        preferences.setBuckets(BucketsSettings(salary = 3_000.0, setAside = 300.0, share = null))
        val backup = inDollars(salary = 5_000.0)
        backup.sharedPrefs["number_format"] = NumberDisplayFormat.COMMA.name
        databaseFull = true

        // when
        shouldThrow<SQLiteFullException> { restore(backup) }

        // then
        baseAsItEnded shouldBe "USD"
        preferences.settings() shouldBe AppSettings(Theme.LIGHT, baseCurrency = "EUR", bufferAmount = 300.0)
        preferences.buckets().salary shouldBe 3_000.0
        preferences.numberFormat.first() shouldBe NumberDisplayFormat.Default
    }

    @Test
    fun `another currency chosen after the restore converts each amount once more`() = runTest {
        // given
        rate("EUR", "USD", 2.0)
        budgetDao.save(budget("Food", 500.0))
        restore(inDollars(budgets = listOf(Trips)))
        budgets() shouldBe mapOf("Food" to 1_000.0, "Trips" to 40.0)

        // when: as the first start's currency page does
        amounts.changeBaseCurrency(to = AssetCode.EUR) shouldBe null

        // then
        budgets() shouldBe mapOf("Food" to 500.0, "Trips" to 20.0)
    }

    @Test
    fun `the rates set by hand carry over to the backup's currency, unless it has its own`() = runTest {
        // given
        rate("EUR", "USD", 2.0)
        rate("EUR", "GBP", 0.5, byHand = true)
        rate("EUR", "BGN", 1.0, byHand = true)

        // when
        restore(inDollars(exchangeRates = listOf(ExchangeRateEntity("USD", "GBP", 0.75, manualOverride = true))))

        // then
        ratesDao.findAllManuallyOverridden().filter { it.baseCurrency == "USD" }
            .associate { it.currency to it.rate } shouldBe mapOf("GBP" to 0.75, "BGN" to 0.5)
    }

    private suspend fun restore(backup: NivyCompleteData) = backups.importJson(json.encodeToString(backup))

    private fun inDollars(
        budgets: List<BudgetEntity> = emptyList(),
        loans: List<LoanEntity> = emptyList(),
        loanRecords: List<LoanRecordEntity> = emptyList(),
        exchangeRates: List<ExchangeRateEntity> = emptyList(),
        salary: Double? = null,
    ) = NivyCompleteData(
        settings = listOf(SettingsBackup(Theme.LIGHT, currency = "USD", bufferAmount = 40.0, name = "")),
        budgets = budgets,
        loans = loans,
        loanRecords = loanRecords,
        exchangeRates = exchangeRates,
        sharedPrefs = HashMap(listOfNotNull(salary?.let { AppPreferences.BackupSalary to "$it" }).toMap()),
    )

    private suspend fun rate(base: String, currency: String, rate: Double, byHand: Boolean = false) =
        ratesDao.save(ExchangeRateEntity(base, currency, rate, manualOverride = byHand))

    private suspend fun budgets() = budgetDao.findAll().associate { it.name to it.amount }

    private fun budget(name: String, amount: Double) =
        BudgetEntity(name, amount, categoryIdsSerialized = null, accountIdsSerialized = null, orderId = 0.0)

    private fun loan(name: String, amount: Double) = LoanEntity(name = name, amount = amount, type = LoanType.LEND)

    private fun payment(loan: LoanEntity, amount: Double) = LoanRecordEntity(
        loanId = loan.id,
        amount = amount,
        dateTime = Instant.parse("2026-11-01T09:00:00Z"),
        loanRecordType = LoanRecordType.DECREASE,
    )

    private fun backupDataUseCase(): BackupDataUseCase {
        val transactionDao = FakeTransactionDao(accountDao)
        val planDao = FakePlannedPaymentDao()
        val categoryDao = FakeCategoryDao(transactionDao, planDao)
        return BackupDataUseCase(
            accountDao = accountDao,
            budgetDao = budgetDao,
            categoryDao = categoryDao,
            loanDao = loanDao,
            loanRecordDao = recordDao,
            plannedPaymentRuleDao = planDao,
            transactionDao = transactionDao,
            appPreferences = preferences,
            json = json,
            dispatchersProvider = TestDispatchersProvider,
            fileSystem = fileSystem,
            dataObserver = dataObserver,
            tagDao = mockk(relaxed = true),
            tagAssociationDao = mockk(relaxed = true),
            creditCardDao = mockk(relaxed = true),
            accountValueDao = mockk(relaxed = true),
            exchangeRatesDao = ratesDao,
            transactionSources = mockk(relaxed = true),
            simulationDao = mockk(relaxed = true),
            baseCurrency = amounts,
            transaction = transaction,
        )
    }

    private companion object {
        val Trips =
            BudgetEntity("Trips", 40.0, categoryIdsSerialized = null, accountIdsSerialized = null, orderId = 1.0)
    }
}
