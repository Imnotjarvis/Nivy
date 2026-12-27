package com.nivy.data.backup

import android.content.Context
import arrow.core.left
import arrow.core.right
import com.nivy.base.di.KotlinxSerializationModule
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.Theme
import com.nivy.base.model.TransactionType
import com.nivy.data.db.dao.fake.FakeAccountDao
import com.nivy.data.db.dao.fake.FakeAccountValueDao
import com.nivy.data.db.dao.fake.FakeBudgetDao
import com.nivy.data.db.dao.fake.FakeCategoryDao
import com.nivy.data.db.dao.fake.FakeCreditCardDao
import com.nivy.data.db.dao.fake.FakeExchangeRatesDao
import com.nivy.data.db.dao.fake.FakeKnownShopDao
import com.nivy.data.db.dao.fake.FakeLoanDao
import com.nivy.data.db.dao.fake.FakeLoanRecordDao
import com.nivy.data.db.dao.fake.FakePaymentSourceDao
import com.nivy.data.db.dao.fake.FakePlannedPaymentDao
import com.nivy.data.db.dao.fake.FakeQuickAddDao
import com.nivy.data.db.dao.fake.FakeSimulationDao
import com.nivy.data.db.dao.fake.FakeTagAssociationDao
import com.nivy.data.db.dao.fake.FakeTagDao
import com.nivy.data.db.dao.fake.FakeTransactionDao
import com.nivy.data.db.entity.AccountEntity
import com.nivy.data.db.entity.AccountValueEntity
import com.nivy.data.db.entity.CreditCardEntity
import com.nivy.data.db.entity.SimulationEntity
import com.nivy.data.db.entity.SimulationItemEntity
import com.nivy.data.db.entity.TagAssociationEntity
import com.nivy.data.db.entity.TagEntity
import com.nivy.data.db.entity.TransactionEntity
import com.nivy.data.file.FileSystem
import com.nivy.data.preferences.AppPreferences
import com.nivy.data.preferences.AppSettings
import com.nivy.data.preferences.InMemoryPreferencesDataStore
import com.nivy.data.testResource
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.ints.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import io.mockk.every
import io.mockk.mockk
import io.mockk.spyk
import io.mockk.verify
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.time.Instant
import java.time.YearMonth
import java.util.UUID

class BackupDataUseCaseTest : BackupTestSetup {
    override val json = KotlinxSerializationModule.provideJson()

    @get:Rule
    val cache = TemporaryFolder()

    // The app's cache directory is the temporary folder.
    override val context = mockk<Context>(relaxed = true) { every { cacheDir } answers { cache.root } }

    private suspend fun backupTestCase(backupVersion: String) {
        // given
        val originalBackupUseCase = newBackupDataUseCase()
        val backupJsonData = testResource("backups/$backupVersion.json")
            .readText(Charsets.UTF_16)

        // when
        val importedDataRes = originalBackupUseCase.importJson(backupJsonData, onProgress = {})

        // then
        importedDataRes.accountsImported shouldBeGreaterThan 0
        importedDataRes.transactionsImported shouldBeGreaterThan 0
        importedDataRes.categoriesImported shouldBeGreaterThan 0
        importedDataRes.failedRows.size shouldBe 0

        // Also - exporting and re-importing the data should work
        // given
        val exportedJson = originalBackupUseCase.generateJsonBackup()

        // when
        val freshBackupUseCase = newBackupDataUseCase()
        val reImportedDataRes = freshBackupUseCase.importJson(exportedJson, onProgress = {})
        // then
        reImportedDataRes shouldBe importedDataRes

        // Finally, exporting again should yield the same result
        freshBackupUseCase.generateJsonBackup() shouldBe exportedJson
    }

    @Test
    fun `a zip refused for what it holds says why, and isn't read as the JSON`() = runTest {
        // given: an archive with an entry that would land outside its folder
        val fileSystem = mockk<FileSystem>(relaxed = true) {
            every { isZip(any()) } returns true
            every { unzip(any(), any()) } throws IOException(ZipSlip)
            every { read(any(), any()) } returns "not JSON".right()
        }

        // when
        val result = newBackupDataUseCase(fileSystem = fileSystem).importBackupFile(mockk(), onProgress = {})

        // then
        result.error shouldBe ZipSlip
    }

    @Test
    fun `a backup that can't be read says why`() = runTest {
        // given
        val fileSystem = mockk<FileSystem>(relaxed = true) {
            every { isZip(any()) } returns false
            every { read(any(), any()) } returns FileNotFoundException(NoFile).left()
        }

        // when
        val result = newBackupDataUseCase(fileSystem = fileSystem).importBackupFile(mockk(), onProgress = {})

        // then
        result.error shouldBe NoFile
    }

