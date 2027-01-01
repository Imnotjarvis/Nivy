package com.nivy.importdata.csv

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nivy.base.Toaster
import com.nivy.base.threading.DispatchersProvider
import com.nivy.importdata.csv.domain.CSVImporter
import com.nivy.navigation.Navigation
import com.nivy.data.file.FileSystem
import com.nivy.domain.usecase.csv.ReadCsvUseCase
import com.nivy.ui.R
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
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

    // Every field's column, and how it's read: one let go keeps the rest, for when it's chosen again.
    private var columns by mutableStateOf(Unmapped)

    private var uiState by mutableStateOf<UIState>(UIState.Idle)

    @Composable
    fun uiState(): CSVState {
        val csv = this.csv
        val columns = this.columns
        val fields by produceState<ImmutableList<MappedField>>(persistentListOf(), csv, columns) {
            value = withContext(dispatchers.default) {
                csv?.let { mappedFields(it, columns) }.orEmpty().toImmutableList()
            }
        }
        return CSVState(uiState = uiState, csv = csv, fields = fields)
    }

    private suspend fun handleEvent(event: CSVEvent) {
        when (event) {
            is CSVEvent.FilePicked -> handleFilePicked(event)
            is CSVEvent.MapColumn -> columns += event.field to event.column
            CSVEvent.Continue -> handleContinue()
            is CSVEvent.FinishImport -> {
                handleFinishImport(event)
            }

            is CSVEvent.Left -> handleLeft(event)
        }
    }

    // region Import CSV
    private suspend fun handleFilePicked(event: CSVEvent.FilePicked): Unit =
        withContext(dispatchers.io) {
            // The last file's columns may be elsewhere in this one.
            columns = Unmapped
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

        withContext(dispatchers.io) {
            val result = csvImporter.import(
                csv = csv,
                columns = columns,
                // Called for every row: the same percentage again changes nothing on the page.
                onProgress = { uiState = UIState.Processing((it * Percent).roundToInt()) },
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
        columns = Unmapped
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
