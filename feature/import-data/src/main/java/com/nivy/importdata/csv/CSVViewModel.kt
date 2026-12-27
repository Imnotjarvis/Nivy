package com.nivy.importdata.csv

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.threading.DispatchersProvider
import com.nivy.importdata.csv.domain.CSVImporter
import com.nivy.importdata.csv.domain.SAMPLE_SIZE
import com.nivy.importdata.csv.domain.decimalSeparatorIn
import com.nivy.importdata.csv.domain.parseAmount
import com.nivy.importdata.csv.domain.parseDate
import com.nivy.importdata.csv.domain.parseStatus
import com.nivy.importdata.csv.domain.parseText
import com.nivy.importdata.csv.domain.parseTransactionType
import com.nivy.navigation.Navigation
import com.nivy.data.file.FileSystem
import com.nivy.domain.usecase.csv.ReadCsvUseCase
import com.nivy.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.IOException
import java.nio.charset.Charset
import javax.inject.Inject
import kotlin.math.roundToInt

// A CSV that splits into fewer columns than this was read with the wrong separator: it's read again
// with semicolons, which spreadsheets use where decimals are written with a comma ("12,50").
private const val MinColumns = 3

// Read as UTF-8, a UTF-16 file has one beside each comma, in any language.
private const val EmptyCharacter = '\u0000'

// What stands for a byte that UTF-8 can't read; and that same character, written in UTF-8, as Windows reads it.
private const val Unreadable = '\uFFFD'
private const val UnreadableInWindows = "\u00EF\u00BF\u00BD"

private const val LastAscii = '\u007F'

// The encoding of Windows in Western Europe, which reads all the letters of ISO-8859-1 too.
private val Windows = Charset.forName("windows-1252")

private const val Percent = 100

