package com.nivy.importdata.csv.domain

import androidx.compose.ui.graphics.toArgb
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.AccountType
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.DataObserver
import com.nivy.data.DataWriteEvent
import com.nivy.data.backup.ImportResult
import com.nivy.data.backup.RowProblem
import com.nivy.data.db.DatabaseTransaction
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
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
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.data.repository.mapper.TransactionMapper
import com.nivy.design.system.colors.NIVY_COLOR_PICKER_HUES
import com.nivy.domain.usecase.csv.ExportCsvUseCase
import com.nivy.domain.usecase.csv.ReadCsvUseCase
import com.nivy.importdata.csv.CSVRow
import com.nivy.importdata.csv.ColumnMapping
import com.nivy.importdata.csv.DateMetadata
import com.nivy.importdata.csv.ImportantFields
import com.nivy.importdata.csv.MappingStatus
import com.nivy.importdata.csv.NoColumn
import com.nivy.importdata.csv.OptionalFields
import com.nivy.importdata.csv.TransferFields
import com.nivy.importdata.csv.TrnTypeMetadata
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import java.time.Instant
import java.util.Locale
import java.util.UUID

class CSVImporterTest {

    private val bank = account("Bank", "EUR")
    private val savings = account("Savings", "EUR")
    private val dollars = account("Dollars", "USD")

    private val accounts = mutableListOf(bank, savings, dollars)
    private val accountRepository = mockk<AccountRepository> {
        coEvery { findAll() } answers { accounts.toList() }
        coEvery { save(any()) } answers { accounts += firstArg<Account>() }
        coEvery { findMaxOrderNum() } returns 2.0
        // The id may reach the answer as the value class or as its UUID.
        coEvery { findById(any()) } answers {
            val id = firstArg<Any>()
            accounts.find { it.id == id || it.id.value == id }
        }
    }
    private val categories = mutableListOf<Category>()
    private val saved = mutableListOf<Transaction>()

    // Notes whether each transaction is saved inside the database transaction.
    private var inTransaction = false
    private val savedInTransaction = mutableListOf<Boolean>()
    private val transaction = object : DatabaseTransaction(mockk(), mockk()) {
        override suspend fun <R> run(block: suspend () -> R): R {
            inTransaction = true
            return block().also { inTransaction = false }
        }
    }

    // Whether each change of accounts was announced inside it.
    private val announced = mutableListOf<Boolean>()

    private val importer = CSVImporter(
        transactionRepository = mockk<TransactionRepository> {
            coEvery { save(capture(saved)) } answers { savedInTransaction += inTransaction }
        },
        transactionMapper = TransactionMapper(accountRepository),
        categoryRepository = mockk<CategoryRepository> {
            coEvery { findAll() } answers { categories.toList() }
            coEvery { save(any()) } answers { categories += firstArg<Category>() }
            coEvery { findMaxOrderNum() } returns 0.0
        },
        currencyRepository = mockk { coEvery { getBaseCurrency() } returns AssetCode.unsafe("EUR") },
        accountRepository = accountRepository,
        timeConverter = TestTimeConverter(),
        transaction = transaction,
        dataObserver = mockk<DataObserver> {
            coEvery { post(DataWriteEvent.AccountsChanged) } answers { announced += inTransaction }
        },
    )

    private val phoneLanguage = Locale.getDefault()

