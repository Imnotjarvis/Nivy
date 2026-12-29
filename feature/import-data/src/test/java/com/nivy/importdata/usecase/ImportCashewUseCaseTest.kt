package com.nivy.importdata.usecase

import android.content.Context
import android.net.Uri
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.time.TimeProvider
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.file.FileSystem
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Budget
import com.nivy.data.model.Category
import com.nivy.data.model.ExchangeRate
import com.nivy.data.model.Loan
import com.nivy.data.model.LoanRecord
import com.nivy.data.model.MissingRate
import com.nivy.data.model.PlannedPaymentRule
import com.nivy.data.model.Transaction
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.ColorInt
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.repository.BudgetRepository
import com.nivy.data.repository.CurrencyRepository
import com.nivy.data.repository.ExchangeRatesRepository
import com.nivy.data.repository.LoanRepository
import com.nivy.data.repository.PlannedPaymentRuleRepository
import com.nivy.data.repository.TagRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.domain.usecase.exchange.BaseCurrencyAmountsUseCase
import com.nivy.domain.usecase.planned.PlannedPaymentsGenerator
import com.nivy.importdata.cashew.CashewFile
import com.nivy.importdata.cashew.CashewFileReader
import com.nivy.importdata.cashew.CashewRepeat
import com.nivy.importdata.cashew.CashewType
import com.nivy.importdata.cashew.LeftOut.Reason
import com.nivy.importdata.cashew.Now
import com.nivy.importdata.cashew.due
import com.nivy.importdata.cashew.readCashew
import com.nivy.ui.R
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.After
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class ImportCashewUseCaseTest {
    private val cache: File = Files.createTempDirectory("cache").toFile()
    private val cashew = CashewFile()
    private val uri = mockk<Uri>()

    // Every write, and whether it was made inside the import's database transaction.
    private val writes = mutableListOf<String>()
    private var inTransaction = false
    private fun write(name: String) {
        writes += if (inTransaction) name else "$name, outside the transaction"
    }

    // What the wallet has: an import before may have brought it.
    private var existingAccounts = emptyList<Account>()
    private val categories = mutableListOf<Category>()
    private val planned = mutableListOf<PlannedPaymentRule>()
    private val loans = mutableListOf<Loan>()
    private val loanRecords = mutableListOf<LoanRecord>()
    private val budgets = mutableListOf<Budget>()
    private var databaseFull = false
    private val savedTransactions = mutableListOf<List<Transaction>>()
    private val savedRates = mutableListOf<List<ExchangeRate>>()

    // The base currencies the wallet took, each once the import is in, and the rate there was none of.
    private val takenCurrencies = mutableListOf<String>()
    private var missingRate: MissingRate? = null
    private val baseCurrencyAmounts = mockk<BaseCurrencyAmountsUseCase> {
        coEvery { changeWithImport(any(), any()) } coAnswers {
            // Saved whole, as the real one does.
            withContext(NonCancellable) { secondArg<suspend () -> Unit>()() }
            takenCurrencies += firstArg<AssetCode>().code
            missingRate
        }
    }
    private val dataObserver = DataObserver()
    private val cashewFile = mockk<CashewFileReader> { every { read(any()) } answers { readCashew(cashew.tables) } }

    private val useCase = ImportCashewUseCase(
        context = mockk<Context> {
            every { cacheDir } returns cache
            every { getString(R.string.cashew_not_data_file) } returns "Not a Cashew data file"
        },
        fileSystem = mockk<FileSystem> {
            every { copy(uri, any()) } answers { secondArg<File>().writeText("Cashew's database") }
        },
        cashewFile = cashewFile,
        accountRepository = mockk {
            coEvery { findAll() } answers { existingAccounts }
            coEvery { saveMany(any()) } answers {
                existingAccounts = existingAccounts + firstArg<List<Account>>()
                write("accounts")
            }
        },
        categoryRepository = mockk {
            coEvery { findAll() } returns categories
            coEvery { save(any()) } answers {
                categories += firstArg<Category>()
                write("category")
            }
        },
        tagRepository = mockk<TagRepository> {
            coEvery { findAll() } returns emptyList()
            coEvery { save(any()) } answers { write("tag") }
            coEvery { associateMany(any()) } answers { write("tag links") }
        },
        transactionRepository = mockk<TransactionRepository> {
            coEvery { findAll() } answers { savedTransactions.flatten() }
            coEvery { saveMany(any()) } answers {
                check(!databaseFull) { "database or disk is full" }
                savedTransactions += firstArg<List<Transaction>>()
                write("transactions")
            }
        },
        plannedPaymentRuleRepository = mockk<PlannedPaymentRuleRepository> {
            coEvery { findAllByOneTime(any()) } answers { planned.filter { (it.interval == null) == firstArg() } }
            coEvery { save(any()) } answers {
                planned += firstArg<PlannedPaymentRule>()
                write("planned payment")
            }
            coEvery { deleteById(any()) } answers { write("planned payment over") }
        },
        plannedPaymentsGenerator = mockk<PlannedPaymentsGenerator> {
            coEvery { generate(any(), previous = null) } answers {
                savedTransactions += listOf(due(rule = firstArg()))
                write("its occurrences")
                firstArg()
            }
            // Those still due stay as they are, edits included.
            coEvery { topUp(any(), handledUpTo = Instant.parse("2026-11-05T08:00:00Z")) } answers {
                write("its occurrences after the one paid")
                emptyList()
            }
        },
        loanRepository = mockk<LoanRepository> {
            coEvery { findAll() } returns loans
            coEvery { findRecordsByLoanId(any()) } answers { loanRecords.filter { it.loan == loans.single().id } }
            coEvery { findMaxOrderNum() } returns 0.0
            coEvery { saveMany(any()) } answers {
                loans += firstArg<List<Loan>>()
                write("loans")
            }
            coEvery { saveRecord(any()) } answers {
                loanRecords += firstArg<LoanRecord>()
                write("loan record")
            }
        },
        budgetRepository = mockk<BudgetRepository> {
            coEvery { findAll() } returns budgets
            coEvery { findMaxOrderNum() } returns 0.0
            coEvery { saveMany(any()) } answers {
                budgets += firstArg<List<Budget>>()
                write("budgets")
            }
        },
        exchangeRatesRepository = mockk<ExchangeRatesRepository> {
            coEvery { findAllManuallyOverridden() } returns emptyList()
            coEvery { saveManyRates(any()) } answers {
                savedRates += firstArg<List<ExchangeRate>>()
                write("rates")
            }
        },
        currencyRepository = mockk<CurrencyRepository> { coEvery { getBaseCurrency() } returns AssetCode.EUR },
        baseCurrencyAmounts = baseCurrencyAmounts,
        timeProvider = mockk<TimeProvider> {
            every { getZoneId() } returns ZoneOffset.UTC
            every { utcNow() } returns Now
        },
        dispatchers = TestDispatchersProvider,
        databaseTransaction = object : DatabaseTransaction(mockk(), mockk()) {
            override suspend fun <R> run(block: suspend () -> R): R {
                inTransaction = true
                return try {
                    block()
                } finally {
                    inTransaction = false
                }
            }
        },
        dataObserver = dataObserver,
    )

    @After
    fun tearDown() {
        cashew.close()
        cache.deleteRecursively()
    }

    @Test
    fun `a Cashew file comes over in one database transaction, and the result counts it`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Bank", currency = "eur")
            wallet("w2", "Dollars", currency = "usd")
            category("c1", "Dining")
            category("c2", "Coffee", main = "c1")
            transaction("t1", -3.5, subCategory = "c2", date = "2026-10-01T08:00:00Z")
            transaction("t2", 2000.0, wallet = "w2", date = "2026-10-02T08:00:00Z")
            transaction(
                "s1",
                -9.99,
                type = CashewType.Subscription,
                repeat = CashewRepeat.Monthly,
                repeatEvery = 1,
                paid = false,
                date = "2026-11-05T08:00:00Z",
            )
            transaction("l1", -50.0, type = CashewType.Credit, paid = false)
            budget("b1", "Food", 300.0)
            settings(
                """{"selectedWalletPk":"w1","customCurrencyAmounts":{"usd":1.1},"cachedCurrencyExchange":{"eur":0.9}}"""
            )
        }

        // when
        val imported = useCase.import(uri) {}

        // then
        writes shouldBe listOf(
            "accounts", "category", "tag", "transactions", "tag links", "loans", "loan record",
            "planned payment", "its occurrences", "budgets", "rates",
        )
        with(imported.result) {
            rowsFound shouldBe 2
            transactionsImported shouldBe 2
            accountsImported shouldBe 2
            categoriesImported shouldBe 1
            error shouldBe null
            succeeded shouldBe true
        }
        imported.plannedPayments shouldBe 1
        imported.loans shouldBe 1
        imported.budgets shouldBe 1
        imported.tags shouldBe 1
        imported.leftOut.shouldBeEmpty()
        savedTransactions.first().size shouldBe 2
        // The copy of the file is gone.
        cache.listFiles().orEmpty().toList().shouldBeEmpty()
    }

    @Test
    fun `the same file again adds nothing, and the result says it's in Nivy already`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Bank")
            category("c1", "Dining")
            transaction("t1", -3.5)
            upcoming("u1", paid = false)
            transaction("l1", -50.0, name = "Marco", type = CashewType.Credit, paid = false)
            budget("b1", "Food", 300.0)
        }
        useCase.import(uri) {}
        writes.clear()

        // when
        val again = useCase.import(uri) {}

        // then
        writes shouldBe listOf("accounts", "transactions", "tag links", "loans", "budgets", "rates")
        savedTransactions.last().shouldBeEmpty()
        listOf(existingAccounts, categories, planned, loans, loanRecords, budgets).forEach { it.size shouldBe 1 }
        with(again.result) {
            rowsFound shouldBe 1
            transactionsImported shouldBe 0
            accountsImported shouldBe 0
            categoriesImported shouldBe 0
        }
        listOf(again.plannedPayments, again.loans, again.budgets) shouldBe listOf(0, 0, 0)
        again.leftOut.single().reason shouldBe Reason.InNivyAlready
        again.leftOut.single().items.map { it.name } shouldBe listOf("Dining", "Dentist", "Marco", "Food")
    }

    @Test
    fun `a planned payment paid in Cashew since goes on from there in Nivy, or is over`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Bank")
            category("c1", "Dining")
            subscription("s1", paid = false)
            upcoming("u1", paid = false)
        }
        useCase.import(uri) {}
        writes.clear()

        // when both are paid in a newer file
        val newer = CashewFile().use { file ->
            file.wallet("w1", "Bank")
            file.category("c1", "Dining")
            file.subscription("s1", paid = true)
            file.upcoming("u1", paid = true)
            readCashew(file.tables)
        }
        every { cashewFile.read(any()) } returns newer
        val again = useCase.import(uri) {}

        // then
        again.result.transactionsImported shouldBe 2
        writes shouldBe listOf(
            "accounts", "transactions", "tag links", "loans", "its occurrences after the one paid",
            "planned payment over", "budgets", "rates",
        )
    }

    @Test
    fun `a Cashew file's exchange rates are saved together`() = runTest {
        // given: dollars and pounds beside the euro, each with its rate set by hand
        cashew.apply {
            wallet("w1", "Bank", currency = "eur")
            wallet("w2", "Dollars", currency = "usd")
            wallet("w3", "Pounds", currency = "gbp")
            category("c1", "Dining")
            transaction("t1", -3.5)
            settings("""{"selectedWalletPk":"w1","customCurrencyAmounts":{"eur":0.9,"usd":1.1,"gbp":0.8}}""")
        }

        // when
        useCase.import(uri) {}

        // then
        savedRates.single().map { it.currency.code } shouldContainExactlyInAnyOrder listOf("USD", "GBP")
    }

    @Test
    fun `a file that isn't Cashew's fails, says so, and writes nothing`() = runTest {
        // given a database without Cashew's wallets

        // when
        val imported = useCase.import(uri) {}

        // then
        imported.result.error shouldBe "Not a Cashew data file"
        imported.result.succeeded shouldBe false
        writes.shouldBeEmpty()
    }

    @Test
    fun `a write the database refuses fails the import, with the reason`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Bank", currency = "usd")
            category("c1", "Dining")
            transaction("t1", -3.5)
            settings("""{"selectedWalletPk":"w1"}""")
        }
        databaseFull = true

        // when
        val imported = useCase.import(uri) {}

        // then
        imported.result.error shouldBe "database or disk is full"
        // The wallet keeps its currency: nothing came in.
        takenCurrencies.shouldBeEmpty()
    }

    @Test
    fun `a wallet without accounts takes Cashew's main currency, one with accounts keeps its own`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Dollars", currency = "usd")
            category("c1", "Dining")
            transaction("t1", -3.5)
            settings("""{"selectedWalletPk":"w1"}""")
        }

        // when
        val imported = useCase.import(uri) {}

        // then
        takenCurrencies shouldBe listOf("USD")
        imported.result.missingRate shouldBe null

        // when the wallet has an account already
        existingAccounts = listOf(account("Cash"))
        useCase.import(uri) {}

        // then
        takenCurrencies shouldBe listOf("USD")
    }

    @Test
    fun `with no rate for what the wallet has in its own currency the result says so`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Dollars", currency = "usd")
            settings("""{"selectedWalletPk":"w1"}""")
        }
        missingRate = MissingRate(from = AssetCode.EUR, to = AssetCode.USD)

        // when
        val imported = useCase.import(uri) {}

        // then
        takenCurrencies shouldBe listOf("USD")
        imported.result.accountsImported shouldBe 1
        imported.result.missingRate shouldBe missingRate
    }

    @Test
    fun `an import stopped while it's saved in another currency is told of, as it's saved whole`() = runTest {
        // given
        cashew.apply {
            wallet("w1", "Dollars", currency = "usd")
            settings("""{"selectedWalletPk":"w1"}""")
        }
        val told = mutableListOf<DataWriteEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { dataObserver.writeEvents.toList(told) }

        // when: its page goes while the file's rows come in
        val import = launch {
            val page = coroutineContext.job
            useCase.import(uri) { if (inTransaction) page.cancel() }
        }
        import.join()

        // then
        import.isCancelled shouldBe true
        existingAccounts.size shouldBe 1
        told shouldBe listOf(DataWriteEvent.AllDataChange)
    }

    private fun CashewFile.subscription(pk: String, paid: Boolean) = transaction(
        pk,
        -9.99,
        type = CashewType.Subscription,
        repeat = CashewRepeat.Monthly,
        repeatEvery = 1,
        paid = paid,
        date = "2026-11-05T08:00:00Z",
    )

    private fun CashewFile.upcoming(pk: String, paid: Boolean) = transaction(
        pk,
        -80.0,
        name = "Dentist",
        type = CashewType.Upcoming,
        paid = paid,
        date = "2026-12-01T08:00:00Z",
    )

    private fun account(name: String) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.EUR,
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.CASH,
        archived = false,
        orderNum = 0.0,
    )
}
