package com.nivy.domain.usecase.csv

import arrow.core.Some
import com.nivy.base.TestDispatchersProvider
import com.nivy.base.model.NumberDisplayFormat
import com.nivy.base.time.impl.TestTimeConverter
import com.nivy.data.file.FileSystem
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.model.primitive.NotBlankTrimmedString
import com.nivy.data.model.primitive.PositiveDouble
import com.nivy.data.model.testing.ArbTime
import com.nivy.data.model.testing.account
import com.nivy.data.model.testing.category
import com.nivy.data.model.testing.expense
import com.nivy.data.model.testing.income
import com.nivy.data.model.testing.transfer
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.utils.AppNumberFormat
import io.kotest.assertions.withClue
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldStartWith
import io.kotest.property.Arb
import io.kotest.property.arbitrary.next
import io.mockk.coEvery
import com.opencsv.CSVReaderBuilder
import com.opencsv.RFC4180ParserBuilder
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Test
import java.io.StringReader
import java.time.Instant
import java.util.Locale

class ExportCsvUseCaseTest {

    private val accountRepository = mockk<AccountRepository>()
    private val categoryRepository = mockk<CategoryRepository>(relaxed = true)
    private val transactionRepository = mockk<TransactionRepository>()

    private val useCase = ExportCsvUseCase(
        accountRepository = accountRepository,
        categoryRepository = categoryRepository,
        transactionRepository = transactionRepository,
        dispatchers = TestDispatchersProvider,
        fileSystem = mockk<FileSystem>(),
        timeConverter = TestTimeConverter()
    )

    private val defaultLocale = Locale.getDefault()

    @After
    fun restoreNumberFormat() {
        AppNumberFormat.chosen = NumberDisplayFormat.Default
        Locale.setDefault(defaultLocale)
    }

    @Test
    fun `each transaction is a row, and what it doesn't have is an empty cell`() = runTest {
        // given
        val (bank, savings) = listOf("Bank", "Savings").map {
            Arb.account().next().copy(name = NotBlankTrimmedString.unsafe(it))
        }
        val food = Arb.category().next().copy(name = NotBlankTrimmedString.unsafe("Food"))
        fun value(amount: Double, code: String) = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe(code))
        val time = Some(ArbTime.Exactly(Instant.parse("2026-10-05T13:07:09Z")))
        val lunch = Arb.expense(Some(bank.id), Some(food.id), settled = Some(true), time = time).next()
            .copy(title = NotBlankTrimmedString.unsafe("Lunch"), description = null, value = value(12.5, "EUR"))
        val planned = Arb.income(Some(bank.id), Some(null), settled = Some(false), time = time).next()
            .copy(title = null, description = NotBlankTrimmedString.unsafe("Pay"), value = value(2_400.0, "EUR"))
        val moved = Arb.transfer(Some(null), Some(true), time, Some(bank.id), toAccount = Some(savings.id)).next()
            .copy(title = null, description = null, fromValue = value(100.0, "EUR"), toValue = value(108.5, "USD"))
        coEvery { accountRepository.findAll() } returns listOf(bank, savings)
        coEvery { categoryRepository.findAll() } returns listOf(food)

        // when
        val csv = useCase.exportCsv { listOf(lunch, planned, moved) }