    @Test
    fun `an import deletes the files it unzipped, and nothing else in the cache`() = runTest {
        // given
        cache.newFile("thumbnail.png")
        val fileSystem = mockk<FileSystem>(relaxed = true) {
            every { isZip(any()) } returns true
            every { unzip(any(), any()) } answers {
                secondArg<File>().apply { mkdirs() }.resolve("backup.json").writeText("{}")
            }
            every { read(any(), any()) } returns "{}".right()
        }

        // when
        newBackupDataUseCase(fileSystem = fileSystem).importBackupFile(mockk(), onProgress = {})

        // then
        cache.root.list()!!.toList() shouldBe listOf("thumbnail.png")
    }

    @Test
    fun `an export deletes its own temporary file, and nothing else in the cache`() = runTest {
        // given
        cache.newFile("thumbnail.png")

        // when
        newBackupDataUseCase().exportToFile(mockk())

        // then
        cache.root.list()!!.toList() shouldBe listOf("thumbnail.png")
    }

    @Test
    fun `an export that fails leaves no backup behind in the cache`() = runTest {
        // given
        val fileSystem = mockk<FileSystem>(relaxed = true) {
            every { zip(any(), any()) } throws IOException("No space left on device")
        }

        // when
        shouldThrow<IOException> { newBackupDataUseCase(fileSystem = fileSystem).exportToFile(mockk()) }

        // then
        cache.root.list()!!.toList() shouldBe emptyList()
    }

    @Test
    fun `backup compatibility with 450 (150)`() = runTest {
        backupTestCase("450-150")
    }

    @Test
    fun `a Nivy backup comes back whole, and so does the backup made of it`() = runTest {
        // given: a backup written by hand, with every kind of row a Nivy backup carries
        val file = testResource("backups/nivy-2026-11.json").readText()
        // The cash account it holds without a currency comes in with the backup's, EUR.
        val inFile = json.decodeFromString<NivyCompleteData>(file).tables().withCashInEuros()

        // when
        val restored = Wallet()
        restored.backup.importJson(file)

        // then: every row, field for field
        restored.tables() shouldBe inFile
        restored.shouldHaveTheBackupsSettingsAndBalances()

        // The backup the app makes of it restores the same.
        val again = Wallet()
        again.backup.importJson(restored.backup.generateJsonBackup())
        again.tables() shouldBe inFile
        again.shouldHaveTheBackupsSettingsAndBalances()
    }

    /** A wallet on fakes: the backup use case, and what the wallet holds. */
    private inner class Wallet {
        private val accounts = FakeAccountDao()
        private val transactions = FakeTransactionDao(accounts)
        private val plannedPayments = FakePlannedPaymentDao()
        private val quickAdds = FakeQuickAddDao()
        private val categories = FakeCategoryDao(transactions, plannedPayments, quickAdds)
        private val budgets = FakeBudgetDao()
        private val loans = FakeLoanDao()
        private val loanRecords = FakeLoanRecordDao()
        private val tagAssociations = FakeTagAssociationDao(transactions)
        private val tags = FakeTagDao(tagAssociations)
        private val creditCards = FakeCreditCardDao()
        private val accountValues = FakeAccountValueDao()
        private val exchangeRates = FakeExchangeRatesDao()
        private val simulations = FakeSimulationDao()
        private val paymentSources = FakePaymentSourceDao()
        private val knownShops = FakeKnownShopDao()
        val preferences = AppPreferences(InMemoryPreferencesDataStore())
        val backup = newBackupDataUseCase(
            accountDao = accounts,
            categoryDao = categories,
            transactionDao = transactions,
            plannedPaymentDao = plannedPayments,
            budgetDao = budgets,
            appPreferences = preferences,
            loanDao = loans,
            loanRecordDao = loanRecords,
            tagDao = tags,
            tagAssociationDao = tagAssociations,
            creditCardDao = creditCards,
            accountValueDao = accountValues,
            exchangeRatesDao = exchangeRates,
            quickAddDao = quickAdds,
            simulationDao = simulations,
            paymentSourceDao = paymentSources,
            knownShopDao = knownShops,
        )

        suspend fun tables() = NivyCompleteData(
            accounts = accounts.findAll(),
            budgets = budgets.findAll(),
            categories = categories.findAll(),
            loanRecords = loanRecords.findAll(),
            loans = loans.findAll(),
            plannedPaymentRules = plannedPayments.findAll(),
            transactions = transactions.findAll(),
            tags = tags.findAll(),
            tagAssociations = tagAssociations.findAll(),
            creditCards = creditCards.findAll(),
            accountValues = accountValues.findAll(),
            exchangeRates = exchangeRates.findAllManuallyOverridden(),
            quickAdds = quickAdds.findAll(),
            simulations = simulations.findAll(),
            simulationItems = simulations.findAllItems(),
            paymentSources = paymentSources.findAll(),
            knownShops = knownShops.findAll(),
        ).tables()

        suspend fun balance(account: String) =
            transactions.balance(UUID.fromString(account), Instant.EPOCH, Instant.parse("3000-01-01T00:00:00Z"))
    }

