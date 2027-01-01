package com.nivy.domain.usecase.csv

import android.net.Uri
import arrow.core.Either
import com.nivy.base.threading.DispatchersProvider
import com.nivy.base.time.TimeConverter
import com.nivy.data.file.FileSystem
import com.nivy.data.model.Account
import com.nivy.data.model.AccountId
import com.nivy.data.model.Category
import com.nivy.data.model.CategoryId
import com.nivy.data.model.PositiveValue
import com.nivy.data.model.Transaction
import com.nivy.data.model.Transfer
import com.nivy.data.model.getFromAccount
import com.nivy.data.model.getFromValue
import com.nivy.data.model.getTransactionType
import com.nivy.data.model.primitive.AssetCode
import com.nivy.data.repository.AccountRepository
import com.nivy.data.repository.CategoryRepository
import com.nivy.data.repository.TransactionRepository
import com.nivy.wallet.domain.data.NivyCurrency
import kotlinx.coroutines.withContext
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

class ExportCsvUseCase @Inject constructor(
    private val accountRepository: AccountRepository,
    private val categoryRepository: CategoryRepository,
    private val transactionRepository: TransactionRepository,
    private val dispatchers: DispatchersProvider,
    private val fileSystem: FileSystem,
    private val timeConverter: TimeConverter
) {

    suspend fun exportToFile(
        outputFile: Uri,
        exportScope: suspend TransactionRepository.() -> List<Transaction> = {
            transactionRepository.findAll()
        }
    ): Either<Exception, Unit> = withContext(dispatchers.io) {
        val csv = exportCsv(exportScope)
        fileSystem.writeToFile(outputFile, csv)
    }

    suspend fun exportCsv(
        exportScope: suspend TransactionRepository.() -> List<Transaction>
    ): String = withContext(dispatchers.io) {
        val transactions = transactionRepository.exportScope()
        val accountsMap = accountRepository.findAll().associateBy(Account::id)
        val categoriesMap = categoryRepository.findAll().associateBy(Category::id)

        buildString {
            append(NivyCsvRow.Columns.joinToString(separator = CSV_SEPARATOR))
            append(NEWLINE)
            for (trn in transactions) {
                append(
                    trn.cells(accountsMap, categoriesMap)
                        .joinToString(separator = CSV_SEPARATOR) { it?.let(::escapeCsvCell).orEmpty() }
                )
                append(NEWLINE)
            }
        }
    }

    /** The transaction's row, a cell for each of [NivyCsvRow.Columns]; null leaves one empty. */
    private fun Transaction.cells(
        accountsMap: Map<AccountId, Account>,
        categoriesMap: Map<CategoryId, Category>,
    ): List<String?> {
        val date = with(timeConverter) { time.toLocalDateTime() }.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
        val value = getFromValue()
        val transfer = this as? Transfer
        return listOf(
            date.takeIf { settled },
            title?.value,
            categoriesMap[category]?.name?.value,
            accountsMap[getFromAccount()]?.name?.value,
            // A transfer's is under NivyCsvRow.TransferAmount.
            (if (transfer == null) value.amount.value else 0.0).csvFormat(value.asset),
            value.asset.code,
            getTransactionType().name,
            transfer?.fromValue?.csvFormat(),
            transfer?.fromValue?.asset?.code,
            accountsMap[transfer?.toAccount]?.name?.value,
            transfer?.toValue?.csvFormat(),
            transfer?.toValue?.asset?.code,
            description?.value,
            // A planned payment's, still to pay.
            date.takeIf { !settled },
            id.value.toString(),
        )
    }

    /**
     * Quotes the cell per RFC 4180 and keeps it from being run as a formula; see [CsvFormulaGuard].
     * [ReadCsvUseCase] reverses both, so the data comes back exactly as it went out.
     */
    private fun escapeCsvCell(value: String): String {
        val cell = CsvFormulaGuard.escape(value)
        return if (cell.any { it in ",\"\r\n" }) "\"${cell.replace("\"", "\"\"")}\"" else cell
    }

    private fun PositiveValue.csvFormat(): String = amount.value.csvFormat(asset)

    // Fiat keeps two decimals; crypto keeps as many as the app stores, or 0.00042 BTC is lost.
    private fun Double.csvFormat(asset: AssetCode): String = DecimalFormat(NUMBER_FORMAT).apply {
        decimalFormatSymbols = DecimalFormatSymbols.getInstance(Locale.ENGLISH)
        maximumFractionDigits = maxOf(minimumFractionDigits, NivyCurrency.getDecimalPlaces(asset.code))
    }.format(this)

    companion object {
        private const val CSV_SEPARATOR = ","
        private const val NEWLINE = "\n"
        private const val NUMBER_FORMAT = "#,##0.00"
    }
}
