package com.nivy.importdata.csv

import android.database.sqlite.SQLiteException
import android.net.Uri
import arrow.core.left
import arrow.core.right
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.Toaster
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.model.TransactionType
import com.nivy.data.backup.ImportResult
import com.nivy.data.file.FileSystem
import com.nivy.data.model.AccountId
import com.nivy.domain.usecase.csv.ReadCsvUseCase
import com.nivy.importdata.csv.domain.CSVImporter
import com.nivy.navigation.Navigation
import com.nivy.onboarding.viewmodel.OnboardingViewModel
import com.nivy.ui.R
import com.nivy.ui.testing.runComposeTest
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.shouldNotBe
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.nio.charset.Charset
import java.time.LocalDateTime
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
class CSVViewModelTest {

    private val uri = mockk<Uri>()
    private var file = BankExport
    private var writtenIn = Charsets.UTF_8
    private var unreadable = false
    private val fileSystem = mockk<FileSystem> {
        every { read(uri, any()) } answers {
            if (unreadable) {
                IOException().left()
            } else {
                String(file.toByteArray(writtenIn), charset = secondArg()).right()
            }
        }
    }
    private val onboarding = mockk<OnboardingViewModel>(relaxed = true)
    private val bank = AccountId(UUID.randomUUID())
    private val imported = ImportResult(
        rowsFound = 2,
        transactionsImported = 2,
        accountsImported = 1,
        categoriesImported = 0,
        failedRows = persistentListOf(),
        currencyStated = persistentMapOf(bank to false),
    )
    private val importedFields = slot<ImportantFields>()
    private val csvImporter = mockk<CSVImporter> {
        coEvery { import(any(), capture(importedFields), any(), any(), any()) } returns imported
    }
    private val nav = mockk<Navigation>(relaxed = true)
    private val toaster = mockk<Toaster>(relaxed = true)
    private lateinit var viewModel: CSVViewModel

    @Before
    fun setUp() {
        // The view model starts collecting its events as it's created.
        Dispatchers.setMain(Dispatchers.Unconfined)
        viewModel = CSVViewModel(
            fileReader = fileSystem,
            readCsv = ReadCsvUseCase(),
            csvImporter = csvImporter,
            nav = nav,
            dispatchers = TestDispatchersProvider,
            toaster = toaster,
        )
    }