    private suspend fun Wallet.shouldHaveTheBackupsSettingsAndBalances() {
        preferences.settings() shouldBe
            AppSettings(theme = Theme.DARK, baseCurrency = "EUR", bufferAmount = 150.0)
        preferences.showNotifications() shouldBe false
        // The file is from before Hide amounts: its balance and its income were hidden.
        preferences.hideAmounts.first() shouldBe true
        preferences.transfersAsIncomeExpense() shouldBe true
        preferences.numberFormat.first() shouldBe NumberDisplayFormat.COMMA
        // The buckets: the salary, and the buffer amount set aside as a share of it.
        preferences.salary() shouldBe 2_000.0
        preferences.setAsideShare() shouldBe 0.075
        // All of them are as in the file but the lock, which it has on: it's never taken from a file;
        // and Hide amounts, in the place of the two settings the file has for it, with what it hides.
        preferences.isAppLockEnabled() shouldBe false
        settings(backup.generateJsonBackup()) shouldBe
            settings(testResource("backups/nivy-2026-11.json").readText()) -
            setOf("hide_current_balance", "hide_income") +
            mapOf("hide_amounts" to "true", "amounts_to_hide" to "BALANCES,INCOME,SPENDING", "lock_app" to "false")
        NivyBackupBalances.forEach { (account, expected) -> balance(account) shouldBe expected }
    }

    private fun settings(backup: String): Map<String, String> =
        json.decodeFromString<NivyCompleteData>(backup).sharedPrefs

    @Test
    fun `importing a backup leaves the app lock alone and keeps settings it doesn't mention`() =
        runTest {
            // given: the lock is on, notifications are off
            val appPreferences = AppPreferences(InMemoryPreferencesDataStore())
            appPreferences.setAppLockEnabled(true)
            appPreferences.setShowNotifications(false)
            val useCase = newBackupDataUseCase(appPreferences = appPreferences)
            // a backup that says the lock is off and doesn't mention notifications
            val backupJson = """{"sharedPrefs": {"lock_app": "false", "hide_current_balance": "true"}}"""

            // when
            useCase.importJson(backupJson, onProgress = {})

            // then
            appPreferences.isAppLockEnabled() shouldBe true
            appPreferences.showNotifications() shouldBe false
            appPreferences.hideAmounts.first() shouldBe true
        }

    @Test
    fun `a backup made in Black, the second dark theme there was, brings back Dark`() = runTest {
        // given
        val appPreferences = AppPreferences(InMemoryPreferencesDataStore())
        val settings = """{"theme": "AMOLED_DARK", "currency": "EUR", "bufferAmount": 150.0, "name": "Ana"}"""

        // when
        newBackupDataUseCase(appPreferences = appPreferences).importJson("""{"settings": [$settings]}""")

        // then
        appPreferences.settings() shouldBe
            AppSettings(theme = Theme.DARK, baseCurrency = "EUR", bufferAmount = 150.0)
    }

    @Test
    fun `a backup carries the buckets' salary and share set aside, and brings them back`() = runTest {
        // given: 400 of a salary of 2,000 set aside, as a fifth of it
        val made = AppPreferences(InMemoryPreferencesDataStore())
        made.saveSettings(AppSettings(theme = Theme.AUTO, baseCurrency = "EUR", bufferAmount = 0.0))
        made.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2)

        // when
        val backupJson = newBackupDataUseCase(appPreferences = made).generateJsonBackup()
        val restored = AppPreferences(InMemoryPreferencesDataStore())
        newBackupDataUseCase(appPreferences = restored).importJson(backupJson)