@HiltViewModel
class CSVViewModel @Inject constructor(
    private val fileReader: FileSystem,
    private val readCsv: ReadCsvUseCase,
    private val csvImporter: CSVImporter,
    private val nav: Navigation,
    private val dispatchers: DispatchersProvider,
    private val toaster: Toaster,
) : ViewModel() {

    private var csv by mutableStateOf<ImmutableList<CSVRow>?>(null)

    // region Important fields
    private var amount by mutableStateOf(Initial.amount)
    private var type by mutableStateOf(Initial.type)
    private var date by mutableStateOf(Initial.date)
    private var account by mutableStateOf(Initial.account)
    private var accountCurrency by mutableStateOf(Initial.accountCurrency)
    // endregion

    // region Transfer fields
    private var toAccount by mutableStateOf(Initial.toAccount)
    private var toAccountCurrency by mutableStateOf(Initial.toAccountCurrency)
    private var toAmount by mutableStateOf(Initial.toAmount)
    // endregion

    // region Optional fields
    private var category by mutableStateOf(Initial.category)
    private var title by mutableStateOf(Initial.title)
    private var description by mutableStateOf(Initial.description)
    // endregion

    private var uiState by mutableStateOf<UIState>(UIState.Idle)

    // A new file starts with nothing mapped: the last one's columns may be elsewhere in it.
    private fun resetMappings() {
        amount = Initial.amount
        type = Initial.type
        date = Initial.date
        account = Initial.account
        accountCurrency = Initial.accountCurrency
        toAccount = Initial.toAccount
        toAccountCurrency = Initial.toAccountCurrency
        toAmount = Initial.toAmount
        category = Initial.category
        title = Initial.title
        description = Initial.description
    }

    /** The mappings a file starts with: no column chosen. */
    private object Initial {
        val amount = unmapped(metadata = 1)
        val type = unmapped(TrnTypeMetadata(income = "", expense = "", transfer = null))
        val date = unmapped(DateMetadata.DateFirst)
        val account = unmapped(Unit)
        val accountCurrency = unmapped(Unit)

        val toAccount = unmapped(Unit)
        val toAccountCurrency = unmapped(Unit)
        val toAmount = unmapped(metadata = 1)

        val category = unmapped(Unit)
        val title = unmapped(Unit)
        val description = unmapped(Unit)

        private fun <M> unmapped(metadata: M) = ColumnMapping(name = "", index = NoColumn, metadata = metadata)
    }

    @Composable
    fun uiState(): CSVState {
        val sampleCSV = remember(csv) {
            // drop the header
            csv?.drop(1)?.take(SAMPLE_SIZE)
        }

        val important = importantFields(sampleCSV)
        return CSVState(
            uiState = uiState,
            csv = csv,
            important = important,
            transfer = transferFields(sampleCSV),
            optional = optionalFields(sampleCSV),
            continueEnabled = continueEnabled(important = important)
        )
    }

    private fun continueEnabled(important: ImportantFields?): Boolean {
        return important != null && important.accountStatus.success &&
            important.amountStatus.success &&
            important.typeStatus.success &&
            important.dateStatus.success
    }

    @Composable
    private fun importantFields(sampleCSV: List<CSVRow>?): ImportantFields? {
        return produceState<ImportantFields?>(
            initialValue = null,
            sampleCSV,
            amount,
            type,
            date,
            account,
            accountCurrency,
            toAmount,
        ) {
            val result = withContext(dispatchers.default) {
                if (sampleCSV != null) {
                    ImportantFields(
                        amount = amount,
                        amountStatus = sampleCSV.parseStatus(amount, amountParser(amount, other = toAmount)),
                        type = type,
                        typeStatus = sampleCSV.parseStatus(type, ::parseTransactionType),
                        date = date,
                        dateStatus = sampleCSV.parseStatus(date, ::parseDate),
                        account = account,
                        accountStatus = sampleCSV.parseStatus(account, ::parseText),
                        accountCurrency = accountCurrency,
                        accountCurrencyStatus = sampleCSV.parseStatus(
                            accountCurrency,
                            ::parseText
                        ),
                    )
                } else {
                    null
                }
            }
            value = result
        }.value
    }

    /** Reads the sample's amounts as the import does: with the decimal separator the whole file tells. */
    private fun amountParser(column: ColumnMapping<Int>, other: ColumnMapping<Int>): (String, Int) -> Double? {
        val decimal = decimalSeparatorIn(csv.orEmpty(), column, other)
        return { value, multiplier -> parseAmount(value, multiplier, decimal) }
    }

    @Composable
    private fun transferFields(sampleCSV: List<CSVRow>?): TransferFields? {
        return produceState<TransferFields?>(
            initialValue = null,
            sampleCSV,
            toAccount,
            toAccountCurrency,
            toAmount,
            amount,
        ) {
            val result = withContext(dispatchers.default) {
                if (sampleCSV != null) {
                    TransferFields(
                        toAccount = toAccount,
                        toAccountStatus = sampleCSV.parseStatus(toAccount, ::parseText),
                        toAccountCurrency = toAccountCurrency,
                        toAccountCurrencyStatus = sampleCSV.parseStatus(
                            toAccountCurrency,
                            ::parseText
                        ),
                        toAmount = toAmount,
                        toAmountStatus = sampleCSV.parseStatus(toAmount, amountParser(toAmount, other = amount))
                    )
                } else {
                    null
                }
            }
            value = result
        }.value
    }

    @Composable
    private fun optionalFields(sampleCSV: List<CSVRow>?): OptionalFields? {
        return produceState<OptionalFields?>(
            initialValue = null,
            sampleCSV,
            category,
            title,
            description,
        ) {
            val result = withContext(dispatchers.default) {
                if (sampleCSV != null) {
                    OptionalFields(
                        category = category,
                        categoryStatus = sampleCSV.parseStatus(category, ::parseText),
                        title = title,
                        titleStatus = sampleCSV.parseStatus(title, ::parseText),
                        description = description,
                        descriptionStatus = sampleCSV.parseStatus(description, ::parseText),
                    )
                } else {
                    null
                }
            }
            value = result
        }.value
    }

    private suspend fun handleEvent(event: CSVEvent) {
        when (event) {
            is CSVEvent.FilePicked -> handleFilePicked(event)
            is CSVEvent.AmountMultiplier -> {
                amount = amount.copy(
                    metadata = event.multiplier,
                )
            }

            is CSVEvent.DataMetaChange -> {
                date = date.copy(
                    metadata = event.meta
                )
            }

            is CSVEvent.MapAccount -> {
                account = account.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapAccountCurrency -> {
                accountCurrency = accountCurrency.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapAmount -> {
                amount = amount.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapDate -> {
                date = date.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapType -> {
                type = type.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.TypeMetaChange -> {
                type = type.copy(
                    metadata = event.meta
                )
            }

            is CSVEvent.MapCategory -> {
                category = category.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapDescription -> {
                description = description.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapTitle -> {
                title = title.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapToAccount -> {
                toAccount = toAccount.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.MapToAccountCurrency -> {
                toAccountCurrency = toAccountCurrency.copy(
                    index = event.index,
                    name = event.name
                )
            }

            CSVEvent.Continue -> handleContinue()
            is CSVEvent.MapToAmount -> {
                toAmount = toAmount.copy(
                    index = event.index,
                    name = event.name
                )
            }

            is CSVEvent.ToAmountMetaChange -> {
                toAmount = toAmount.copy(
                    metadata = event.multiplier
                )
            }

            is CSVEvent.FinishImport -> {
                handleFinishImport(event)
            }

            is CSVEvent.Left -> handleLeft(event)
        }
    }

    // region Import CSV
    private suspend fun handleFilePicked(event: CSVEvent.FilePicked): Unit =
        withContext(dispatchers.io) {
            resetMappings()
            val rows = readText(event.uri)?.let(::rowsOf)
            csv = rows?.map { row ->
                row.copy(values = row.values.map { it.trim() })
            }?.toImmutableList()
            if (csv == null) toaster.show(R.string.csv_file_not_read)
        }

    // The file's text, in UTF-8, in UTF-16, as Nivy's own export and some spreadsheets write it, or in
    // Windows' encoding, as Excel and many banks do. Read as UTF-8, neither of those fails: UTF-16 is told by
    // the first line, the columns' names, and Windows' by the letters that can't be read.
    private fun readText(uri: Uri): String? {
        val text = fileReader.read(uri, Charsets.UTF_8).getOrNull() ?: return null
        return when {
            EmptyCharacter in text.substringBefore('\n') -> fileReader.read(uri, Charsets.UTF_16).getOrNull()
            Unreadable in text -> fileReader.read(uri, Windows).getOrNull()?.takeIf { isWindows(it, text) } ?: text
            else -> text
        }
    }

    // Whether the file is in Windows' encoding, from its text read so and in UTF-8: UTF-8 can't read most of
    // what's outside ASCII. A file in UTF-8 with a letter cut in half, or that holds the character for one that
    // couldn't be read, still is in UTF-8.
    private fun isWindows(inWindows: String, inUtf8: String): Boolean {
        val written = inWindows.split(UnreadableInWindows).size - 1
        val unreadable = inUtf8.count { it == Unreadable } - written
        return unreadable > inUtf8.count { it > LastAscii && it != Unreadable }
    }

    // The rows of the file's [text], split by commas, or by semicolons where those split it better.
    private fun rowsOf(text: String): List<CSVRow>? {
        val byCommas = parseCSV(text, separator = ',')
        return byCommas?.takeIf(::hasColumns) ?: parseCSV(text, separator = ';')?.takeIf(::hasColumns) ?: byCommas
    }

    private fun hasColumns(rows: List<CSVRow>) = rows.first().values.size >= MinColumns

    // The rows of the file's [text], or null where it has none.
    private fun parseCSV(text: String, separator: Char): List<CSVRow>? = try {
        readCsv.readCsv(text, separator = separator).map(::CSVRow).takeIf { it.isNotEmpty() }
    } catch (ignored: IOException) {
        // Split by this separator, a quote never closes.
        null
    }
    // endregion

    // An import that fails, like on a database error, imports nothing (it's one transaction): it
    // says so, and the columns show again to try once more.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun handleContinue() {
        try {
            import()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.e(e, "CSV import failed")
            uiState = UIState.Idle
            toaster.show(R.string.msg_import_failed)
        }
    }

    private suspend fun import() {
        val csv = this.csv
        if (csv == null) {
            // The file picked just before the tap couldn't be read.
            uiState = UIState.Idle
            return
        }
        val emptyStatus = MappingStatus<Nothing>(emptyList(), success = false)

        withContext(dispatchers.io) {
            val result = csvImporter.import(
                csv = csv,
                importantFields = ImportantFields(
                    amount = amount,
                    date = date,
                    type = type,
                    account = account,
                    accountCurrency = accountCurrency,
                    amountStatus = emptyStatus,
                    dateStatus = emptyStatus,
                    accountStatus = emptyStatus,
                    typeStatus = emptyStatus,
                    accountCurrencyStatus = emptyStatus,
                ),
                transferFields = TransferFields(
                    toAccount = toAccount,
                    toAccountCurrency = toAccountCurrency,
                    toAmount = toAmount,
                    toAmountStatus = emptyStatus,
                    toAccountStatus = emptyStatus,
                    toAccountCurrencyStatus = emptyStatus,
                ),
                optionalFields = OptionalFields(
                    category = category,
                    title = title,
                    description = description,
                    categoryStatus = emptyStatus,
                    titleStatus = emptyStatus,
                    descriptionStatus = emptyStatus,
                ),
                onProgress = { progressPercent ->
                    withContext(dispatchers.main) {
                        uiState = UIState.Processing(
                            (progressPercent * Percent).roundToInt()
                        )
                    }
                }
            )
            uiState = UIState.Result(result)
        }
    }

    private fun handleFinishImport(event: CSVEvent.FinishImport) {
        if (event.launchedFromOnboarding) {
            val result = (uiState as? UIState.Result)?.importResult
            event.onboardingViewModel.importFinished(
                success = result?.succeeded ?: false,
                currencyStated = result?.currencyStated.orEmpty(),
            )
            nav.back()
        }

        nav.back()
        resetState()
    }

    // The view model outlives its page: a result left there would show again the next time it's opened.
    // Onboarding goes on as without an import, but for the currency of the accounts it made.
    private fun handleLeft(event: CSVEvent.Left) {
        val result = (uiState as? UIState.Result)?.importResult ?: return
        if (event.launchedFromOnboarding) {
            event.onboardingViewModel.importFinished(success = false, currencyStated = result.currencyStated)
        }
        resetState()
    }

    private fun resetState() {
        uiState = UIState.Idle
        csv = null
        resetMappings()
    }

    // region Boiler-plate
    private val events = MutableSharedFlow<CSVEvent>(replay = 0)

    init {
        viewModelScope.launch {
            events.collect {
                handleEvent(it)
            }
        }
    }

    fun onEvent(event: CSVEvent) {
        if (event is CSVEvent.Continue) {
            // A second tap would wait for the first one's import, then import every row again.
            if (uiState != UIState.Idle) return
            uiState = UIState.Processing(percent = 0)
        }
        viewModelScope.launch {
            events.emit(event)
        }
    }
    // endregion
}