        // then
        csv shouldBe """
            Date,Title,Category,Account,Amount,Currency,Type,Transfer Amount,Transfer Currency,To Account,Receive Amount,Receive Currency,Description,Due Date,ID
            2026-10-05T13:07:09,Lunch,Food,Bank,12.50,EUR,EXPENSE,,,,,,,,${lunch.id.value}
            ,,,Bank,"2,400.00",EUR,INCOME,,,,,,Pay,2026-10-05T13:07:09,${planned.id.value}
            2026-10-05T13:07:09,,,Bank,0.00,EUR,TRANSFER,100.00,EUR,Savings,108.50,USD,,,${moved.id.value}

        """.trimIndent()
    }

    @Test
    fun `text that a spreadsheet would run as a formula is exported as text`() = runTest {
        // given a transaction whose title looks like a formula
        val income = Arb.income().next().copy(
            title = NotBlankTrimmedString.unsafe("=HYPERLINK(\"http://evil\",\"click\")"),
            description = NotBlankTrimmedString.unsafe("-5 \\ back\\slashes"),
        )
        coEvery { accountRepository.findAll() } returns listOf(
            Arb.account(accountId = Some(income.account)).next()
        )

        // when
        val csv = useCase.exportCsv { listOf(income) }

        // then the raw cells can't start a formula
        val rawRow = csv.lines()[1]
        val titleColumn = NivyCsvRow.Columns.indexOf("Title")
        val descriptionColumn = NivyCsvRow.Columns.indexOf("Description")
        val rawCells = rawCells(rawRow)
        rawCells[titleColumn] shouldStartWith "'="
        rawCells[descriptionColumn] shouldStartWith "'-"

        // and the app's own reader gives the original values back, backslashes included
        val row = ReadCsvUseCase().readCsv(csv).drop(1).single()
        row[titleColumn] shouldBe income.title?.value
        row[descriptionColumn] shouldBe income.description?.value
    }

    @Test
    fun `commas, quotes and line breaks in a text stay in its cell, in any CSV reader`() = runTest {
        // given
        val income = Arb.income().next().copy(
            title = NotBlankTrimmedString.unsafe("Refund, the \"blue\" 27\" screen"),
            description = NotBlankTrimmedString.unsafe("Two\nlines"),
        )
        coEvery { accountRepository.findAll() } returns listOf(
            Arb.account(accountId = Some(income.account)).next()
        )

        // when
        val csv = useCase.exportCsv { listOf(income) }

        // then
        val titleColumn = NivyCsvRow.Columns.indexOf("Title")
        val descriptionColumn = NivyCsvRow.Columns.indexOf("Description")
        listOf(
            ReadCsvUseCase().readCsv(csv).drop(1).single(),
            rawCells(csv.substringAfter("\n")),
        ).forEach { cells ->
            cells[titleColumn] shouldBe income.title?.value
            cells[descriptionColumn] shouldBe income.description?.value
        }
    }

    @Test
    fun `crypto amounts keep their decimals and fiat amounts keep two`() = runTest {
        // given
        val btc = Arb.income().next().copy(
            value = PositiveValue(PositiveDouble.unsafe(0.00042), AssetCode.unsafe("BTC"))
        )
        val eur = Arb.income().next().copy(
            value = PositiveValue(PositiveDouble.unsafe(1234.5), AssetCode.unsafe("EUR"))
        )
        coEvery { accountRepository.findAll() } returns listOf(
            Arb.account(accountId = Some(btc.account)).next(),
            Arb.account(accountId = Some(eur.account)).next(),
        )

        // when
        val csv = useCase.exportCsv { listOf(btc, eur) }

        // then
        val amountColumn = NivyCsvRow.Columns.indexOf("Amount")
        ReadCsvUseCase().readCsv(csv).drop(1).map { it[amountColumn] } shouldBe
            listOf("0.00042", "1,234.50")
    }

    @Test
    fun `the file is the same whatever number format is chosen, and whatever the phone's language`() = runTest {
        // given
        val transactions = listOf(1_234_567.89 to "EUR", 0.1 to "EUR", 0.00042 to "BTC").map { (amount, code) ->
            Arb.income().next().copy(value = PositiveValue(PositiveDouble.unsafe(amount), AssetCode.unsafe(code)))
        }
        coEvery { accountRepository.findAll() } returns emptyList()
        Locale.setDefault(Locale.US)
        val file = useCase.exportCsv { transactions }
        val amountColumn = NivyCsvRow.Columns.indexOf("Amount")
        ReadCsvUseCase().readCsv(file).drop(1).map { it[amountColumn] } shouldBe
            listOf("1,234,567.89", "0.10", "0.00042")

        for (language in listOf("en-US", "it-IT", "ar-EG")) {
            for (format in NumberDisplayFormat.entries) {
                // when
                Locale.setDefault(Locale.forLanguageTag(language))
                AppNumberFormat.chosen = format

                // then
                withClue("$format on a phone in $language") { useCase.exportCsv { transactions } shouldBe file }
            }
        }
    }

    /** The cells as another program reads them, without the guard's apostrophe being taken off. */
    private fun rawCells(line: String): List<String> = CSVReaderBuilder(StringReader(line))
        .withCSVParser(RFC4180ParserBuilder().build())
        .build()
        .readAll()
        .single()
        .toList()
}