        // then
        val sharedPrefs = json.decodeFromString<NivyCompleteData>(backupJson).sharedPrefs
        sharedPrefs[AppPreferences.BackupSalary] shouldBe "2000.0"
        sharedPrefs[AppPreferences.BackupSetAsideShare] shouldBe "0.2"
        restored.salary() shouldBe 2_000.0
        restored.setAsideShare() shouldBe 0.2
        restored.settings()?.bufferAmount shouldBe 400.0
    }

    @Test
    fun `a backup carries a salary taken from each month's income, and brings it back`() = runTest {
        // given
        val made = AppPreferences(InMemoryPreferencesDataStore())
        made.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2, fromIncome = true)

        // when
        val backupJson = newBackupDataUseCase(appPreferences = made).generateJsonBackup()
        val restored = AppPreferences(InMemoryPreferencesDataStore())
        newBackupDataUseCase(appPreferences = restored).importJson(backupJson)

        // then
        val sharedPrefs = json.decodeFromString<NivyCompleteData>(backupJson).sharedPrefs
        sharedPrefs[AppPreferences.BackupSalaryFromIncome] shouldBe "true"
        restored.salaryFromIncome() shouldBe true
    }

    @Test
    fun `a backup carries the month the spending money carries over from, and brings it back`() = runTest {
        // given
        val made = AppPreferences(InMemoryPreferencesDataStore())
        made.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2, carrySince = YearMonth.of(2026, 6))

        // when
        val backupJson = newBackupDataUseCase(appPreferences = made).generateJsonBackup()
        val restored = AppPreferences(InMemoryPreferencesDataStore())
        newBackupDataUseCase(appPreferences = restored).importJson(backupJson)

        // then
        val sharedPrefs = json.decodeFromString<NivyCompleteData>(backupJson).sharedPrefs
        sharedPrefs[AppPreferences.BackupCarrySince] shouldBe "2026-06"
        restored.carrySince() shouldBe YearMonth.of(2026, 6)
    }

    @Test
    fun `a backup whose month to carry over from isn't one brings the buckets back with the carry-over off`() =
        runTest {
            // given: carrying over here, and a backup with its buckets and a month no dialog writes
            val appPreferences = AppPreferences(InMemoryPreferencesDataStore())
            appPreferences.setBuckets(
                salary = 2_000.0,
                setAside = 400.0,
                share = 0.2,
                carrySince = YearMonth.of(2026, 6),
            )
            val backupJson = """{"sharedPrefs": {"buckets_salary": "2500.0", "buckets_carry_since": "June"}}"""

            // when
            newBackupDataUseCase(appPreferences = appPreferences).importJson(backupJson)

            // then
            appPreferences.salary() shouldBe 2_500.0
            appPreferences.carrySince() shouldBe null
        }

    @Test
    fun `a backup with an amount set aside, not a share, brings back no share`() = runTest {
        // given: a share set aside here; the backup's 300 set aside is an amount
        val appPreferences = AppPreferences(InMemoryPreferencesDataStore())
        appPreferences.setBuckets(salary = 1_000.0, setAside = 100.0, share = 0.1)
        val backupJson = """
            {
                "settings": [{"theme": "AUTO", "currency": "EUR", "bufferAmount": 300.0, "name": ""}],
                "sharedPrefs": {"buckets_salary": "2500.0"}
            }
        """.trimIndent()

        // when
        newBackupDataUseCase(appPreferences = appPreferences).importJson(backupJson)

        // then
        appPreferences.salary() shouldBe 2_500.0
        appPreferences.setAsideShare() shouldBe null
        appPreferences.settings()?.bufferAmount shouldBe 300.0
    }

    @Test
    fun `a backup without the buckets leaves the salary and the share set aside as they are`() = runTest {
        // given
        val appPreferences = AppPreferences(InMemoryPreferencesDataStore())
        appPreferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2)
        val backupJson = """{"sharedPrefs": {"hide_current_balance": "true"}}"""

        // when
        newBackupDataUseCase(appPreferences = appPreferences).importJson(backupJson)

        // then
        appPreferences.salary() shouldBe 2_000.0
        appPreferences.setAsideShare() shouldBe 0.2
    }

    @Test
    fun `a backup whose salary or share isn't an amount or a share leaves them as they are`() = runTest {
        // given: values no dialog of the app lets through, as a file made by hand could carry
        val appPreferences = AppPreferences(InMemoryPreferencesDataStore())
        appPreferences.setBuckets(salary = 2_000.0, setAside = 400.0, share = 0.2)
        val useCase = newBackupDataUseCase(appPreferences = appPreferences)

        // when
        listOf("NaN", "Infinity", "-5").forEach { salary ->
            useCase.importJson("""{"sharedPrefs": {"buckets_salary": "$salary"}}""")
        }
        listOf("NaN", "1.5", "-0.1").forEach { share ->
            useCase.importJson(
                """{"sharedPrefs": {"buckets_salary": "3000.0", "buckets_set_aside_share": "$share"}}"""
            )
        }

        // then
        appPreferences.salary() shouldBe 2_000.0
        appPreferences.setAsideShare() shouldBe 0.2
    }

    @Test
    fun `a backup's account without a currency takes the backup's base currency`() = runTest {
        // given
        val accountDao = FakeAccountDao()
        val useCase = newBackupDataUseCase(accountDao = accountDao)
        val backup = NivyCompleteData(
            accounts = listOf(AccountEntity(name = "Cash", currency = null, color = 2)),
            settings = listOf(SettingsBackup(theme = Theme.AUTO, currency = "EUR", bufferAmount = 0.0, name = "")),
        )

        // when
        useCase.importJson(json.encodeToString(backup))

        // then
        accountDao.findAll().single().currency shouldBe "EUR"
    }

    @Test
    fun `two same-named accounts in a backup stay two accounts`() = runTest {
        // given: a wallet with one account, so the backup is matched against existing names
        val accountDao = FakeAccountDao()
        accountDao.save(AccountEntity(name = "Savings", color = 1))
        val useCase = newBackupDataUseCase(accountDao = accountDao)
        val cashEur = AccountEntity(name = "Cash", currency = "EUR", color = 2)
        val cashUsd = AccountEntity(name = "Cash", currency = "USD", color = 3)
        val backup = NivyCompleteData(accounts = listOf(cashEur, cashUsd))

        // when
        useCase.importJson(json.encodeToString(backup))

        // then: both arrive under their own ids
        accountDao.findAll().map { it.id } shouldContainExactlyInAnyOrder
            listOf(accountDao.findAll().first { it.name == "Savings" }.id, cashEur.id, cashUsd.id)
    }

    @Test
    fun `a backup account named like an existing one lands on the existing one`() = runTest {
        // given
        val accountDao = FakeAccountDao()
        val transactionDao = FakeTransactionDao()
        val existingCash = AccountEntity(name = "Cash", color = 1)
        accountDao.save(existingCash)
        val useCase = newBackupDataUseCase(accountDao = accountDao, transactionDao = transactionDao)
        val backupCash = AccountEntity(name = "Cash", color = 2)
        val backup = NivyCompleteData(
            accounts = listOf(backupCash),
            transactions = listOf(
                TransactionEntity(accountId = backupCash.id, type = TransactionType.EXPENSE, amount = 5.0)
            ),
        )

        // when
        useCase.importJson(json.encodeToString(backup))

        // then: one Cash, and the imported transaction points at it
        accountDao.findAll().map { it.id } shouldBe listOf(existingCash.id)
        transactionDao.findAll().map { it.accountId } shouldBe listOf(existingCash.id)
    }

    @Test
    fun `re-importing two same-named accounts keeps each transaction on its own account`() =
        runTest {
            // given: the wallet already holds both accounts, e.g. from importing this backup before
            val accountDao = FakeAccountDao()
            val transactionDao = FakeTransactionDao()
            val cashEur = AccountEntity(name = "Cash", currency = "EUR", color = 1)
            val cashUsd = AccountEntity(name = "Cash", currency = "USD", color = 2)
            accountDao.save(cashEur)
            accountDao.save(cashUsd)
            val useCase = newBackupDataUseCase(accountDao = accountDao, transactionDao = transactionDao)
            val backup = NivyCompleteData(
                accounts = listOf(cashEur, cashUsd),
                transactions = listOf(
                    TransactionEntity(accountId = cashEur.id, type = TransactionType.EXPENSE, amount = 5.0)
                ),
            )

            // when
            useCase.importJson(json.encodeToString(backup))

            // then
            transactionDao.findAll().map { it.accountId } shouldBe listOf(cashEur.id)
        }

    @Test
    fun `a same-named backup account in another currency stays a separate account`() = runTest {
        // given
        val accountDao = FakeAccountDao()
        val existingCash = AccountEntity(name = "Cash", currency = "EUR", color = 1)
        accountDao.save(existingCash)
        val useCase = newBackupDataUseCase(accountDao = accountDao)
        val backupCash = AccountEntity(name = "Cash", currency = "USD", color = 2)

        // when
        useCase.importJson(json.encodeToString(NivyCompleteData(accounts = listOf(backupCash))))

        // then: the existing account keeps its currency, and the backup's arrives beside it
        accountDao.findAll().associate { it.id to it.currency } shouldBe
            mapOf(existingCash.id to "EUR", backupCash.id to "USD")
    }

    @Test
    fun `a backup keeps the values entered for investment accounts`() = runTest {
        // given
        val accountDao = FakeAccountDao()
        val accountValueDao = FakeAccountValueDao()
        val portfolio = AccountEntity(name = "Portfolio", color = 1)
        val value = AccountValueEntity(
            accountId = portfolio.id,
            time = Instant.parse("2026-10-31T18:00:00Z"),
            value = 330.0,
            cash = 700.0,
            id = UUID.randomUUID(),
        )
        accountDao.save(portfolio)
        accountValueDao.save(value)
        val backup = newBackupDataUseCase(accountDao, accountValueDao = accountValueDao).generateJsonBackup()

        // when
        val restoredValues = FakeAccountValueDao()
        newBackupDataUseCase(accountValueDao = restoredValues).importJson(backup)

        // then
        restoredValues.findAll() shouldBe listOf(value)
    }

    @Test
    fun `a backup keeps the simulations and what they add, switched on or off`() = runTest {
        // given a simulation with a financing, switched on, and a one-off, switched off
        val simulationDao = FakeSimulationDao()
        val car = SimulationEntity(name = "First car", currency = "EUR", id = UUID.randomUUID())
        val loan = SimulationItemEntity(
            simulationId = car.id,
            title = "Car loan",
            enabled = true,
            kind = SimulationItemEntity.Financing,
            month = "2027-03",
            price = 15_900.0,
            downPayment = 4_900.0,
            payments = 60,
            rate = 0.0645,
            startCosts = 316.0,
            paymentCost = 3.5,
            finalPayment = 0.0,
            id = UUID.randomUUID(),
        )
        val tyres = SimulationItemEntity(
            simulationId = car.id,
            title = "Winter tyres",
            enabled = false,
            kind = SimulationItemEntity.Once,
            month = "2027-11",
            amount = 420.0,
            orderNum = 1.0,
            id = UUID.randomUUID(),
        )
        simulationDao.save(car)
        simulationDao.saveItems(listOf(loan, tyres))
        val backup = newBackupDataUseCase(simulationDao = simulationDao).generateJsonBackup()

        // when
        val restored = FakeSimulationDao()
        newBackupDataUseCase(simulationDao = restored).importJson(backup)

        // then
        restored.findAll() shouldBe listOf(car)
        restored.findAllItems() shouldBe listOf(loan, tyres)
    }

    @Test
    fun `a backup keeps the credit cards and what's paid with them`() = runTest {
        // given: a bank account with a card, and an expense paid with it
        val accountDao = FakeAccountDao()
        val transactionDao = FakeTransactionDao()
        val creditCardDao = FakeCreditCardDao()
        val bank = AccountEntity(name = "Bank", color = 1)
        val visa = CreditCardEntity(
            accountId = bank.id,
            name = "Visa",
            chargeDay = 15,
            statementClosingDay = 25,
            creditLimit = 1500.0,
            id = UUID.randomUUID(),
        )
        accountDao.save(bank)
        creditCardDao.saveMany(listOf(visa))
        transactionDao.save(
            TransactionEntity(accountId = bank.id, type = TransactionType.EXPENSE, amount = 5.0, creditCardId = visa.id)
        )
        val backup = newBackupDataUseCase(accountDao, transactionDao = transactionDao, creditCardDao = creditCardDao)
            .generateJsonBackup()

        // when
        val restoredTransactions = FakeTransactionDao()
        val restoredCards = FakeCreditCardDao()
        newBackupDataUseCase(transactionDao = restoredTransactions, creditCardDao = restoredCards)
            .importJson(backup)

        // then
        restoredCards.findAll() shouldBe listOf(visa)
        restoredTransactions.findAll().map { it.creditCardId } shouldBe listOf(visa.id)
    }

    @Test
    fun `a card with its account's id lands, with what it paid, on the existing account of that name`() = runTest {
        // given: a card account in the wallet, and a backup of it made elsewhere, whose card has its
        // account's id, as the cards made from old card accounts do
        val accountDao = FakeAccountDao()
        val transactionDao = FakeTransactionDao()
        val creditCardDao = FakeCreditCardDao()
        val existing = AccountEntity(name = "Card", color = 1)
        accountDao.save(existing)
        val useCase = newBackupDataUseCase(accountDao, transactionDao = transactionDao, creditCardDao = creditCardDao)
        val inBackup = AccountEntity(name = "Card", color = 2)
        val backup = NivyCompleteData(
            accounts = listOf(inBackup),
            creditCards = listOf(
                CreditCardEntity(
                    accountId = inBackup.id,
                    name = "Card",
                    chargeDay = 15,
                    statementClosingDay = null,
                    creditLimit = null,
                    id = inBackup.id,
                )
            ),
            transactions = listOf(
                TransactionEntity(
                    accountId = inBackup.id,
                    type = TransactionType.EXPENSE,
                    amount = 5.0,
                    creditCardId = inBackup.id,
                )
            ),
        )

        // when
        useCase.importJson(json.encodeToString(backup))

        // then: the existing account's id, wherever the backup had its own
        accountDao.findAll().map { it.id } shouldBe listOf(existing.id)
        creditCardDao.findAll().map { it.id to it.accountId } shouldBe listOf(existing.id to existing.id)
        transactionDao.findAll().map { it.accountId to it.creditCardId } shouldBe listOf(existing.id to existing.id)
    }

    @Test
    fun `a backup restored where nothing has its names is decoded once`() = runTest {
        // given: a backup with a card of its own, so it isn't read again for cards kept the old way
        val bank = AccountEntity(name = "Bank", color = 1)
        val backup = NivyCompleteData(
            accounts = listOf(bank),
            creditCards = listOf(
                CreditCardEntity(
                    accountId = bank.id,
                    name = "Visa",
                    chargeDay = 15,
                    statementClosingDay = null,
                    creditLimit = null,
                    id = UUID.randomUUID(),
                )
            ),
            transactions = listOf(TransactionEntity(accountId = bank.id, type = TransactionType.EXPENSE, amount = 5.0)),
        )
        val counted = spyk(json)

        // when
        newBackupDataUseCase(json = counted).importJson(json.encodeToString(backup))

        // then: the call is only matched here, so what it would return goes nowhere
        verify(exactly = 1) { counted.decodeFromString(any<DeserializationStrategy<Any>>(), any()).let { } }
    }

    @Test
    fun `a backup from before cards had their own table brings back its card accounts' cards`() = runTest {
        // given: a credit card account with its card settings, as backups had them, and a bank
        val card = UUID.randomUUID()
        val bank = UUID.randomUUID()
        val backup = """
            {
              "accounts": [
                {"name": "Visa", "color": 1, "type": "CREDIT_CARD", "creditLimit": 1500.0,
                 "chargeDay": 15, "statementClosingDay": 25, "id": "$card"},
                {"name": "Bank", "color": 2, "type": "BANK", "chargeDay": 3, "id": "$bank"}
              ],
              "transactions": [
                {"accountId": "$card", "type": "EXPENSE", "amount": 10.0},
                {"accountId": "$card", "type": "INCOME", "amount": 3.0},
                {"accountId": "$bank", "type": "EXPENSE", "amount": 7.0}
              ],
              "plannedPaymentRules": [
                {"startDate": 0, "intervalN": 1, "intervalType": "MONTH", "oneTime": false,
                 "type": "EXPENSE", "accountId": "$card", "amount": 12.0}
              ]
            }
        """.trimIndent()
        val transactionDao = FakeTransactionDao()
        val plannedPaymentDao = FakePlannedPaymentDao()
        val creditCardDao = FakeCreditCardDao()

        // when
        newBackupDataUseCase(
            transactionDao = transactionDao,
            plannedPaymentDao = plannedPaymentDao,
            creditCardDao = creditCardDao,
        ).importJson(backup)

        // then: the card account's card, under its id; its expenses are paid with it, nothing else
        creditCardDao.findAll() shouldBe listOf(
            CreditCardEntity(
                accountId = card,
                name = "Visa",
                chargeDay = 15,
                statementClosingDay = 25,
                creditLimit = 1500.0,
                id = card,
            )
        )
        transactionDao.findAll().associate { it.amount to it.creditCardId } shouldBe
            mapOf(10.0 to card, 3.0 to null, 7.0 to null)
        plannedPaymentDao.findAll().map { it.creditCardId } shouldBe listOf(card)
    }

    @Test
    fun `a backup's tag links to transactions it doesn't hold aren't imported`() = runTest {
        // given: a backup from before a deleted transaction took its tags' links with it
        val transactionDao = FakeTransactionDao()
        val tagAssociationDao = FakeTagAssociationDao(transactions = transactionDao)
        val useCase = newBackupDataUseCase(transactionDao = transactionDao, tagAssociationDao = tagAssociationDao)
        val bank = AccountEntity(name = "Bank", color = 1, currency = "EUR")
        val lunch = TransactionEntity(accountId = bank.id, type = TransactionType.EXPENSE, amount = 12.0)
        val trip = TagEntity(
            id = UUID.randomUUID(),
            name = "Trip",
            description = null,
            color = 0,
            icon = null,
            orderNum = 0.0,
            dateTime = Instant.EPOCH,
            isDeleted = false,
            lastSyncedTime = Instant.EPOCH,
        )
        val toLunch = TagAssociationEntity(trip.id, lunch.id, Instant.EPOCH, isDeleted = false)
        val backup = NivyCompleteData(
            accounts = listOf(bank),
            transactions = listOf(lunch),
            tags = listOf(trip),
            tagAssociations = listOf(
                toLunch,
                TagAssociationEntity(trip.id, UUID.randomUUID(), Instant.EPOCH, isDeleted = false),
            ),
        )

        // when
        useCase.importJson(json.encodeToString(backup))

        // then
        tagAssociationDao.findAll() shouldBe listOf(toLunch)
    }

    @Suppress("DEPRECATION") // the test is about the obsolete field
    @Test
    fun `rows a backup marks as deleted are not imported`() = runTest {
        // given
        val accountDao = FakeAccountDao()
        val transactionDao = FakeTransactionDao()
        val useCase = newBackupDataUseCase(accountDao = accountDao, transactionDao = transactionDao)
        val live = AccountEntity(name = "Live", color = 1)
        val deleted = AccountEntity(name = "Gone", color = 2, isDeleted = true)
        val backup = NivyCompleteData(
            accounts = listOf(live, deleted),
            transactions = listOf(
                TransactionEntity(accountId = live.id, type = TransactionType.INCOME, amount = 1.0),
                TransactionEntity(
                    accountId = deleted.id,
                    type = TransactionType.INCOME,
                    amount = 2.0,
                    isDeleted = true,
                ),
            ),
        )

        // when
        val result = useCase.importJson(json.encodeToString(backup))

        // then
        accountDao.findAll().map { it.id } shouldBe listOf(live.id)
        transactionDao.findAll().size shouldBe 1
        result.accountsImported shouldBe 1
        result.transactionsImported shouldBe 1
    }

    @Test
    fun `a backup's transfers to and from deleted accounts stay with the account still there`() = runTest {
        // given: a wallet with an account of its own, and a backup from before deleting an account
        // kept its transfers, two of which point to an account that's gone
        val accountDao = FakeAccountDao()
        val transactionDao = FakeTransactionDao(accounts = accountDao)
        val home = AccountEntity(name = "Home", color = 1)
        accountDao.save(home)
        val useCase = newBackupDataUseCase(accountDao = accountDao, transactionDao = transactionDao)
        val bank = AccountEntity(name = "Bank", color = 2)
        val deleted = UUID.randomUUID()
        val day = Instant.parse("2026-10-01T10:00:00Z")
        val toDeleted = TransactionEntity(
            accountId = bank.id,
            type = TransactionType.TRANSFER,
            amount = 60.0,
            toAccountId = deleted,
            toAmount = 50.0,
            dateTime = day,
        )
        val fromDeleted = TransactionEntity(
            accountId = deleted,
            type = TransactionType.TRANSFER,
            amount = 20.0,
            toAccountId = bank.id,
            toAmount = 24.0,
            dateTime = day,
        )
        val toHome = TransactionEntity(
            accountId = bank.id,
            type = TransactionType.TRANSFER,
            amount = 10.0,
            toAccountId = home.id,
            toAmount = 10.0,
            dateTime = day,
        )
        val backup = NivyCompleteData(accounts = listOf(bank), transactions = listOf(toDeleted, fromDeleted, toHome))

        // when
        useCase.importJson(json.encodeToString(backup))

        // then: the bank's expense and income, as the database keeps them; the transfer to the
        // wallet's own account stays a transfer
        transactionDao.findAll() shouldContainExactlyInAnyOrder listOf(
            toDeleted.copy(
                type = TransactionType.EXPENSE,
                toAccountId = null,
                toAmount = null,
                description = "Transfer to a deleted account",
            ),
            fromDeleted.copy(
                type = TransactionType.INCOME,
                accountId = bank.id,
                amount = 24.0,
                toAccountId = null,
                toAmount = null,
                description = "Transfer from a deleted account",
            ),
            toHome,
        )
        val balance = transactionDao.balance(bank.id, Instant.EPOCH, Instant.parse("3000-01-01T00:00:00Z"))
        balance shouldBe -46.0 // -60 + 24 - 10
    }

    private companion object {
        const val ZipSlip = "Zip entry outside the destination folder: ../databases/x.json"
        const val NoFile = "The provider gave no file to open"
    }
}