    @After
    fun writeNumbersAsThePhone() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(phoneLanguage)
    }

    @Test
    fun `a transfer between two currencies with no To Amount is skipped and listed, not taken one for one`() =
        runTest {
            val result = import(transfer(from = "Bank", to = "Dollars", amount = "100", toAmount = ""))

            result.transactionsImported shouldBe 0
            result.failedRows.single().index shouldBe 2
            saved shouldBe emptyList()
        }

    @Test
    fun `an import is all or nothing, in one database transaction`() = runTest {
        import(
            transfer(from = "Bank", to = "Savings", amount = "100", toAmount = ""),
            transfer(from = "Bank", to = "Dollars", amount = "100", toAmount = "108"),
        )

        savedInTransaction shouldBe listOf(true, true)
    }

    @Test
    fun `the accounts an import makes are announced once, after all of it is saved`() = runTest {
        // when
        import(transfer(from = "Bank", to = "Savings", amount = "100", toAmount = ""))

        // then: it made none
        announced shouldBe emptyList()

        // when
        import(
            transfer(from = "Bank", to = "Brokerage", amount = "100", toAmount = ""),
            transfer(from = "Bank", to = "Wallet", amount = "50", toAmount = ""),
        )

        // then
        announced shouldBe listOf(false)
    }

    @Test
    fun `a transfer between two currencies arrives as its To Amount`() = runTest {
        import(transfer(from = "Bank", to = "Dollars", amount = "100", toAmount = "108"))

        (saved.single() as Transfer).toValue.amount.value shouldBe 108.0
    }

    @Test
    fun `a transfer in one currency with no To Amount arrives as it left`() = runTest {
        import(transfer(from = "Bank", to = "Savings", amount = "100", toAmount = ""))

        (saved.single() as Transfer).toValue.amount.value shouldBe 100.0
    }

    @Test
    fun `a row that's refused creates none of its accounts`() = runTest {
        // a transfer of nothing, to an account the wallet doesn't have yet
        val result = import(transfer(from = "Bank", to = "Brokerage", amount = "0", toAmount = ""))

        result.transactionsImported shouldBe 0
        result.accountsImported shouldBe 0
        result.failedRows.single().index shouldBe 2
        accounts.map { it.name.value } shouldBe listOf("Bank", "Savings", "Dollars")
    }

    @Test
    fun `a row whose amount is too large to be a number creates none of its accounts`() = runTest {
        // 400 digits read as infinity, which no transaction can hold
        val result = import(transfer(from = "Bank", to = "Brokerage", amount = "9".repeat(400), toAmount = ""))

        result.transactionsImported shouldBe 0
        result.accountsImported shouldBe 0
        result.failedRows.single().index shouldBe 2
        accounts.map { it.name.value } shouldBe listOf("Bank", "Savings", "Dollars")
    }

    @Test
    fun `a transfer to the account it leaves creates no account either`() = runTest {
        val result = import(transfer(from = "Wallet", to = "wallet", amount = "10", toAmount = ""))

        result.accountsImported shouldBe 0
        result.failedRows.single().index shouldBe 2
        accounts.map { it.name.value } shouldBe listOf("Bank", "Savings", "Dollars")
    }

    @Test
    fun `a row on an account the wallet doesn't have creates it, once`() = runTest {
        val result = import(
            transfer(from = "Bank", to = "Brokerage", amount = "100", toAmount = ""),
            transfer(from = "Bank", to = "brokerage", amount = "50", toAmount = ""),
        )

        result.transactionsImported shouldBe 2
        result.accountsImported shouldBe 1
        val brokerage = accounts.single { it.name.value == "Brokerage" }
        saved.map { (it as Transfer).toAccount } shouldBe listOf(brokerage.id, brokerage.id)
    }

    @Test
    fun `the accounts made say whether the file gave their currency, and those there before stay unsaid`() = runTest {
        // given: Wallet's comes with its second row, Travel's is none that's known, and Dollars is there in USD
        val header = listOf("Date", "Type", "Amount", "Account", "Currency", "To Account", "Receive Currency")
        val file = listOf(
            header,
            listOf("2026-10-05", "Expense", "10", "Cash", "", "", ""),
            listOf("2026-10-05", "Expense", "10", "Wallet", "", "", ""),
            listOf("2026-10-06", "Expense", "10", "Wallet", "EUR", "", ""),
            listOf("2026-10-06", "Expense", "10", "Travel", "money", "", ""),
            listOf("2026-10-07", "Transfer", "10", "Bank", "", "Brokerage", "EUR"),
            listOf("2026-10-07", "Transfer", "10", "Savings", "", "Pension", ""),
            listOf("2026-10-08", "Expense", "10", "Dollars", "USD", "", ""),
            listOf("2026-10-08", "Expense", "10", "Savings", "GBP", "", ""),
        )

        // when
        val result = import(file, toAmount = "To Amount")

        // then
        result.failedRows shouldBe emptyList()
        result.currencyStated.mapKeys { (id, _) -> accounts.single { it.id == id }.name.value } shouldBe mapOf(
            "Cash" to false,
            "Wallet" to true,
            "Travel" to false,
            "Brokerage" to true,
            "Pension" to false,
            "Dollars" to true,
        )
    }

    @Test
    fun `two accounts of one name in two currencies come in as two, each with its own amounts`() = runTest {
        // when
        val result = import(
            income("10", "Revolut", "EUR"),
            income("20", "Revolut", "USD"),
            income("30", "revolut", "USD"),
            income("40", "Revolut", ""),
            header = WithCurrencies,
        )

        // then: a row that says no currency is on the first
        result.accountsImported shouldBe 2
        amountsByAccount() shouldBe
            listOf("Revolut EUR 10.0", "Revolut USD 20.0", "Revolut USD 30.0", "Revolut EUR 40.0")
        result.currencyStated.size shouldBe 2
    }

    @Test
    fun `a row is on the wallet's account of its name and currency, or on its only one of that name`() = runTest {
        // given
        accounts += account("Bank", "USD")

        // when
        val result = import(
            income("10", "Bank", "USD"),
            income("20", "Bank", "EUR"),
            income("30", "Savings", "USD"),
            header = WithCurrencies,
        )

        // then
        result.accountsImported shouldBe 0
        amountsByAccount() shouldBe listOf("Bank USD 10.0", "Bank EUR 20.0", "Savings EUR 30.0")
    }

    @Test
    fun `a transfer between two accounts of one name comes in, and stays out where they're one`() = runTest {
        // when: to another currency, to the same, to one that isn't said or known, and to the wallet's only one
        val result = import(
            listOf("2026-10-05", "Transfer", "10", "Revolut", "EUR", "Revolut", "USD", "11"),
            listOf("2026-10-05", "Transfer", "10", "Revolut", "USD", "Revolut", "USD", "10"),
            listOf("2026-10-05", "Transfer", "10", "Wise", "USD", "Wise", "", "10"),
            listOf("2026-10-05", "Transfer", "10", "Wise", "USD", "Wise", "dollars", "10"),
            listOf("2026-10-05", "Transfer", "10", "Bank", "EUR", "Bank", "USD", "11"),
            header = WithCurrencies,
        )

        // then
        val transfer = saved.single() as Transfer
        listOf(transfer.fromValue.asset.code, transfer.toValue.asset.code) shouldBe listOf("EUR", "USD")
        result.failedRows.map { it.problem } shouldBe List(4) { RowProblem.SameAccount }
        result.accountsImported shouldBe 2
    }

    @Test
    fun `a transfer that doesn't say the currency it arrives in is on the account of that name`() = runTest {
        // when: to one the file has in euros, to one it has in the currency it leaves in too, and to a new one
        val result = import(
            income("10", "Pension", "EUR"),
            income("10", "Wise", "EUR"),
            income("10", "Wise", "USD"),
            listOf("2026-10-05", "Transfer", "20", "Revolut", "USD", "Pension", "", "18"),
            listOf("2026-10-05", "Transfer", "20", "Revolut", "USD", "Wise", "", ""),
            listOf("2026-10-05", "Transfer", "20", "Revolut", "USD", "Brokerage", "", ""),
            header = WithCurrencies,
        )

        // then
        result.failedRows shouldBe emptyList()
        result.accountsImported shouldBe 5
        saved.filterIsInstance<Transfer>().map { transfer ->
            val to = accounts.single { it.id == transfer.toAccount }
            "${to.name.value} ${to.asset.code} ${transfer.toValue.amount.value}"
        } shouldBe listOf("Pension EUR 18.0", "Wise USD 20.0", "Brokerage USD 20.0")
    }

    @Test
    fun `more accounts and categories than there are colors get the colors in turn, no two in a row the same`() =
        runTest {
            // given: enough of each to go through the colors twice and start again
            val inTurn = List(3) { NIVY_COLOR_PICKER_HUES }.flatten().take(NIVY_COLOR_PICKER_HUES.size * 2 + 2)
                .map { ColorInt(it.toArgb()) }
            val rows = inTurn.indices.map { listOf("2026-10-05", "Expense", "10", "Account $it", "Category $it") }
            val before = accounts.toList()

            // when
            val result = import(
                file = listOf(listOf("Date", "Type", "Amount", "Account", "Category")) + rows,
                toAmount = "To Amount",
            )

            // then
            result.failedRows shouldBe emptyList()
            listOf((accounts - before).map { it.color }, categories.map { it.color }).forEach { colors ->
                colors shouldBe inTurn
                colors.zipWithNext().filter { (one, next) -> one == next } shouldBe emptyList()
            }
        }

    @Test
    fun `a file written as Cashew writes it imports, dates to the millisecond and three decimals after a point`() =
        runTest {
            val result = import(
                expense(date = "2026-10-05 13:00:00.000", amount = "-12.0"),
                expense(date = "2026-10-06 09:30:00.000", amount = "-4.125"),
            )

            result.transactionsImported shouldBe 2
            saved.map { (it as Expense).value.amount.value } shouldBe listOf(12.0, 4.125)
        }

    @Test
    fun `a file whose amounts tell the type brings those below zero in as expenses, however they're written`() =
        runTest {
            // given
            val amounts = listOf("-12.50 EUR", "\u221212,50", "(12.50)", "12.50-", "12.50 EUR")
            val rows = amounts.map { listOf("5.10.2026", it, it, "Bank") }

            // when
            val result = import(
                file = listOf(listOf("Date", "Type", "Amount", "Account")) + rows,
                toAmount = "To Amount",
                words = TrnTypeMetadata(income = "", expense = "", transfer = null),
            )

            // then
            result.failedRows shouldBe emptyList()
            saved.filterIsInstance<Expense>().map { it.value.amount.value } shouldBe List(4) { 12.5 }
            saved.filterIsInstance<Income>().map { it.value.amount.value } shouldBe listOf(12.5)
        }

    @Test
    fun `a file of Nivy's own comes back whole, its transfers too`() = runTest {
        // given: a transfer has 0.00 under Amount there, and what left in a column of its own
        val transactions = listOf(
            coffee(euros(1.5)),
            transfer(euros(1_250.0), savings, euros(1_250.0)),
            transfer(euros(100.0), dollars, PositiveValue(PositiveDouble.unsafe(108.5), dollars.asset)),
        )

        // when
        val result = import(ReadCsvUseCase().readCsv(exported(transactions)), toAmount = "Receive Amount")

        // then
        result.failedRows shouldBe emptyList()
        saved.withIdsOf(transactions) shouldBe transactions
    }

    @Test
    fun `it comes back whole whatever number format it's exported in and imported in`() = runTest {
        // given
        val transactions = listOf(
            coffee(euros(1_234_567.89)),
            coffee(euros(0.5)),
            transfer(euros(1_250.25), dollars, PositiveValue(PositiveDouble.unsafe(1_357.9), dollars.asset)),
        )
        val phones = listOf("en-US", "it-IT", "de-DE", "sv-SE", "ar-EG")
        val formats = phones.flatMap { language -> NumberDisplayFormat.entries.map { language to it } }
        fun choose(format: Pair<String, NumberDisplayFormat>) {
            Locale.setDefault(Locale.forLanguageTag(format.first))
            AppNumberFormat.chosen = format.second
        }

        // when it's exported on one phone and imported on another, each in a format of its own
        formats.zip(formats.reversed()).forEach { (exportedIn, importedIn) ->
            choose(exportedIn)
            val file = exported(transactions)
            choose(importedIn)
            saved.clear()
            val result = import(ReadCsvUseCase().readCsv(file), toAmount = "Receive Amount")

            // then
            withClue("Exported in $exportedIn, imported in $importedIn") {
                result.failedRows shouldBe emptyList()
                saved.withIdsOf(transactions) shouldBe transactions
            }
        }
    }

    @Test
    fun `a coin's amount with three decimals comes back as it was, whatever tells its point`() = runTest {
        // given: paid in euros, whose amounts tell; and in another coin, where only the 0.00 under Amount does
        val coins = listOf(account("Ledger", "ETH"), account("Safe", "BTC")).also { accounts += it }
        val (ether, bitcoin) = coins
        fun of(account: Account, amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), account.asset)
        val bought = transfer(euros(2_500.0), ether, of(ether, 1.125))
        val swapped = bought.copy(fromAccount = ether.id, fromValue = of(ether, 2.375), toAccount = bitcoin.id)
            .copy(toValue = of(bitcoin, 1.625))

        listOf(bought, swapped).forEach { transfer ->
            // when
            saved.clear()
            import(ReadCsvUseCase().readCsv(exported(listOf(transfer))), toAmount = "Receive Amount")

            // then
            saved.withIdsOf(listOf(transfer)) shouldBe listOf(transfer)
        }
    }

    /** The file Nivy writes of [transactions]. */
    private suspend fun exported(transactions: List<Transaction>): String = ExportCsvUseCase(
        accountRepository = accountRepository,
        categoryRepository = mockk { coEvery { findAll() } returns emptyList() },
        transactionRepository = mockk(),
        dispatchers = TestDispatchersProvider,
        fileSystem = mockk(),
        timeConverter = TestTimeConverter(),
    ).exportCsv { transactions }

    /** These, imported, with the ids of the [exported] ones, which the file doesn't have. */
    private fun List<Transaction>.withIdsOf(exported: List<Transaction>) = zip(exported) { imported, original ->
        when (imported) {
            is Expense -> imported.copy(id = original.id)
            is Income -> imported.copy(id = original.id)
            is Transfer -> imported.copy(id = original.id)
        }
    }

    private fun coffee(value: PositiveValue) = Expense(
        id = TransactionId(UUID.randomUUID()),
        title = NotBlankTrimmedString.unsafe("Coffee, \"to go\""),
        description = null,
        category = null,
        time = Instant.parse("2026-10-05T13:07:09Z"),
        settled = true,
        metadata = NoMetadata,
        value = value,
        account = bank.id,
    )

    private fun transfer(sent: PositiveValue, to: Account, received: PositiveValue) = Transfer(
        id = TransactionId(UUID.randomUUID()),
        title = null,
        description = null,
        category = null,
        time = Instant.parse("2026-10-06T09:00:00Z"),
        settled = true,
        metadata = NoMetadata,
        fromAccount = bank.id,
        fromValue = sent,
        toAccount = to.id,
        toValue = received,
    )

    private fun euros(amount: Double) = PositiveValue(PositiveDouble.unsafe(amount), bank.asset)

    // region Why a row stays out
    @Test
    fun `a row whose type isn't one of the three stays out for its type`() = runTest {
        import(row(type = "Refund")).problem shouldBe RowProblem.NoType
    }

    @Test
    fun `a row whose amount has no number stays out for its amount`() = runTest {
        import(row(amount = "-")).problem shouldBe RowProblem.NoAmount
    }

    @Test
    fun `a row whose amount is too large to be a number stays out for its amount`() = runTest {
        import(row(amount = "9".repeat(400))).problem shouldBe RowProblem.NoAmount
    }

    @Test
    fun `a row whose amount is zero stays out for the zero`() = runTest {
        import(row(amount = "0.00")).problem shouldBe RowProblem.ZeroAmount
    }

    @Test
    fun `a row whose date can't be read stays out for its date`() = runTest {
        import(row(date = "yesterday")).problem shouldBe RowProblem.NoDate
    }

    @Test
    fun `a row with no account stays out for its account`() = runTest {
        import(row(account = " ")).problem shouldBe RowProblem.NoAccount
    }

    @Test
    fun `a transfer that doesn't say where it goes stays out for that`() = runTest {
        import(transfer(from = "Bank", to = "", amount = "10", toAmount = "")).problem shouldBe RowProblem.NoToAccount
    }

    @Test
    fun `a transfer to the account it leaves stays out for that, whatever the case`() = runTest {
        import(transfer(from = "Bank", to = "bank", amount = "10", toAmount = "")).problem shouldBe
            RowProblem.SameAccount
    }

    @Test
    fun `a transfer between two currencies with no To Amount stays out for what arrives`() = runTest {
        import(transfer(from = "Bank", to = "Dollars", amount = "10", toAmount = "")).problem shouldBe
            RowProblem.NoToAmount
    }

    @Test
    fun `a transfer of which nothing arrives stays out for that, and makes no account`() = runTest {
        // when it goes to an account the wallet doesn't have yet
        val result = import(transfer(from = "Bank", to = "Brokerage", amount = "10", toAmount = "0"))

        // then
        result.problem shouldBe RowProblem.NoToAmount
        result.accountsImported shouldBe 0
        coVerify(exactly = 0) { accountRepository.save(any()) }
    }

    @Test
    fun `a row that reads well and is still refused stays out with no reason of its own`() = runTest {
        // given an account that's gone by the time its row is checked
        coEvery { accountRepository.findById(any()) } returns null

        // when
        val result = import(row())

        // then
        result.problem shouldBe RowProblem.NotAdded
    }

    @Test
    fun `a row with more than one problem stays out for the first, in the order they're checked`() = runTest {
        val result = import(
            listOf("yesterday", "Refund", "-", "", "", ""),
            listOf("yesterday", "Expense", "-", "", "", ""),
            listOf("yesterday", "Expense", "0", "", "", ""),
            listOf("yesterday", "Expense", "10", "", "", ""),
            listOf("2026-10-05", "Transfer", "10", "", "", "0"),
            listOf("2026-10-05", "Transfer", "10", "Bank", "", "0"),
            listOf("2026-10-05", "Transfer", "10", "Bank", "Bank", "0"),
        )

        result.failedRows.map { it.problem } shouldBe listOf(
            RowProblem.NoType,
            RowProblem.NoAmount,
            RowProblem.ZeroAmount,
            RowProblem.NoDate,
            RowProblem.NoAccount,
            RowProblem.NoToAccount,
            RowProblem.SameAccount,
        )
    }

    /** Why the only row stayed out. */
    private val ImportResult.problem get() = failedRows.single().problem

    /** An expense that imports, but for what's changed in it. */
    private fun row(
        date: String = "2026-10-05",
        type: String = "Expense",
        amount: String = "10",
        account: String = "Bank",
    ) = listOf(date, type, amount, account, "", "")
    // endregion

    private suspend fun import(vararg rows: List<String>, header: List<String> = Header) =
        import(listOf(header) + rows, toAmount = "To Amount")

    /** What was saved, each as its account, that account's currency and the amount. */
    private fun amountsByAccount(): List<String> = saved.filterIsInstance<Income>().map { income ->
        val account = accounts.single { it.id == income.account }
        "${account.name.value} ${account.asset.code} ${income.value.amount.value}"
    }

    /** Imports a [file] whose first row is its header, each field from the column of its name. */
    private suspend fun import(
        file: List<List<String>>,
        toAmount: String,
        words: TrnTypeMetadata = TrnTypeMetadata("Income", "Expense", "Transfer"),
    ): ImportResult {
        fun <M> column(name: String, metadata: M): ColumnMapping<M> {
            val index = file.first().indexOf(name)
            return ColumnMapping(name = name, index = if (index == -1) NoColumn else index, metadata = metadata)
        }
        return importer.import(
            csv = file.map(::CSVRow),
            importantFields = ImportantFields(
                amount = column("Amount", metadata = 1),
                amountStatus = Ok,
                type = column("Type", metadata = words),
                typeStatus = Ok,
                date = column("Date", metadata = DateMetadata.DateFirst),
                dateStatus = Ok,
                account = column("Account", metadata = Unit),
                accountStatus = Ok,
                accountCurrency = column("Currency", metadata = Unit),
                accountCurrencyStatus = Ok,
            ),
            transferFields = TransferFields(
                toAccount = column("To Account", metadata = Unit),
                toAccountStatus = Ok,
                toAccountCurrency = column("Receive Currency", metadata = Unit),
                toAccountCurrencyStatus = Ok,
                toAmount = column(toAmount, metadata = 1),
                toAmountStatus = Ok,
            ),
            optionalFields = OptionalFields(
                category = column("Category", metadata = Unit),
                categoryStatus = Ok,
                title = column("Title", metadata = Unit),
                titleStatus = Ok,
                description = column("Description", metadata = Unit),
                descriptionStatus = Ok,
            ),
            onProgress = {},
        )
    }

    private fun transfer(from: String, to: String, amount: String, toAmount: String) =
        listOf("2026-10-05 10:00", "Transfer", amount, from, to, toAmount)

    private fun income(amount: String, account: String, currency: String) =
        listOf("2026-10-05", "Income", amount, account, currency, "", "", "")

    private fun expense(date: String, amount: String) = listOf(date, "Expense", amount, "Bank", "", "")

    private fun account(name: String, currency: String) = Account(
        id = AccountId(UUID.randomUUID()),
        name = NotBlankTrimmedString.unsafe(name),
        asset = AssetCode.unsafe(currency),
        color = ColorInt(0),
        icon = null,
        includeInBalance = true,
        type = AccountType.BANK,
        archived = false,
        orderNum = 0.0,
    )

    private companion object {
        val Header = listOf("Date", "Type", "Amount", "Account", "To Account", "To Amount")
        val WithCurrencies =
            listOf("Date", "Type", "Amount", "Account", "Currency", "To Account", "Receive Currency", "To Amount")
        val Ok = MappingStatus<Nothing>(sampleValues = emptyList(), success = true)
        val NoMetadata = TransactionMetadata(
            recurringRuleId = null,
            paidForDateTime = null,
            loanRecordId = null,
            purchaseDateTime = null,
        )
    }
}