    @After
    fun tearDown() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Dispatchers.resetMain()
    }

    private fun csv(vararg events: CSVEvent, verify: CSVState.() -> Unit = {}) = csv(events.toList(), verify)

    private fun csv(events: List<CSVEvent>, verify: CSVState.() -> Unit = {}) =
        page(actions = { events.forEach(viewModel::onEvent) }, verify)

    private fun page(actions: () -> Unit, verify: CSVState.() -> Unit) =
        runComposeTest(present = { viewModel.uiState() }, actions = actions, verify = verify)

    private fun left(fromOnboarding: Boolean) =
        CSVEvent.Left(launchedFromOnboarding = fromOnboarding, onboardingViewModel = onboarding)

    /** The file, with the four columns an import needs mapped. */
    private val pickedAndMapped
        get() = listOf(
            CSVEvent.FilePicked(uri),
            CSVEvent.MapDate(0, "Date"),
            CSVEvent.MapAmount(1, "Amount"),
            CSVEvent.MapType(2, "Type"),
            CSVEvent.MapAccount(3, "Account"),
        )

    @Test
    fun `a picked file shows its columns, and its values without spaces around them`() {
        // when
        csv(CSVEvent.FilePicked(uri)) {
            // then
            csv?.first() shouldBe CSVRow(listOf("Date", "Amount", "Type", "Account", "Title"))
            csv?.get(1) shouldBe CSVRow(listOf("01/11/2026 10:00", "12.50", "Expense", "Bank", "Coffee, croissant"))
        }
    }

    @Test
    fun `a file split by semicolons is read with them, decimal commas and all`() {
        // given
        file = "Date;Amount;Type;Account\n01/11/2026 10:00;12,50;Expense;Bank\n"

        // when
        csv(CSVEvent.FilePicked(uri), CSVEvent.MapAmount(1, "Amount")) {
            // then
            csv?.first() shouldBe CSVRow(listOf("Date", "Amount", "Type", "Account"))
            important?.amountStatus shouldBe MappingStatus(listOf(12.5), success = true)
        }
    }

    @Test
    fun `a file is split and its amounts read the same whatever number format is chosen`() {
        // given
        val byCommas = "Date,Amount,Type,Account\n01/11/2026 10:00,\"1,234.50\",Expense,Bank\n"
        val bySemicolons = "Date;Amount;Type;Account\n01/11/2026 10:00;1.234,50;Expense;Bank\n"

        NumberDisplayFormat.entries.forEach { format ->
            AppNumberFormat.chosen = format
            listOf(byCommas, bySemicolons).forEach { text ->
                file = text

                // when
                csv(CSVEvent.FilePicked(uri), CSVEvent.MapAmount(1, "Amount")) {
                    // then
                    withClue("$format, $text") {
                        csv?.first() shouldBe CSVRow(listOf("Date", "Amount", "Type", "Account"))
                        important?.amountStatus shouldBe MappingStatus(listOf(1_234.5), success = true)
                    }
                }
            }
        }
    }

    @Test
    fun `a file Nivy exported is read, its dates too`() {
        // given: written in UTF-16, as FileSystem writes it
        writtenIn = Charsets.UTF_16
        file = "Date,Title,Category,Account,Amount,Currency,Type\n" +
            "2026-11-01T10:00:00,\"Coffee, \"\"to go\"\"\",Food,Bank,12.50,EUR,EXPENSE\n"

        // when
        csv(
            CSVEvent.FilePicked(uri),
            CSVEvent.MapDate(0, "Date"),
            CSVEvent.MapAccount(3, "Account"),
            CSVEvent.MapAmount(4, "Amount"),
            CSVEvent.MapType(6, "Type"),
        ) {
            // then
            csv?.first()?.values?.first() shouldBe "Date"
            csv?.get(1)?.values?.get(1) shouldBe "Coffee, \"to go\""
            important?.dateStatus shouldBe MappingStatus(listOf(LocalDateTime.of(2026, 11, 1, 10, 0)), success = true)
            continueEnabled shouldBe true
        }
    }

    @Test
    fun `a file in Windows' own encoding, or in ISO-8859-1, keeps its accented letters`() {
        file = "Date,Amount,Type,Account,Title\n01/11/2026 10:00,2,Expense,Müller & Söhne,Café\n"
        listOf(Charset.forName("windows-1252"), Charsets.ISO_8859_1).forEach { charset ->
            // given
            writtenIn = charset

            // when
            csv(CSVEvent.FilePicked(uri)) {
                // then
                withClue("$charset") { csv?.get(1)?.values?.drop(3) shouldBe listOf("Müller & Söhne", "Café") }
            }
        }
    }

    @Test
    fun `a file in UTF-8 stays read so, with a letter cut in half, or one another app couldn't read`() {
        // given: in ISO-8859-1 each character is the byte of its number, so these are UTF-8's own bytes
        writtenIn = Charsets.ISO_8859_1
        fun inUtf8(title: String) =
            String("Date,Amount,Title\n01/11/2026,2,$title".toByteArray(), Charsets.ISO_8859_1)
        val files = mapOf(
            inUtf8("Café à la crème") + "\u00C3" to "Café à la crème\uFFFD",
            inUtf8("Caf\uFFFD") to "Caf\uFFFD",
        )

        files.forEach { (bytes, title) ->
            file = bytes

            // when
            csv(CSVEvent.FilePicked(uri)) {
                // then
                csv?.get(1)?.values?.last() shouldBe title
            }
        }
    }

    @Test
    fun `a file split by semicolons is read with them, though a quote never closes when it's split by commas`() {
        // given: a note that ends in a line break
        file = "Date;Amount;Type;Account;Title\n01/11/2026 10:00;12,50;Expense;Bank;\"Groceries\n\"\n"

        // when
        csv(CSVEvent.FilePicked(uri)) {
            // then
            csv?.get(1) shouldBe CSVRow(listOf("01/11/2026 10:00", "12,50", "Expense", "Bank", "Groceries"))
        }
    }

    @Test
    fun `an empty character in a title leaves the file as it is`() {
        // given: a file in UTF-8, as another app wrote it
        file = "Date,Amount,Type,Account,Title\n01/11/2026 10:00,12.50,Expense,Bank,Cof\u0000fee\n"

        // when
        csv(CSVEvent.FilePicked(uri), CSVEvent.MapAmount(1, "Amount")) {
            // then
            csv?.first() shouldBe CSVRow(listOf("Date", "Amount", "Type", "Account", "Title"))
            important?.amountStatus shouldBe MappingStatus(listOf(12.5), success = true)
        }
    }

    @Test
    fun `a file with a quote that never closes shows nothing, and says so`() {
        // given
        file = "Date,Amount,Type,Account\n01/11/2026 10:00,12.50,Expense,\"Bank\n"

        // when
        csv(CSVEvent.FilePicked(uri)) {
            // then
            csv shouldBe null
        }
        coVerify { toaster.show(R.string.csv_file_not_read) }
    }

    @Test
    fun `a file that can't be read shows nothing, and says so`() {
        // given
        unreadable = true

        // when
        csv(CSVEvent.FilePicked(uri)) {
            // then
            csv shouldBe null
        }
        coVerify { toaster.show(R.string.csv_file_not_read) }
    }

    @Test
    fun `another file picked starts with no column mapped`() {
        // given a file with its columns mapped, and one with other columns picked after it
        csv(pickedAndMapped + CSVEvent.MapTitle(4, "Title"))
        file = "Account,Title,Date,Type,Amount\nBank,Coffee,01/11/2026 10:00,Expense,12.50\n"

        // when
        csv(CSVEvent.FilePicked(uri)) {
            // then
            important?.amount?.index shouldBe NoColumn
            important?.account?.index shouldBe NoColumn
            optional?.title?.index shouldBe NoColumn
            continueEnabled shouldBe false
        }
    }

    @Test
    fun `each mapped column shows what it reads from the sample`() {
        // when
        csv(pickedAndMapped + CSVEvent.MapTitle(4, "Title")) {
            // then
            important?.amountStatus shouldBe MappingStatus(listOf(12.5, 1000.0), success = true)
            important?.typeStatus shouldBe
                MappingStatus(listOf(TransactionType.EXPENSE, TransactionType.INCOME), success = true)
            optional?.titleStatus shouldBe MappingStatus(listOf("Coffee, croissant", "Salary"), success = true)
        }
    }

    @Test
    fun `the sample reads a file written as Cashew writes it as the import will`() {
        // given dates to the millisecond, and an amount with three decimals among amounts with one
        file = """
            account,amount,currency,title,date
            Bank,-12.0,EUR,Lunch,2026-10-05 13:00:00.000
            Bank,-4.125,EUR,Coffee,2026-10-06 09:30:00.000
        """.trimIndent()

        // when
        csv(CSVEvent.FilePicked(uri), CSVEvent.MapAmount(1, "amount"), CSVEvent.MapDate(4, "date")) {
            // then
            important?.amountStatus shouldBe MappingStatus(listOf(12.0, 4.125), success = true)
            important?.dateStatus shouldBe MappingStatus(
                listOf(LocalDateTime.of(2026, 10, 5, 13, 0), LocalDateTime.of(2026, 10, 6, 9, 30)),
                success = true,
            )
        }
    }

    @Test
    fun `the sample of a column that can't tell its decimal sign reads it as the file's other amounts do`() {
        // given
        file = """
            Date,Amount,Type,Account,To Account,To Amount
            01/11/2026,2500.00,Transfer,Bank,Ledger,1.125
        """.trimIndent()

        // when: whichever is chosen first
        csv(CSVEvent.FilePicked(uri), CSVEvent.MapToAmount(5, "To Amount"), CSVEvent.MapAmount(1, "Amount")) {
            // then
            transfer?.toAmountStatus shouldBe MappingStatus(listOf(1.125), success = true)
        }
        csv(CSVEvent.MapToAmount(1, "Amount"), CSVEvent.MapAmount(5, "To Amount")) {
            important?.amountStatus shouldBe MappingStatus(listOf(1.125), success = true)
        }
    }

    @Test
    fun `a column that reads nothing shows it, and continuing waits for the four it needs`() {
        // when
        csv(pickedAndMapped + CSVEvent.MapAmount(3, "Account")) {
            // then
            important?.amountStatus?.success shouldBe false
            continueEnabled shouldBe false
        }
        csv(CSVEvent.MapAmount(1, "Amount")) {
            continueEnabled shouldBe true
        }
    }

    @Test
    fun `what each field's sheet applies reaches that field, and how it's read`() {
        // given a column for every field, and a way to read the ones that ask for it
        val drafts = CSVField.entries.mapIndexed { index, field -> ColumnDraft(field, index, name = "Column $index") }
            .map { draft ->
                when (draft.field) {
                    CSVField.Amount -> draft.copy(multiplier = 10)
                    CSVField.Date -> draft.copy(dateOrder = DateMetadata.MonthFirst)
                    CSVField.Type -> draft.copy(words = TrnTypeMetadata("Credit", "Debit", "Moved"))
                    CSVField.ToAmount -> draft.copy(multiplier = -100)
                    else -> draft
                }
            }

        // when
        csv(listOf(CSVEvent.FilePicked(uri)) + drafts.flatMap { it.events() }) {
            // then
            fields().map { it.draft() } shouldBe drafts
        }
    }

    @Test
    fun `continuing imports the rows with the mapped columns, and shows the result`() {
        // when
        csv(pickedAndMapped + CSVEvent.AmountMultiplier(100) + CSVEvent.Continue) {
            // then
            uiState shouldBe UIState.Result(imported)
        }
        importedFields.captured.amount.index shouldBe 1
        importedFields.captured.amount.metadata shouldBe 100
        importedFields.captured.account.index shouldBe 3
        coVerify(exactly = 1) { csvImporter.import(match { it.size == 3 }, any(), any(), any(), any()) }
    }

    @Test
    fun `an import that fails says so, and shows the columns again to try once more`() {
        coEvery { csvImporter.import(any(), any(), any(), any(), any()) } throws SQLiteException("disk I/O error")

        csv(pickedAndMapped + CSVEvent.Continue) {
            uiState shouldBe UIState.Idle
            csv shouldNotBe null
        }
        coVerify { toaster.show(R.string.msg_import_failed) }
    }

    @Test
    fun `an import shows its progress from the tap on, and a second tap while it runs does nothing`() {
        // given: an import still opening its transaction
        val running = CompletableDeferred<ImportResult>()
        coEvery { csvImporter.import(any(), any(), any(), any(), any()) } coAnswers { running.await() }

        // when
        csv(pickedAndMapped + CSVEvent.Continue + CSVEvent.Continue) {
            // then
            uiState shouldBe UIState.Processing(0)
        }

        // when it's done
        page(actions = { running.complete(imported) }) {
            // then
            uiState shouldBe UIState.Result(imported)
        }
        coVerify(exactly = 1) { csvImporter.import(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `a double tap on an import that fails tries once, and a tap after it tries again`() {
        // given
        val running = CompletableDeferred<ImportResult>()
        coEvery { csvImporter.import(any(), any(), any(), any(), any()) } coAnswers { running.await() } andThen imported
        csv(pickedAndMapped + CSVEvent.Continue + CSVEvent.Continue)

        // when
        page(actions = { running.completeExceptionally(SQLiteException("disk I/O error")) }) {
            // then
            uiState shouldBe UIState.Idle
        }
        coVerify(exactly = 1) { toaster.show(R.string.msg_import_failed) }
        coVerify(exactly = 1) { csvImporter.import(any(), any(), any(), any(), any()) }

        // when
        csv(CSVEvent.Continue) {
            // then
            uiState shouldBe UIState.Result(imported)
        }
    }

    @Test
    fun `a file that can't be read, picked just before the tap, leaves the page as it was before a file`() {
        // given
        csv(pickedAndMapped)
        unreadable = true

        // when
        csv(CSVEvent.FilePicked(uri), CSVEvent.Continue) {
            // then
            uiState shouldBe UIState.Idle
            csv shouldBe null
        }
        coVerify(exactly = 0) { csvImporter.import(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `finishing an import started from onboarding tells it what came in, and leaves both screens`() {
        // given
        csv(pickedAndMapped + CSVEvent.Continue)

        // when
        csv(CSVEvent.FinishImport(launchedFromOnboarding = true, onboardingViewModel = onboarding)) {
            // then
            uiState shouldBe UIState.Idle
            csv shouldBe null
        }
        verify(exactly = 1) { onboarding.importFinished(success = true, currencyStated = mapOf(bank to false)) }
        verify(exactly = 2) { nav.back() }
    }

    @Test
    fun `an import that brought in less than half the rows isn't a success for onboarding either`() {
        // given 1 of 10 rows imported: the result page says it failed
        coEvery { csvImporter.import(any(), any(), any(), any(), any()) } returns
            imported.copy(rowsFound = 10, transactionsImported = 1)
        csv(pickedAndMapped + CSVEvent.Continue)

        // when
        csv(CSVEvent.FinishImport(launchedFromOnboarding = true, onboardingViewModel = onboarding))

        // then
        verify(exactly = 1) { onboarding.importFinished(success = false, currencyStated = mapOf(bank to false)) }
    }

    @Test
    fun `finishing an import started from the settings leaves the import screen only`() {
        // given
        csv(pickedAndMapped + CSVEvent.Continue)

        // when
        csv(CSVEvent.FinishImport(launchedFromOnboarding = false, onboardingViewModel = onboarding))

        // then
        verify(exactly = 0) { onboarding.importFinished(any(), any()) }
        verify(exactly = 1) { nav.back() }
    }

    @Test
    fun `a page left at its result starts over the next time`() {
        // given
        csv(pickedAndMapped + CSVEvent.Continue) { uiState shouldBe UIState.Result(imported) }

        // when
        csv(left(fromOnboarding = false)) {
            // then
            uiState shouldBe UIState.Idle
            csv shouldBe null
            fields() shouldBe emptyList()
        }
        verify(exactly = 0) { onboarding.importFinished(any(), any()) }

        // when a file is imported there again
        csv(pickedAndMapped + CSVEvent.Continue) {
            // then
            uiState shouldBe UIState.Result(imported)
        }
    }

    @Test
    fun `onboarding hears of the accounts of a result left without finishing, once`() {
        // given
        csv(pickedAndMapped + CSVEvent.Continue)

        // when
        csv(left(fromOnboarding = true), left(fromOnboarding = true))

        // then
        verify(exactly = 1) { onboarding.importFinished(success = false, currencyStated = mapOf(bank to false)) }
    }

    @Test
    fun `a page left before its import keeps its file`() {
        // given
        var before: CSVState? = null
        csv(pickedAndMapped) { before = this }

        // when
        csv(left(fromOnboarding = true)) {
            // then
            this shouldBe before
        }
        verify(exactly = 0) { onboarding.importFinished(any(), any()) }
    }

    private companion object {
        val BankExport = """
            Date,Amount,Type,Account,Title
            01/11/2026 10:00, 12.50 ,Expense,Bank,"Coffee, croissant"
            02/11/2026 09:30,1000,Income, Bank ,Salary
        """.trimIndent()
    }
}