/** The rows, each table in a fixed order. Settings are checked on their own. */
private fun NivyCompleteData.tables() = NivyCompleteData(
    accounts = accounts.sortedBy { it.id },
    budgets = budgets.sortedBy { it.id },
    categories = categories.sortedBy { it.id },
    loanRecords = loanRecords.sortedBy { it.id },
    loans = loans.sortedBy { it.id },
    plannedPaymentRules = plannedPaymentRules.sortedBy { it.id },
    transactions = transactions.sortedBy { it.id },
    tags = tags.sortedBy { it.id },
    tagAssociations = tagAssociations.sortedBy { "${it.tagId} ${it.associatedId}" },
    creditCards = creditCards.sortedBy { it.id },
    accountValues = accountValues.sortedBy { it.id },
    exchangeRates = exchangeRates.sortedBy { "${it.baseCurrency} ${it.currency}" },
    quickAdds = quickAdds.sortedBy { it.id },
    simulations = simulations.sortedBy { it.id },
    simulationItems = simulationItems.sortedBy { it.id },
    paymentSources = paymentSources.sortedBy { "${it.kind} ${it.id}" },
    knownShops = knownShops.sortedBy { it.name },
)

/**
 * The balances of backups/nivy-2026-11.json's accounts, worked out by hand: the bank has the
 * salary, less the groceries, three transfers out and the paid rent (the rent still due counts
 * for nothing); the card has the card payment less the tickets.
 */
private val NivyBackupBalances = mapOf(
    "aaaaaaaa-0000-4000-8000-000000000001" to 340.0, // Bank: 2500 - 60 - 100 - 200 - 1000 - 800
    "aaaaaaaa-0000-4000-8000-000000000002" to -62.5, // Cash: -12.5 - 50
    "aaaaaaaa-0000-4000-8000-000000000003" to 80.0, // Amex: 200 - 120
    "aaaaaaaa-0000-4000-8000-000000000004" to 108.0, // Dollars: the 100 sent arrive as 108
    "aaaaaaaa-0000-4000-8000-000000000005" to 1000.0, // Brokerage
    "aaaaaaaa-0000-4000-8000-000000000006" to 500.0, // Old savings, archived
)

/** [this], with the accounts it holds without a currency in euros, the backup's base currency. */
private fun NivyCompleteData.withCashInEuros() =
    copy(accounts = accounts.map { if (it.currency == null) it.copy(currency = "EUR") else it })
